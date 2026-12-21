package com.alananasss.kittytune.audio.ai.stems

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.data.matchesPlayback
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FrameGrabber
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.security.MessageDigest
import java.util.BitSet
import kotlin.coroutines.coroutineContext

/** The four parts htdemucs splits a song into, in the order they are stored and mixed (the model's own order). */
enum class Stem(val fileName: String) { DRUMS("drums"), BASS("bass"), OTHER("other"), VOCALS("vocals") }

/**
 * Splits a song into drums, bass, other and vocals (tester's list, 95) with htdemucs, run in the app through ONNX
 * Runtime on the CPU.
 *
 * Why this way, measured on a Ryzen 5 7600X with an RX 7700 XT:
 *  - the karaoke's native demucs-rs computes NaN on that card (its decoder overflows on wgpu, every backend), and
 *    crashes on Windows before that (1 MB main stack); DirectML failed too. The CPU path is right everywhere;
 *  - the session is loaded once and kept: a 7.8 s window takes about 2.4 s, so the separation runs nearly three
 *    times faster than the song plays. It starts where the listener is, and from the first seven seconds or so it
 *    stays ahead of the playhead: the mix plays without gaps from there to the end, then what came before is done;
 *  - each window is separated with [CONTEXT_FRAMES] of the song on either side, dropped afterwards, so the seams do
 *    not click; every stretch is usable the moment it lands ([isReady]);
 *  - the next song of the queue is separated as soon as this one is done ([onReady]), so it plays mixed from its
 *    first second.
 *
 * The parts are kept as raw 16-bit PCM per track and read straight from disk while playing.
 */
object StemSeparator {

    private const val TAG = "StemSeparator"
    const val SAMPLE_RATE = 44100

    /** The model's fixed input: 7.8 s of stereo. */
    private const val WINDOW = 343_980
    private const val CONTEXT_FRAMES = 22_050 // 0.5 s each side
    /** What each window contributes: the window minus its context. */
    private const val UNIT = WINDOW - 2 * CONTEXT_FRAMES
    private const val BYTES_PER_FRAME = 4 // 16-bit stereo

    private const val MODEL_URL = "https://huggingface.co/StemSplitio/htdemucs-onnx/resolve/main/htdemucs_fp16weights.onnx"
    private const val MODEL_BYTES = 165_612_636L
    private const val MODEL_SHA256 = "d05c269d0178d2a72ad484b10b11dd370193fc923201c3b27a99f848745db70a"

    sealed interface State {
        data object Idle : State
        data class Preparing(val trackId: Long) : State
        /** [done] of [total] stretches separated; the mixer already uses them. */
        data class Separating(val trackId: Long, val done: Int, val total: Int) : State
        data class Ready(val trackId: Long) : State
        data class Failed(val trackId: Long, val message: String) : State
    }

    sealed interface ModelState {
        data object Missing : ModelState
        data class Downloading(val progress: Float) : ModelState
        data object Ready : ModelState
        data class Failed(val message: String) : ModelState
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _model = MutableStateFlow<ModelState>(
        if (modelFile().isFile && modelFile().length() == MODEL_BYTES) ModelState.Ready else ModelState.Missing
    )
    val model: StateFlow<ModelState> = _model.asStateFlow()

    /** Told each time a track is fully separated; the player uses it to start on the next song of the queue. */
    @Volatile var onReady: ((Long) -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var jobTrackId: Long? = null
    private var downloadJob: Job? = null
    // Native inference may still be returning after cancellation; do not start a second writer in parallel.
    private val separationLock = Mutex()
    private var cacheClearJob: Job? = null

    private fun modelFile() = File(AppDirs.dataDir, "models/htdemucs_4stems_fp16.onnx")
    private fun dirFor(trackId: Long) = File(AppDirs.dataDir, "stems4/$trackId")
    private fun stemFile(trackId: Long, stem: Stem) = File(dirFor(trackId), "${stem.fileName}.pcm")
    private fun doneFile(trackId: Long) = File(dirFor(trackId), "complete")

    fun isModelReady(): Boolean = _model.value is ModelState.Ready

    /** A window peaks near 4.6 GB: below 12 GB of memory the machine would swap. */
    fun hasEnoughMemory(): Boolean = runCatching {
        val os = java.lang.management.ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean
        os.totalMemorySize >= 11L * 1024 * 1024 * 1024
    }.getOrDefault(true)

    fun isComplete(trackId: Long): Boolean = doneFile(trackId).isFile

    // ─── Model ─────────────────────────────────────────────────────────────────────────────────────────────

    /** Downloads the model once (166 MB, MIT, the standard htdemucs exported to ONNX), checked against its hash. */
    fun downloadModel() {
        if (downloadJob?.isActive == true || isModelReady()) return
        downloadJob = scope.launch {
            val target = modelFile().apply { parentFile.mkdirs() }
            val part = File(target.parentFile, target.name + ".part")
            try {
                _model.value = ModelState.Downloading(0f)
                val conn = URI(MODEL_URL).toURL().openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                val digest = MessageDigest.getInstance("SHA-256")
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(256 * 1024)
                        var read = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            read += n
                            _model.value = ModelState.Downloading((read.toFloat() / MODEL_BYTES).coerceIn(0f, 1f))
                        }
                    }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                check(hash == MODEL_SHA256) { "The model did not download correctly" }
                target.delete()
                check(part.renameTo(target)) { "Could not save the model" }
                _model.value = ModelState.Ready
            } catch (e: kotlinx.coroutines.CancellationException) {
                part.delete()
                _model.value = ModelState.Missing
                throw e
            } catch (e: Throwable) {
                part.delete()
                _model.value = ModelState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    // ─── Session ───────────────────────────────────────────────────────────────────────────────────────────

    private val sessionLock = Any()
    private var session: OrtSession? = null
    private var releaseJob: Job? = null

    private fun session(): OrtSession = synchronized(sessionLock) {
        releaseJob?.cancel()
        session ?: run {
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                // Without its arena ONNX Runtime hands memory back after each window: about 0.8 GB held between
                // runs instead of 8 GB (a run still peaks near 4.6 GB for its two seconds: the model's attention).
                setCPUArenaAllocator(false)
                setMemoryPatternOptimization(false)
                // Leaves cores for the player and the interface.
                setIntraOpNumThreads((Runtime.getRuntime().availableProcessors() - 2).coerceIn(1, 8))
            }
            env.createSession(modelFile().absolutePath, opts).also { session = it }
        }
    }

    /** The session holds several hundred megabytes: let go of it a minute after the last separation. */
    private fun releaseSessionLater() = synchronized(sessionLock) {
        releaseJob?.cancel()
        releaseJob = scope.launch {
            delay(60_000)
            synchronized(sessionLock) {
                if (job?.isActive != true) {
                    runCatching { session?.close() }
                    session = null
                }
            }
        }
    }

    // ─── Reading ───────────────────────────────────────────────────────────────────────────────────────────

    private class OpenSet(val trackId: Long, val totalFrames: Long, val files: List<RandomAccessFile>, val ready: BitSet) {
        fun close() = files.forEach { runCatching { it.close() } }
    }

    /** The tracks open for reading: two decks read two songs at once during an automix transition. */
    private val openSets = LinkedHashMap<Long, OpenSet>()
    private val readLock = Any()
    private var cacheClearing = false // guarded by readLock
    private var scratch = ByteArray(16 * 1024)

    private fun unitCount(totalFrames: Long): Int = ((totalFrames + UNIT - 1) / UNIT).toInt()

    private fun openSet(trackId: Long): OpenSet? {
        if (cacheClearing) return null
        openSets.remove(trackId)?.let { openSets[trackId] = it; return it }
        val files = Stem.entries.map { stemFile(trackId, it) }
        if (!files.all { it.isFile }) return null
        val total = files[0].length() / BYTES_PER_FRAME
        val ready = BitSet()
        if (isComplete(trackId)) ready.set(0, unitCount(total))
        val set = OpenSet(trackId, total, files.map { RandomAccessFile(it, "r") }, ready)
        openSets[trackId] = set
        while (openSets.size > 3) openSets.remove(openSets.keys.first())?.close()
        return set
    }

    /** Whether every frame of [frame, frame + count) of [trackId] has been separated. */
    fun isReady(trackId: Long, frame: Long, count: Int): Boolean = synchronized(readLock) {
        val set = openSet(trackId) ?: return false
        if (frame < 0 || frame + count > set.totalFrames) return false
        val first = (frame / UNIT).toInt()
        val last = ((frame + count - 1) / UNIT).toInt()
        (first..last).all { set.ready[it] }
    }

    /**
     * Mixes the four parts of [trackId] at [frame] into [outLeft]/[outRight], -1..1, each part times its gain in
     * [gains] (Stem order). False, and nothing written, when that stretch is not separated yet.
     */
    fun mix(trackId: Long, frame: Long, count: Int, gains: FloatArray, outLeft: FloatArray, outRight: FloatArray): Boolean = synchronized(readLock) {
        if (!isReady(trackId, frame, count)) return false
        val set = openSets[trackId] ?: return false
        val bytes = count * BYTES_PER_FRAME
        if (scratch.size < bytes) scratch = ByteArray(bytes)
        java.util.Arrays.fill(outLeft, 0, count, 0f)
        java.util.Arrays.fill(outRight, 0, count, 0f)
        for (s in Stem.entries.indices) {
            val g = gains[s]
            if (g == 0f) continue
            val raf = set.files[s]
            raf.seek(frame * BYTES_PER_FRAME)
            raf.readFully(scratch, 0, bytes)
            var p = 0
            for (i in 0 until count) {
                val l = ((scratch[p].toInt() and 0xFF) or (scratch[p + 1].toInt() shl 8)).toShort()
                val r = ((scratch[p + 2].toInt() and 0xFF) or (scratch[p + 3].toInt() shl 8)).toShort()
                outLeft[i] += g * l / 32768f
                outRight[i] += g * r / 32768f
                p += 4
            }
        }
        true
    }

    private fun markReady(trackId: Long, unit: Int) = synchronized(readLock) {
        openSet(trackId)?.ready?.set(unit)
    }

    private fun closeIfOpen(trackId: Long) = synchronized(readLock) {
        openSets.remove(trackId)?.close()
    }

    // ─── Separating ────────────────────────────────────────────────────────────────────────────────────────

    /**
     * Separates [track] if it is not already, starting from [startMs] (where the listener is). Does nothing when the
     * same track is under way or done.
     */
    @Synchronized
    fun ensure(track: Track, sourceUrl: String, headers: Map<String, String>, startMs: Long) {
        val trackId = track.id
        val clearing = cacheClearJob?.takeIf { it.isActive }
        if (clearing == null && isComplete(trackId)) {
            _state.value = State.Ready(trackId)
            runCatching { onReady?.invoke(trackId) }
            return
        }
        if (jobTrackId == trackId && job?.isActive == true) return
        if (!isModelReady() || !hasEnoughMemory()) return
        job?.cancel()
        jobTrackId = trackId
        job = scope.launch {
            try {
                clearing?.join()
                separationLock.withLock {
                    // Coroutine cancellation cannot stop the native inference call mid-flight.
                    coroutineContext.ensureActive()
                    _state.value = State.Preparing(trackId)
                    val t0 = System.currentTimeMillis()
                    val pcm = decode(track, sourceUrl, headers)
                    separate(trackId, pcm, startMs)
                    coroutineContext.ensureActive()
                    Logger.i(TAG, "Separated $trackId in ${System.currentTimeMillis() - t0} ms")
                    _state.value = State.Ready(trackId)
                    runCatching { onReady?.invoke(trackId) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                if (_state.value.let { it is State.Preparing && it.trackId == trackId || it is State.Separating && it.trackId == trackId }) {
                    _state.value = State.Idle
                }
                throw e
            } catch (e: Throwable) {
                Logger.e(TAG, "Separation failed for $trackId: ${e.message}", e)
                _state.value = State.Failed(trackId, e.message ?: e.javaClass.simpleName)
            } finally {
                releaseSessionLater()
            }
        }
    }

    @Synchronized
    fun cancel() {
        job?.cancel()
        job = null
        jobTrackId = null
    }

    /** The song as 16-bit stereo at [SAMPLE_RATE], from the local copy when there is one. */
    private suspend fun decode(track: Track, sourceUrl: String, headers: Map<String, String>): ShortArray {
        val local = com.alananasss.kittytune.data.cache.AudioCache.lookup(track)
            ?: com.alananasss.kittytune.data.DownloadManager.getLocalTrack(track.id)?.takeIf { it.matchesPlayback(track) }
                ?.localAudioPath?.let { File(it) }?.takeIf { it.exists() }
            ?: sourceUrl.removePrefix("file://").let { File(it) }.takeIf { it.exists() }
            ?: if (sourceUrl.contains(".m3u8")) com.alananasss.kittytune.audio.ClearStreamCache.ensure(sourceUrl) else null
        val grabber = if (local != null) FFmpegFrameGrabber(local) else FFmpegFrameGrabber(sourceUrl).apply {
            if (headers.isNotEmpty()) setOption("headers", headers.entries.joinToString("\r\n") { "${it.key}: ${it.value}" } + "\r\n")
            setOption("reconnect", "1")
            setOption("rw_timeout", "15000000")
        }
        grabber.sampleRate = SAMPLE_RATE
        grabber.audioChannels = 2
        grabber.sampleMode = FrameGrabber.SampleMode.SHORT
        val out = java.io.ByteArrayOutputStream(SAMPLE_RATE * 4 * 240)
        try {
            grabber.start()
            val bb = ByteBuffer.allocate(64 * 1024).order(ByteOrder.LITTLE_ENDIAN)
            while (true) {
                coroutineContext.ensureActive()
                val frame = grabber.grabSamples() ?: break
                val buf = frame.samples?.firstOrNull() as? java.nio.ShortBuffer ?: continue
                while (buf.hasRemaining()) {
                    bb.clear()
                    while (buf.hasRemaining() && bb.remaining() >= 2) bb.putShort(buf.get())
                    out.write(bb.array(), 0, bb.position())
                }
            }
        } finally {
            runCatching { grabber.stop() }
            runCatching { grabber.release() }
        }
        val bytes = out.toByteArray()
        check(bytes.size > SAMPLE_RATE * 4) { "Audio decoding produced too little" }
        val shorts = ShortArray(bytes.size / 2)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
        return shorts
    }

    /** Units in the order they are wanted: the one at [startUnit], what follows, then what came before, backwards. */
    internal fun unitOrder(count: Int, startUnit: Int): List<Int> {
        if (count <= 0) return emptyList()
        val s = startUnit.coerceIn(0, count - 1)
        return (s until count).toList() + (0 until s).reversed()
    }

    private suspend fun separate(trackId: Long, pcm: ShortArray, startMs: Long) {
        val totalFrames = (pcm.size / 2).toLong()
        val count = unitCount(totalFrames)
        val trackDir = dirFor(trackId)
        val currentBytes = trackDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        val newBytes = totalFrames * BYTES_PER_FRAME * Stem.entries.size
        check(canAllocateStemCache(cacheBytes() - currentBytes, newBytes, AppDirs.dataDir.usableSpace)) {
            "Not enough stem-cache space. Clear the stem cache or free disk space."
        }
        closeIfOpen(trackId)
        trackDir.apply { deleteRecursively(); mkdirs() }
        // The four parts, full length from the start, filled in window by window.
        val writers = Stem.entries.map { RandomAccessFile(stemFile(trackId, it), "rw").apply { setLength(totalFrames * BYTES_PER_FRAME) } }
        _state.value = State.Separating(trackId, 0, count)
        val sess = session()
        val env = OrtEnvironment.getEnvironment()
        val input = FloatBuffer.allocate(2 * WINDOW)
        val out = ByteArray(UNIT * BYTES_PER_FRAME)
        var done = 0
        try {
            for (unit in unitOrder(count, ((startMs * SAMPLE_RATE / 1000) / UNIT).toInt())) {
                coroutineContext.ensureActive()
                val start = unit.toLong() * UNIT
                val keep = minOf(UNIT.toLong(), totalFrames - start).toInt()
                val from = start - CONTEXT_FRAMES
                // Planar input [1, 2, WINDOW]: left then right, zeros past either end of the song.
                input.clear()
                for (ch in 0 until 2) {
                    for (i in 0 until WINDOW) {
                        val f = from + i
                        input.put(if (f < 0 || f >= totalFrames) 0f else pcm[(f * 2 + ch).toInt()] / 32768f)
                    }
                }
                input.flip()
                OnnxTensor.createTensor(env, input, longArrayOf(1, 2, WINDOW.toLong())).use { tensor ->
                    sess.run(mapOf("mix" to tensor)).use { result ->
                        // [1, 4, 2, WINDOW], sources in Stem order.
                        val stems = (result.get(0) as OnnxTensor).floatBuffer
                        for (s in Stem.entries.indices) {
                            var p = 0
                            for (i in 0 until keep) {
                                val at = CONTEXT_FRAMES + i
                                val l = stems.get(((s * 2 + 0) * WINDOW) + at)
                                val r = stems.get(((s * 2 + 1) * WINDOW) + at)
                                val li = (if (l.isNaN()) 0f else l.coerceIn(-1f, 1f) * 32767f).toInt()
                                val ri = (if (r.isNaN()) 0f else r.coerceIn(-1f, 1f) * 32767f).toInt()
                                out[p] = li.toByte(); out[p + 1] = (li shr 8).toByte()
                                out[p + 2] = ri.toByte(); out[p + 3] = (ri shr 8).toByte()
                                p += 4
                            }
                            writers[s].seek(start * BYTES_PER_FRAME)
                            writers[s].write(out, 0, keep * BYTES_PER_FRAME)
                        }
                    }
                }
                markReady(trackId, unit)
                done++
                _state.value = State.Separating(trackId, done, count)
            }
        } finally {
            writers.forEach { runCatching { it.close() } }
        }
        doneFile(trackId).writeText("1")
        closeIfOpen(trackId)
    }

    /** What the separated parts of every track take on disk. */
    fun cacheBytes(): Long = File(AppDirs.dataDir, "stems4").walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    @Synchronized
    fun clearCache() {
        cancel()
        if (cacheClearJob?.isActive == true) return
        cacheClearJob = scope.launch {
            separationLock.withLock {
                synchronized(readLock) {
                    cacheClearing = true
                    openSets.values.forEach { it.close() }
                    openSets.clear()
                }
                try {
                    File(AppDirs.dataDir, "stems4").deleteRecursively()
                    _state.value = State.Idle
                } finally {
                    synchronized(readLock) { cacheClearing = false }
                }
            }
        }
    }
}
