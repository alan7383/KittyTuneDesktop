package com.alananasss.kittytune.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.alananasss.kittytune.audio.VolumeCurve
import com.alananasss.kittytune.audio.openPlaybackLine
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.YoutubeAudioResolver
import com.alananasss.kittytune.data.artist.ArtistClips.ClipStream
import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.nio.ShortBuffer
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.SourceDataLine

/**
 * Plays either a muxed music video or paired video and audio streams. The output line's played
 * sample count clocks the pictures. Each separate audio read stays close to the video timestamp.
 */
class ClipPlayback(
    private val scope: CoroutineScope,
) {

    /** The clip's own volume, 0 to 1 on the same curve as the music's; it starts at the music's so a clip is as loud as a song. */
    var volume by mutableFloatStateOf(MusicManager.getVolume())

    var frame by mutableStateOf<ImageBitmap?>(null)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var isLoading by mutableStateOf(true)
        private set
    var isPaused by mutableStateOf(false)
        private set
    var hasEnded by mutableStateOf(false)
        private set
    var hasFailed by mutableStateOf(false)
        private set

    private var pendingSeekMs = AtomicLong(NO_SEEK)
    private var job: Job? = null
    private val decoderLock = Mutex()

    internal fun play(streams: List<ClipStream>, startMs: Long = 0, paused: Boolean = false) {
        job?.cancel()
        hasEnded = false
        hasFailed = false
        isLoading = true
        isPaused = paused
        positionMs = startMs
        frame = null
        val seek = AtomicLong(startMs.takeIf { it > 0 } ?: NO_SEEK)
        pendingSeekMs = seek
        job = scope.launch(Dispatchers.IO) {
            decoderLock.withLock {
                for (stream in streams) {
                    try {
                        decode(stream, seek)
                        return@launch
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        ensureActive()
                        Logger.w("ClipPlayback", "Could not play ${stream.height}p: ${e.javaClass.simpleName}")
                        isLoading = true
                        frame = null
                        seek.compareAndSet(NO_SEEK, positionMs)
                    }
                }
                hasFailed = true
                isLoading = false
            }
        }
    }

    fun togglePause() {
        if (hasEnded) {
            hasEnded = false
            seekTo(0L)
        }
        isPaused = !isPaused
    }

    fun seekTo(ms: Long) {
        pendingSeekMs.set(ms.coerceAtLeast(0L))
        positionMs = ms
    }

    fun stop() {
        job?.cancel()
    }

    private data class DecodedVideo(
        val timestampUs: Long,
        val bitmap: ImageBitmap,
        val generation: Long,
    )

    private suspend fun CoroutineScope.decode(stream: ClipStream, pendingSeekMs: AtomicLong) {
        runCatching { avutil.av_log_set_level(avutil.AV_LOG_ERROR) }
        val video = openGrabber(stream.videoUrl)
        var audio: FFmpegFrameGrabber? = null
        var line: SourceDataLine? = null
        val videoQueue = Channel<DecodedVideo>(capacity = 3)
        val generation = AtomicLong()
        try {
            video.start()
            if (stream.audioUrl != null) {
                audio = openGrabber(stream.audioUrl)
                audio.start()
            }
            check(video.imageWidth > 0 && video.imageHeight > 0)
            durationMs = video.lengthInTime / 1000
            val audioReader = audio ?: video
            val sampleRate = audioReader.sampleRate
            val channels = audioReader.audioChannels
            check(sampleRate > 0 && channels > 0)
            line = openPlaybackLine(
                AudioFormat(sampleRate.toFloat(), 16, channels, true, false),
                sampleRate * channels * 2 * LINE_BUFFER_MS / 1000,
            )
            line.start()
            currentCoroutineContext().ensureActive()
            val clock = Clock(line, sampleRate)
            var bytes = ByteArray(0)
            isLoading = false

            coroutineScope {
                val presenter = launch(Dispatchers.Default) {
                    for (video in videoQueue) {
                        if (!isActive) break
                        if (video.generation != generation.get()) continue
                        var aheadUs = video.timestampUs - clock.nowUs()
                        if (aheadUs < -LATE_FRAME_US) continue
                        if (aheadUs > MAX_AHEAD_US) {
                            clock.restartAt(video.timestampUs)
                            aheadUs = 0L
                        }
                        while (aheadUs > 0 && isActive && !isPaused && pendingSeekMs.get() == NO_SEEK) {
                            delay((aheadUs / 1000).coerceIn(1L, FRAME_WAIT_STEP_MS))
                            aheadUs = video.timestampUs - clock.nowUs()
                        }
                        while (isActive && isPaused && pendingSeekMs.get() == NO_SEEK) {
                            delay(PAUSED_POLL_MS)
                        }
                        if (isActive && !isPaused && video.generation == generation.get() && pendingSeekMs.get() == NO_SEEK) {
                            frame = video.bitmap
                            positionMs = video.timestampUs / 1000
                        }
                    }
                }

                var audioTimestampUs = -1L
                var audioEnded = false
                var previousVideoTimestamp = 0L
                var sawFrame = false
                var wroteAudio = false
                fun writeAudio(next: org.bytedeco.javacv.Frame) {
                    val samples = next.samples ?: return
                    val buffers = samples.map { it as? ShortBuffer ?: return }
                    if (buffers.isEmpty()) return
                    val count = buffers.minOf { it.remaining() }
                    val totalBytes = count * buffers.size * 2
                    if (bytes.size < totalBytes) bytes = ByteArray(totalBytes)
                    val gain = VolumeCurve.sliderToAmplitude(volume)
                    var index = 0
                    for (sample in 0 until count) {
                        for (buffer in buffers) {
                            val value = (buffer.get(buffer.position() + sample) * gain).toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            bytes[index++] = value.toByte()
                            bytes[index++] = (value shr 8).toByte()
                        }
                    }
                    if (totalBytes > 0) {
                        line.write(bytes, 0, totalBytes)
                        wroteAudio = true
                    }
                }
                try {
                    while (isActive) {
                        val seekMs = pendingSeekMs.getAndSet(NO_SEEK)
                        if (seekMs != NO_SEEK) {
                            generation.incrementAndGet()
                            while (videoQueue.tryReceive().isSuccess) {}
                            line.flush()
                            val targetUs = seekMs.coerceAtMost(durationMs.takeIf { it > 0 } ?: seekMs) * 1000
                            video.setTimestamp(targetUs)
                            audio?.setTimestamp(targetUs)
                            audioTimestampUs = targetUs - 1
                            previousVideoTimestamp = targetUs
                            audioEnded = false
                            clock.restartAt(targetUs)
                            hasEnded = false
                        }
                        if (isPaused) {
                            line.stop()
                            while (isActive && isPaused && pendingSeekMs.get() == NO_SEEK) delay(PAUSED_POLL_MS)
                            line.start()
                            clock.restartAt(positionMs * 1000)
                            continue
                        }
                        val next = if (audio != null) video.grabImage() else video.grab()
                        ensureActive()
                        if (next == null) {
                            check(sawFrame && wroteAudio) { "Clip ended without both video and audio" }
                            line.drain()
                            if (pendingSeekMs.get() != NO_SEEK) continue
                            hasEnded = true
                            isPaused = true
                            continue
                        }
                        val timestampUs = next.timestamp
                        if (audio == null) {
                            writeAudio(next)
                        } else {
                            while (!audioEnded && audioTimestampUs < timestampUs + AUDIO_LEAD_US && isActive) {
                                val decodedAudio = audio.grabSamples()
                                if (decodedAudio == null) {
                                    audioEnded = true
                                } else {
                                    audioTimestampUs = decodedAudio.timestamp
                                    if (audioTimestampUs >= previousVideoTimestamp - AUDIO_LEAD_US) writeAudio(decodedAudio)
                                }
                            }
                            previousVideoTimestamp = timestampUs
                        }
                        if (next.image != null) {
                            val bitmap = toBitmap(next) ?: continue
                            sawFrame = true
                            val decoded = DecodedVideo(timestampUs, bitmap, generation.get())
                            while (isActive && videoQueue.trySend(decoded).isFailure) {
                                if (pendingSeekMs.get() != NO_SEEK || isPaused) break
                                delay(5L)
                            }
                        }
                    }
                } finally {
                    presenter.cancel()
                }
            }
        } finally {
            videoQueue.close()
            runCatching { line?.close() }
            runCatching { audio?.release() }
            runCatching { video.release() }
        }
    }

    private fun openGrabber(url: String): FFmpegFrameGrabber = FFmpegFrameGrabber(url).apply {
        val headers = YoutubeAudioResolver.requestHeaders(url)
        headers["User-Agent"]?.let { setOption("user_agent", it) }
        val otherHeaders = headers.filterKeys { it != "User-Agent" }
        if (otherHeaders.isNotEmpty()) {
            setOption("headers", otherHeaders.entries.joinToString("") { (key, value) -> "$key: $value\r\n" })
        }
        setOption("rw_timeout", "8000000")
        setOption("reconnect", "1")
        setOption("reconnect_streamed", "1")
        setOption("reconnect_delay_max", "2")
        setOption("probesize", "262144")
        setOption("analyzeduration", "500000")
        setOption("fflags", "nobuffer")
        setVideoOption("threads", "auto")
        sampleFormat = avutil.AV_SAMPLE_FMT_S16
        pixelFormat = avutil.AV_PIX_FMT_BGRA
    }

    /** One decoded picture (BGRA, as the grabber was asked for) as an image Compose can draw. */
    private fun toBitmap(decoded: org.bytedeco.javacv.Frame): ImageBitmap? {
        val buffer = decoded.image?.firstOrNull() as? java.nio.ByteBuffer ?: return null
        val width = decoded.imageWidth
        val height = decoded.imageHeight
        if (width <= 0 || height <= 0) return null
        val pixels = ByteArray(decoded.imageStride * height)
        buffer.duplicate().get(pixels, 0, minOf(pixels.size, buffer.remaining()))
        val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        return Image.makeRaster(info, pixels, decoded.imageStride).toComposeImageBitmap()
    }

    /** Where playback is, in microseconds: the sound actually played, or the wall clock when there is none. */
    private class Clock(private val line: SourceDataLine?, private val sampleRate: Int) {
        private var baseUs = 0L
        private var baseFrames = line?.longFramePosition ?: 0L
        private var baseNanos = System.nanoTime()

        @Synchronized
        fun restartAt(us: Long) {
            baseUs = us
            baseFrames = line?.longFramePosition ?: 0L
            baseNanos = System.nanoTime()
        }

        @Synchronized
        fun nowUs(): Long {
            val wallUs = baseUs + (System.nanoTime() - baseNanos) / 1000
            if (line == null || sampleRate <= 0) return wallUs
            val audioUs = baseUs + (line.longFramePosition - baseFrames) * 1_000_000L / sampleRate
            return if (audioUs < wallUs - AUDIO_UNDERRUN_TOLERANCE_US) {
                wallUs - AUDIO_UNDERRUN_TOLERANCE_US
            } else {
                audioUs
            }
        }
    }

    private companion object {
        const val NO_SEEK = -1L
        const val LINE_BUFFER_MS = 250
        const val AUDIO_LEAD_US = 120_000L
        const val PAUSED_POLL_MS = 40L

        /** A picture this far behind the sound is skipped rather than shown late. */
        const val LATE_FRAME_US = 120_000L

        /** Maximum time ahead before forcing clock resync (prevents indefinite freezing on stream discontinuity). */
        const val MAX_AHEAD_US = 500_000L

        /** Maximum audio clock drift behind wall time before fallback to prevent underrun deadlocks. */
        const val AUDIO_UNDERRUN_TOLERANCE_US = 150_000L

        /** How often a picture that is not due yet looks at the clock again. */
        const val FRAME_WAIT_STEP_MS = 8L
    }
}

/**
 * Lightweight muted video-only decoder for hovering over a clip card (YouTube-style instant preview from 0:00).
 *
 * Uses direct Skia BGRA frames (no AWT, no audio output line) and aggressive FFmpeg low-latency probe options so
 * the first frame lands within a fraction of a second without touching music playback. At most one hover preview
 * decodes at a time across the app via [activePreviewOwner].
 */
class ClipPreviewPlayback(
    private val scope: CoroutineScope,
) {
    var frame by mutableStateOf<ImageBitmap?>(null)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var isLoading by mutableStateOf(false)
        private set

    private var job: Job? = null
    private val activeCall = java.util.concurrent.atomic.AtomicReference<okhttp3.Call?>(null)
    private val runId = AtomicLong(0L)

    internal fun start(streams: List<ClipStream>) {
        if (streams.isEmpty()) {
            stop()
            return
        }
        val previous = activePreview.getAndSet(this)
        if (previous != null && previous !== this) previous.stop()
        val myRun = runId.incrementAndGet()
        activeCall.getAndSet(null)?.cancel()
        job?.cancel()
        frame = null
        positionMs = 0L
        durationMs = 0L
        isLoading = true
        job = scope.launch(Dispatchers.IO) {
            for (stream in streams) {
                if (!isActive || runId.get() != myRun) return@launch
                try {
                    if (stream.isVideoOnlyMp4) {
                        decodePreviewViaOkHttp(stream, myRun)
                    } else {
                        decodePreviewDirect(stream, myRun)
                    }
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!isActive || runId.get() != myRun) return@launch
                    // If OkHttp streaming failed on a non-streamable container, try direct FFmpeg before next stream.
                    if (stream.isVideoOnlyMp4) {
                        try {
                            decodePreviewDirect(stream, myRun)
                            return@launch
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            if (!isActive || runId.get() != myRun) return@launch
                        }
                    }
                    Logger.w("ClipPreviewPlayback", "Preview failed for ${stream.height}p: ${e.javaClass.simpleName}")
                }
            }
            if (runId.get() == myRun) isLoading = false
        }
    }

    fun stop() {
        runId.incrementAndGet()
        activePreview.compareAndSet(this, null)
        activeCall.getAndSet(null)?.cancel()
        job?.cancel()
        job = null
        isLoading = false
        frame = null
        positionMs = 0L
    }

    /**
     * Streams a video-only DASH MP4 over OkHttp's warm HTTP/2 connection pool directly into FFmpeg.
     * When the first 64 KB were prefetched into RAM, decoding starts immediately at 0 ms while the rest of the
     * stream is fetched asynchronously with `Range: bytes=65536-`. Cancelling the hover aborts the OkHttp [Call]
     * in <1 ms instead of blocking in native C I/O.
     */
    private suspend fun CoroutineScope.decodePreviewViaOkHttp(stream: ClipStream, myRun: Long) {
        runCatching { avutil.av_log_set_level(avutil.AV_LOG_ERROR) }
        var firstLoop = true
        while (isActive && runId.get() == myRun) {
            val head = if (firstLoop) com.alananasss.kittytune.data.artist.ArtistClips.cachedPreviewHead(stream.videoUrl) else null
            firstLoop = false
            if (head != null && head.isNotEmpty()) {
                val chained = PrefetchedPreviewStream(
                    head = head,
                    url = stream.videoUrl,
                    activeCall = activeCall,
                    isStillActive = { isActive && runId.get() == myRun },
                )
                var grabber: FFmpegFrameGrabber? = null
                try {
                    grabber = com.alananasss.kittytune.audio.grabberFromStream(chained, 0).apply {
                        format = "mp4"
                        configureFastPreviewOptions(this)
                    }
                    grabber.start()
                    val reachedEnd = presentFrames(grabber, myRun)
                    if (!reachedEnd) return
                } finally {
                    runCatching { grabber?.stop() }
                    runCatching { grabber?.release() }
                    runCatching { chained.close() }
                }
                continue
            }

            val req = okhttp3.Request.Builder().url(stream.videoUrl).get()
            YoutubeAudioResolver.requestHeaders(stream.videoUrl).forEach { (k, v) -> req.header(k, v) }
            val call = com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient().newCall(req.build())
            activeCall.set(call)
            var response: okhttp3.Response? = null
            var grabber: FFmpegFrameGrabber? = null
            try {
                response = call.execute()
                check(response.isSuccessful) { "HTTP ${response.code}" }
                val body = response.body
                val input = java.io.BufferedInputStream(body.byteStream(), 16 * 1024)
                grabber = com.alananasss.kittytune.audio.grabberFromStream(input, 0).apply {
                    format = "mp4"
                    configureFastPreviewOptions(this)
                }
                grabber.start()
                val reachedEnd = presentFrames(grabber, myRun)
                if (!reachedEnd) return
            } finally {
                activeCall.compareAndSet(call, null)
                runCatching { call.cancel() }
                runCatching { grabber?.stop() }
                runCatching { grabber?.release() }
                runCatching { response?.close() }
            }
        }
    }

    /**
     * Serves prefetched [head] bytes from RAM immediately (zero network latency) while asynchronously opening
     * the tail (`Range: bytes=${head.size}-`) via OkHttp so playback continues seamlessly past the initial ~2.5 s.
     */
    private class PrefetchedPreviewStream(
        private val head: ByteArray,
        url: String,
        private val activeCall: java.util.concurrent.atomic.AtomicReference<okhttp3.Call?>,
        private val isStillActive: () -> Boolean,
    ) : java.io.InputStream() {
        private var headOffset = 0
        @Volatile private var closed = false
        private val tailReady = java.util.concurrent.CompletableFuture<Pair<okhttp3.Response, java.io.InputStream>?>()
        private var tailCall: okhttp3.Call? = null
        private var tailResponse: okhttp3.Response? = null
        private var tailInput: java.io.InputStream? = null

        init {
            val req = okhttp3.Request.Builder()
                .url(url)
                .header("Range", "bytes=${head.size}-")
                .get()
            YoutubeAudioResolver.requestHeaders(url).forEach { (k, v) -> req.header(k, v) }
            val call = com.alananasss.kittytune.data.network.ProxyManager.getOkHttpClient().newCall(req.build())
            tailCall = call
            activeCall.set(call)
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    tailReady.complete(null)
                }

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    if (closed || !isStillActive() || !response.isSuccessful) {
                        runCatching { response.close() }
                        tailReady.complete(null)
                        return
                    }
                    val stream = java.io.BufferedInputStream(response.body.byteStream(), 16 * 1024)
                    if (!tailReady.complete(response to stream)) {
                        runCatching { response.close() }
                    }
                }
            })
        }

        private fun ensureTail(): java.io.InputStream? {
            tailInput?.let { return it }
            if (closed || !isStillActive()) return null
            val pair = runCatching { tailReady.get() }.getOrNull() ?: return null
            if (closed) {
                runCatching { pair.first.close() }
                return null
            }
            tailResponse = pair.first
            tailInput = pair.second
            return pair.second
        }

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n == -1) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (closed || !isStillActive()) return -1
            if (len == 0) return 0
            if (headOffset < head.size) {
                val n = minOf(len, head.size - headOffset)
                System.arraycopy(head, headOffset, b, off, n)
                headOffset += n
                return n
            }
            val tail = ensureTail() ?: return -1
            return try {
                tail.read(b, off, len)
            } catch (_: java.io.IOException) {
                -1
            }
        }

        override fun close() {
            if (closed) return
            closed = true
            tailCall?.let {
                activeCall.compareAndSet(it, null)
                runCatching { it.cancel() }
            }
            if (!tailReady.isDone) {
                tailReady.complete(null)
            } else {
                runCatching { tailReady.getNow(null)?.first?.close() }
            }
            runCatching { tailInput?.close() }
            runCatching { tailResponse?.close() }
        }
    }

    private suspend fun CoroutineScope.decodePreviewDirect(stream: ClipStream, myRun: Long) {
        runCatching { avutil.av_log_set_level(avutil.AV_LOG_ERROR) }
        val grabber = openPreviewGrabber(stream.videoUrl)
        try {
            grabber.start()
            while (isActive && runId.get() == myRun) {
                val reachedEnd = presentFrames(grabber, myRun)
                if (!reachedEnd) return
                runCatching { grabber.setVideoTimestamp(0L) }.onFailure { grabber.restart() }
            }
        } finally {
            runCatching { grabber.stop() }
            runCatching { grabber.release() }
        }
    }

    /** Presents frames in real time from [grabber]. Returns true if EOF was reached cleanly (to loop). */
    private suspend fun CoroutineScope.presentFrames(grabber: FFmpegFrameGrabber, myRun: Long): Boolean {
        check(grabber.imageWidth > 0 && grabber.imageHeight > 0)
        val totalMs = (grabber.lengthInTime / 1000L).coerceAtLeast(0L)
        if (totalMs > 0L && runId.get() == myRun) durationMs = totalMs
        currentCoroutineContext().ensureActive()

        var firstPtsUs = -1L
        var startWallNanos = System.nanoTime()
        var lastPresentedPtsUs = -PREVIEW_MIN_FRAME_INTERVAL_US
        var sawFrame = false

        while (isActive && runId.get() == myRun) {
            val next = grabber.grabImage()
            ensureActive()
            if (runId.get() != myRun) return false
            if (next == null) {
                check(sawFrame) { "Preview ended with no video frames" }
                positionMs = 0L
                return true
            }
            if (next.image == null) continue

            val ptsUs = next.timestamp.coerceAtLeast(0L)
            if (firstPtsUs < 0L) {
                firstPtsUs = ptsUs
                startWallNanos = System.nanoTime()
            }
            // Cap card preview to ~25 fps so 60 fps clips don't waste CPU converting frames for a small tile.
            if (sawFrame && ptsUs - lastPresentedPtsUs < PREVIEW_MIN_FRAME_INTERVAL_US) continue

            val targetUs = ptsUs - firstPtsUs
            val elapsedUs = (System.nanoTime() - startWallNanos) / 1_000L
            var aheadUs = targetUs - elapsedUs
            if (sawFrame && aheadUs < -PREVIEW_LATE_FRAME_US) continue
            if (aheadUs > PREVIEW_MAX_AHEAD_US) {
                firstPtsUs = ptsUs
                startWallNanos = System.nanoTime()
                aheadUs = 0L
            }
            while (aheadUs > 0L && isActive && runId.get() == myRun) {
                delay((aheadUs / 1_000L).coerceIn(1L, PREVIEW_WAIT_STEP_MS))
                aheadUs = targetUs - (System.nanoTime() - startWallNanos) / 1_000L
            }
            ensureActive()
            if (runId.get() != myRun) return false

            val bitmap = frameToBitmap(next) ?: continue
            sawFrame = true
            lastPresentedPtsUs = ptsUs
            isLoading = false
            frame = bitmap
            positionMs = ptsUs / 1_000L
        }
        return false
    }

    private fun configureFastPreviewOptions(grabber: FFmpegFrameGrabber) {
        // Minimal probe + zero analyze duration: MP4 moov at byte 0 already declares codec, size and duration,
        // so FFmpeg yields the very first frame immediately instead of buffering hundreds of KB.
        grabber.setOption("probesize", "32768")
        grabber.setOption("analyzeduration", "0")
        grabber.setOption("fflags", "nobuffer+discardcorrupt")
        grabber.setOption("flags", "low_delay")
        grabber.setVideoOption("threads", "2")
        grabber.pixelFormat = avutil.AV_PIX_FMT_BGRA
    }

    private fun openPreviewGrabber(url: String): FFmpegFrameGrabber = FFmpegFrameGrabber(url).apply {
        val headers = YoutubeAudioResolver.requestHeaders(url)
        headers["User-Agent"]?.let { setOption("user_agent", it) }
        val otherHeaders = headers.filterKeys { it != "User-Agent" }
        if (otherHeaders.isNotEmpty()) {
            setOption("headers", otherHeaders.entries.joinToString("") { (key, value) -> "$key: $value\r\n" })
        }
        setOption("rw_timeout", "6000000")
        setOption("reconnect", "1")
        setOption("reconnect_streamed", "1")
        setOption("reconnect_delay_max", "2")
        configureFastPreviewOptions(this)
    }

    private fun frameToBitmap(decoded: org.bytedeco.javacv.Frame): ImageBitmap? {
        val buffer = decoded.image?.firstOrNull() as? java.nio.ByteBuffer ?: return null
        val width = decoded.imageWidth
        val height = decoded.imageHeight
        if (width <= 0 || height <= 0) return null
        val pixels = ByteArray(decoded.imageStride * height)
        buffer.duplicate().get(pixels, 0, minOf(pixels.size, buffer.remaining()))
        val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        return Image.makeRaster(info, pixels, decoded.imageStride).toComposeImageBitmap()
    }

    companion object {
        private val decoderWarmed = java.util.concurrent.atomic.AtomicBoolean(false)

        /** Loads native FFmpeg libraries ahead of the first hover so the first preview pays zero native-init delay. */
        internal fun warmUpDecoder() {
            if (!decoderWarmed.compareAndSet(false, true)) return
            runCatching {
                FFmpegFrameGrabber.tryLoad()
                avutil.av_log_set_level(avutil.AV_LOG_ERROR)
            }
        }

        private val activePreview = java.util.concurrent.atomic.AtomicReference<ClipPreviewPlayback?>(null)
        private const val PREVIEW_MIN_FRAME_INTERVAL_US = 40_000L
        private const val PREVIEW_LATE_FRAME_US = 150_000L
        private const val PREVIEW_MAX_AHEAD_US = 600_000L
        private const val PREVIEW_WAIT_STEP_MS = 16L
    }
}
