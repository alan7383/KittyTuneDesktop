package com.alananasss.kittytune.data

import com.alananasss.kittytune.audio.automix.FullTrackWaveformDecoder
import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.AtomicFiles
import com.alananasss.kittytune.core.BoundedCache
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.fetchTrackByIdMobile
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.pow

/**
 * Full-track waveforms for the transition editor (port of Android PR #83).
 *
 * Lookup chain, cheapest first: the decoded memory cache, the disk cache (`cacheDir/waveforms/wfdec_<id>.bin`,
 * header-checked, partial waves never stored), SoundCloud's own waveform JSON (real peaks, coarse), then a
 * full decode with [FullTrackWaveformDecoder] for YouTube and everything else, up to three attempts with a
 * freshly resolved stream. Concurrent callers for one track share a single decode.
 */
object WaveformRepository {

    private const val TAG = "WaveformRepository"

    private const val MAX_DISK_BYTES = 128L * 1024 * 1024
    private val diskLock = Any()
    private val diskDirectory by lazy {
        File(AppDirs.cacheDir, "waveforms").also { pruneWaveformFiles(it, MAX_DISK_BYTES) }
    }

    private val decodedCache = BoundedCache<Long, FullTrackWaveformDecoder.DecodedWaveform>(12)
    private val inFlightDecodes = DecodeFlights<FullTrackWaveformDecoder.DecodedWaveform>()

    /** Disk format version of `wfdec_*.bin`; a file of another version is ignored. */
    private const val DECODED_CACHE_VERSION = 2

    private val httpClient get() = com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient()

    /** The track's waveform at full editor resolution, or null when none could be had. */
    suspend fun getDecodedWaveform(
        track: Track,
        onProgress: ((Float) -> Unit)? = null,
    ): FullTrackWaveformDecoder.DecodedWaveform? {
        val trackId = track.id
        if (trackId <= 0L) return null
        cachedWaveform(trackId)?.let { return it }

        // SoundCloud's waveform JSON: real peaks, just coarse. Good enough for the editor.
        val cloud = try {
            soundCloudSamples(track)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val durationMs = track.durationMs ?: 0L
        if (cloud != null && cloud.isNotEmpty() && durationMs > 0L) {
            val decoded = FullTrackWaveformDecoder.DecodedWaveform(
                peaks = cloud,
                durationMs = durationMs,
                peaksPerSecond = ((cloud.size * 1000f) / durationMs).toInt().coerceAtLeast(1),
                complete = true,
            )
            decodedCache[trackId] = decoded
            return decoded
        }

        return decodeAndCache(track, onProgress)
    }

    /** Cheap waveform sources only. The game never starts a full-audio decode. */
    internal suspend fun samplesForHighlight(track: Track): FloatArray? {
        if (track.id <= 0L) return null
        return try {
            cachedWaveform(track.id)?.peaks ?: soundCloudSamples(track, timeoutMs = 2_000L)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun cachedWaveform(trackId: Long): FullTrackWaveformDecoder.DecodedWaveform? {
        decodedCache[trackId]?.let { return it }

        val diskFile = decodedCacheFile(trackId)
        if (diskFile.exists() && diskFile.length() > 0) {
            val decoded = withContext(Dispatchers.IO) { runCatching { readDecoded(diskFile) }.getOrNull() }
            if (decoded != null && decoded.peaks.isNotEmpty()) {
                synchronized(diskLock) { diskFile.setLastModified(System.currentTimeMillis()) }
                decodedCache[trackId] = decoded
                return decoded
            }
        }

        return null
    }

    private suspend fun decodeAndCache(
        track: Track,
        onProgress: ((Float) -> Unit)?,
    ): FullTrackWaveformDecoder.DecodedWaveform? = withContext(Dispatchers.IO) {
        inFlightDecodes.run(track.id) {
            decodedCache[track.id]?.let { return@run it }
            val job = currentCoroutineContext()[kotlinx.coroutines.Job]
            try {
                var best: FullTrackWaveformDecoder.DecodedWaveform? = null
                var attempts = 0
                // Up to three passes, each with a freshly resolved stream: the URL can expire between resolve and
                // decode, and a read can stall mid-song.
                while (attempts < 3 && currentCoroutineContext().isActive) {
                    attempts++
                    if (attempts > 1) delay(1_500L)
                    val local = runCatching { com.alananasss.kittytune.data.local.AppDatabase.downloadDao.getTrack(track.id) }
                        .getOrNull()?.localAudioPath?.takeIf { it.isNotBlank() && File(it).exists() }
                    val source = local ?: StreamResolver.resolveStream(track)?.let { raw ->
                        if (raw.startsWith("metrofuse-deezer://")) {
                            com.alananasss.kittytune.audio.providers.deezer.DeezerAudioProxy.getPlayableUrlFromDeezerUri(raw)
                        } else raw
                    }
                    if (source.isNullOrBlank()) {
                        Logger.w(TAG, "No stream to decode a waveform from for track ${track.id} (attempt $attempts)")
                        continue
                    }
                    val decoded = FullTrackWaveformDecoder.decodePeaks(
                        source = source,
                        headers = if (local != null) emptyMap() else MusicManager.player.buildHeaders(track),
                        durationHintMs = track.durationMs ?: 0L,
                        shouldCancel = { job?.isActive == false },
                        onProgress = onProgress,
                    ) ?: continue
                    if (decoded.complete) { best = decoded; break }
                    // A partial pass is still worth showing if nothing better arrives.
                    if (best == null || decoded.durationMs > best.durationMs) best = decoded
                }
                // Only a complete pass may become the track's waveform.
                if (best != null && best.complete) {
                    decodedCache[track.id] = best
                    runCatching { storeOnDisk(track.id, best) }
                }
                best
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "Waveform decode failed for track ${track.id}: ${e.message}")
                null
            }
        }
    }

    private suspend fun soundCloudSamples(track: Track, timeoutMs: Long? = null): FloatArray? = withContext(Dispatchers.IO) {
        var url = track.waveformUrl
        if (url.isNullOrBlank() && (track.source == null || track.source == "soundcloud")) {
            url = try {
                RetrofitClient.create().fetchTrackByIdMobile(track.id, track.secretToken)?.waveformUrl
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
        if (url.isNullOrBlank()) return@withContext null
        val call = httpClient.newCall(Request.Builder().url(url).build())
        if (timeoutMs != null) call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
        val body = call.execute().use { it.body?.string() } ?: return@withContext null
        parseSoundCloudWaveform(body)
    }

    /** Peaks from SoundCloud's waveform JSON, shaped by pow(1.5) like the Android repository. */
    internal fun parseSoundCloudWaveform(json: String): FloatArray? {
        val obj = JSONObject(json)
        val height = obj.optDouble("height", 140.0)
        val arr = obj.optJSONArray("samples") ?: return null
        if (arr.length() == 0) return null
        return FloatArray(arr.length()) { i ->
            (arr.getDouble(i) / height).coerceIn(0.0, 1.0).pow(1.5).toFloat().coerceIn(0.02f, 1f)
        }
    }

    private fun decodedCacheFile(trackId: Long): File = File(diskDirectory, "wfdec_$trackId.bin")

    fun cacheSizeBytes(): Long = synchronized(diskLock) {
        waveformCacheFiles(diskDirectory).sumOf(File::length)
    }

    fun clearCache() = synchronized(diskLock) {
        waveformCacheFiles(diskDirectory).forEach { it.delete() }
        decodedCache.clear()
    }

    private fun storeOnDisk(trackId: Long, decoded: FullTrackWaveformDecoder.DecodedWaveform) = synchronized(diskLock) {
        diskDirectory.mkdirs()
        val temp = File.createTempFile("wfdec-", ".tmp", diskDirectory)
        try {
            saveDecoded(temp, decoded)
            AtomicFiles.replace(temp, decodedCacheFile(trackId))
            pruneWaveformFiles(diskDirectory, MAX_DISK_BYTES)
        } finally {
            temp.delete()
        }
    }

    internal fun saveDecoded(file: File, decoded: FullTrackWaveformDecoder.DecodedWaveform) {
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.writeInt(DECODED_CACHE_VERSION)
            out.writeLong(decoded.durationMs)
            out.writeInt(decoded.peaksPerSecond)
            out.writeInt(decoded.peaks.size)
            decoded.peaks.forEach { out.writeFloat(it) }
        }
    }

    internal fun readDecoded(file: File): FullTrackWaveformDecoder.DecodedWaveform? =
        DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != DECODED_CACHE_VERSION) return null
            val durationMs = input.readLong()
            val pps = input.readInt()
            val count = input.readInt()
            if (count <= 0 || count > FullTrackWaveformDecoder.MAX_DURATION_MS / 1000 * 200) return null
            val peaks = FloatArray(count) { input.readFloat() }
            FullTrackWaveformDecoder.DecodedWaveform(peaks, durationMs, pps, complete = true)
        }
}

private val waveformFileName = Regex("""wfdec_-?\d+\.bin""")

private fun waveformCacheFiles(directory: File): List<File> =
    directory.listFiles().orEmpty().filter { it.isFile && waveformFileName.matches(it.name) }

internal fun pruneWaveformFiles(directory: File, maxBytes: Long) {
    val cached = waveformCacheFiles(directory)
    var bytes = cached.sumOf(File::length)
    for (file in cached.sortedWith(compareBy(File::lastModified, File::getName))) {
        if (bytes <= maxBytes) break
        val length = file.length()
        if (file.delete()) bytes -= length
    }
}

internal class DecodeFlights<T> {
    private val pending = ConcurrentHashMap<Long, CompletableDeferred<T?>>()

    suspend fun run(id: Long, decode: suspend () -> T?): T? {
        while (true) {
            currentCoroutineContext().ensureActive()
            val mine = CompletableDeferred<T?>()
            val owner = pending.putIfAbsent(id, mine)
            if (owner != null) {
                try {
                    return owner.await()
                } catch (e: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    continue
                }
            }
            try {
                val value = decode()
                currentCoroutineContext().ensureActive()
                mine.complete(value)
                return value
            } catch (e: Throwable) {
                pending.remove(id, mine)
                mine.completeExceptionally(e)
                throw e
            } finally {
                pending.remove(id, mine)
            }
        }
    }
}
