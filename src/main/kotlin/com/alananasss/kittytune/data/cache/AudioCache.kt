package com.alananasss.kittytune.data.cache

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.StreamResolver
import com.alananasss.kittytune.data.matchesPlayback
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Tracks that were actually listened to, kept on disk so the next play needs no network.
 *
 * A track is cached after it has been heard for real (it counted as a play), one at a time in the background,
 * never while it is being streamed for the first time. The cache is bounded by [maxBytes]: when it grows past
 * that, the tracks played longest ago go first. Downloads are separate and never touched.
 */
object AudioCache {
    private const val KEY_ENABLED = "audio_cache_enabled"
    private const val KEY_MAX_MB = "audio_cache_max_mb"
    internal const val KEY_REMUX_VERSION = "audio_cache_remux_version"
    internal const val CURRENT_REMUX_VERSION = 2
    const val DEFAULT_MAX_MB = 1024

    val dir: File get() = File(AppDirs.audioCacheDir, "tracks").apply { mkdirs() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Bounded and dropping: a burst of skips should not queue up hours of downloading. */
    private val queue = Channel<Track>(capacity = 8, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)

    @Volatile
    private var migrated = false

    init {
        // Crash leftovers: a download killed mid-store leaves its .part behind, and trim()
        // ignores those by design. Nothing can be in flight this early, so drop them all.
        scope.launch {
            ensureMigrated()
            dir.listFiles { f -> f.isFile && f.extension == "part" }
                ?.forEach { runCatching { it.delete() } }
        }
        scope.launch {
            for (track in queue) runCatching { store(track) }.onFailure { Logger.w("AudioCache", "Could not cache ${track.id}: ${it.message}") }
        }
    }

    /**
     * Evicts legacy .m4a cache files written before v2, when DownloadManager.remuxHls
     * decoded and re-encoded HLS streams at FFmpegFrameRecorder's default 64 kbps (32 kbps/ch).
     */
    @Synchronized
    internal fun ensureMigrated(targetDir: File = dir) {
        if (migrated && targetDir == dir) return
        if (Prefs.getInt(KEY_REMUX_VERSION, 0) < CURRENT_REMUX_VERSION) {
            targetDir.listFiles { f -> f.isFile && f.extension.equals("m4a", ignoreCase = true) }
                ?.forEach { runCatching { it.delete() } }
            if (targetDir == dir) {
                Prefs.putInt(KEY_REMUX_VERSION, CURRENT_REMUX_VERSION)
            }
        }
        if (targetDir == dir) {
            migrated = true
        }
    }

    var isEnabled: Boolean
        get() = Prefs.getBoolean(KEY_ENABLED, true)
        set(value) = Prefs.putBoolean(KEY_ENABLED, value)

    var maxMegabytes: Int
        get() = Prefs.getInt(KEY_MAX_MB, DEFAULT_MAX_MB)
        set(value) {
            Prefs.putInt(KEY_MAX_MB, value)
            scope.launch { trim() }
        }

    private val maxBytes: Long get() = maxMegabytes.toLong() * 1024 * 1024

    /** The cached file for [track], marked as just used; null when it is not cached or caching is off. */
    fun lookup(track: Track): File? {
        if (!isEnabled) return null
        ensureMigrated()
        val name = track.cacheName()
        val file = dir.listFiles { f -> f.nameWithoutExtension == name && isCompleteCacheFile(f) }
            ?.firstOrNull() ?: return null
        file.setLastModified(System.currentTimeMillis())
        return file
    }

    /** Every complete file, by the name [nameOf] gives its song. Reading it does not count as playing them. */
    internal fun held(): Map<String, File> {
        ensureMigrated()
        return dir.listFiles { f -> isCompleteCacheFile(f) }.orEmpty().associateBy { it.nameWithoutExtension }
    }

    internal fun nameOf(track: Track): String = track.cacheName()

    /** Queues [track] for caching; a no-op when it is cached, downloaded, or caching is off. */
    fun offer(track: Track) {
        if (!isEnabled || track.id <= 0L) return
        queue.trySend(track)
    }

    fun sizeBytes(): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    fun evict(track: Track) {
        val name = track.cacheName()
        dir.listFiles { f -> f.nameWithoutExtension == name }?.forEach {
            runCatching { it.delete() }
        }
    }

    private suspend fun store(track: Track) {
        if (lookup(track) != null) {
            OfflineBackup.remember(track)
            return
        }
        if (DownloadManager.getLocalTrack(track.id)?.takeIf { it.matchesPlayback(track) }?.localAudioPath?.let { File(it).exists() } == true) return
        if (!DownloadManager.hasEnoughFreeStorage(512L * 1024 * 1024)) return

        val stream = StreamResolver.resolveStreamWithDrm(track, forDownload = true) ?: return
        if (!stream.url.startsWith("http")) return
        val licenseToken = stream.licenseAuthToken
        if (StreamResolver.isRestricted(track) && (stream.source == "soundcloud" || stream.source.isNullOrEmpty())) {
            Logger.w("AudioCache", "Refusing to store SoundCloud snippet in audio cache for restricted track ${track.id}")
            return
        }

        val isHls = stream.url.contains(".m3u8") || stream.url.contains("hls")
        val ext = if (isHls || stream.url.contains("googlevideo.com")) "m4a" else "mp3"
        val name = track.cacheName()
        val partial = File(dir, "$name.part")
        try {
            if (isHls) {
                if (!licenseToken.isNullOrBlank()) {
                    // A protected stream is cached decrypted: the licence is paid for once here, and
                    // the file on disk is clear, so playing it back later needs no CDM at all.
                    com.alananasss.kittytune.audio.DrmStreamDownloader.download(stream.url, licenseToken, partial) {}
                } else {
                    DownloadManager.remuxHls(stream.url, partial) {}
                }
            } else {
                FileOutputStream(partial).use { out -> DownloadManager.downloadFileToStream(stream.url, out) {} }
            }
            if (partial.length() > 0) {
                // renameTo returns false on Windows when the target exists, which skipped trim()
                // and left the track forever uncached; the atomic replace works in both cases.
                com.alananasss.kittytune.core.AtomicFiles.replace(partial, File(dir, "$name.$ext"))
                OfflineBackup.remember(track)
                trim()
            }
        } finally {
            partial.delete()
        }
    }

    /**
     * Drops the least recently played tracks until the cache fits in [maxBytes].
     *
     * Internal so the bootstrap's startup sweep can call it after wiping leftovers — the
     * cache can have drifted over its bound while the app was closed and a fresh launch is
     * the cheapest moment to pull it back (issue #5-DB).
     */
    internal fun trim() {
        val files = dir.listFiles { f -> f.isFile && f.extension != "part" }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= maxBytes) break
            total -= file.length()
            file.delete()
        }
    }
}

/**
 * Only finished downloads are servable: store() writes to `<id>.part` and renames on
 * success, so a `.part` (or an empty file) handed to the decoder is an instant
 * avformat_open_input failure — and the error path retried that same file forever.
 */
internal fun isCompleteCacheFile(file: java.io.File): Boolean =
    file.isFile && file.extension != "part" && file.length() > 0

/** Old ID-only entries cannot establish which catalog supplied the cached audio. */
private fun Track.cacheName(): String {
    val key = playbackKey()
    return MessageDigest.getInstance("SHA-256")
        .digest("${key.source}:${key.reference}".toByteArray(Charsets.UTF_8)).toHexString()
}
