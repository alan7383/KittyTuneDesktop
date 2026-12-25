package com.alananasss.kittytune.ui.player.cover

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.alananasss.kittytune.audio.grabberFromStream
import com.alananasss.kittytune.audio.releaseUnlockedQuietly
import com.alananasss.kittytune.audio.startUnlocked
import com.alananasss.kittytune.data.cover.Bars
import com.alananasss.kittytune.data.cover.BlackBars
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.Frame
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max

/**
 * Shows the pictures of [url] at the times [targetMs] asks for, until cancelled. The sound is never decoded.
 *
 * [targetMs] is the only clock: pictures that are early wait, late ones are dropped unseen, and a target that jumps
 * (a seek, a loop, a song starting over) moves the video there. [onBars] gets the black bars found in the pictures.
 */
internal suspend fun decodeMusicVideo(
    url: String,
    maxDimension: Int,
    minFrameGapMs: Long,
    targetMs: () -> Long,
    onBars: (Bars) -> Unit = {},
    emit: (ImageBitmap) -> Unit,
) = withContext(Dispatchers.IO) {
    runCatching { avutil.av_log_set_level(avutil.AV_LOG_ERROR) }
    val stream = PiecewiseStream.open(url)
    // Cancelling has to reach a read that is waiting for the network inside FFmpeg.
    val closing = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            stream.shutdown()
        }
    }
    var opened: FFmpegFrameGrabber? = null
    try {
        val grabber = openMusicVideo(stream, maxDimension).also { opened = it }
        val lengthMs = grabber.lengthInTime / 1000
        var frame: Frame? = null
        var reachedMs = 0L
        var shownMs = Long.MIN_VALUE
        var ended = false
        var seekedAt = 0L
        var lastTarget = targetMs()
        val blackBars = BlackBars()
        var bars = Bars.None
        var checkedMs = Long.MIN_VALUE

        fun seek(toMs: Long) {
            val last = (lengthMs - END_MARGIN_MS).coerceAtLeast(0L)
            grabber.setVideoTimestamp(toMs.coerceIn(0L, if (lengthMs > 0) last else Long.MAX_VALUE) * 1000)
            frame = null
            shownMs = Long.MIN_VALUE
            reachedMs = toMs
            ended = false
            seekedAt = System.nanoTime() / 1_000_000L
        }
        if (lastTarget > JUMP_MS) seek(lastTarget)

        while (isActive) {
            val target = targetMs()
            val jumped = abs(target - lastTarget) > JUMP_MS
            lastTarget = target
            val behind = target - reachedMs
            // A slow connection stays behind for a while after a seek; seeking again at once would never catch up.
            val settled = System.nanoTime() / 1_000_000L - seekedAt > SEEK_SETTLE_MS
            if (behind < -JUMP_MS || !ended && behind > JUMP_MS && (jumped || settled)) {
                seek(target)
                continue
            }
            if (ended) {
                // The last picture stays up for the seconds a song outlasts its video.
                delay(IDLE_MS)
                continue
            }
            val next = frame ?: grabber.grabImage()
            if (next == null) {
                if (lengthMs > 0 && reachedMs < lengthMs - JUMP_MS * 2) throw IOException("The video stopped early")
                ended = true
                continue
            }
            frame = next
            val atMs = next.timestamp / 1000
            reachedMs = atMs
            val early = atMs - target
            if (early > 0) {
                delay(early.coerceAtMost(WAIT_STEP_MS))
                continue
            }
            frame = null
            val first = shownMs == Long.MIN_VALUE
            if (!first && (atMs - shownMs < minFrameGapMs || early < -LATE_MS && atMs - shownMs < CATCH_UP_GAP_MS)) continue
            if (checkedMs == Long.MIN_VALUE || abs(atMs - checkedMs) >= BARS_CHECK_MS) {
                checkedMs = atMs
                val found = next.lookForBars(blackBars)
                if (found != bars) onBars(found)
                bars = found
            }
            toBitmap(next)?.let(emit)
            shownMs = atMs
        }
    } finally {
        closing.cancel()
        stream.shutdown()
        opened?.releaseUnlockedQuietly()
    }
}

private fun openMusicVideo(stream: PiecewiseStream, maxDimension: Int): FFmpegFrameGrabber {
    val probe = openGrabber(stream, null)
    val longest = max(probe.imageWidth, probe.imageHeight)
    if (longest <= maxDimension) return probe
    // The size is known only once open, and the picture buffers are made for it: opened again, scaled.
    val scale = maxDimension.toDouble() / longest
    val size = (probe.imageWidth * scale).toInt() to (probe.imageHeight * scale).toInt()
    probe.releaseUnlockedQuietly()
    return openGrabber(stream, size)
}

/** Opened outside JavaCV's process-wide lock, so a slow video never keeps the music waiting. */
private fun openGrabber(stream: PiecewiseStream, size: Pair<Int, Int>?): FFmpegFrameGrabber {
    stream.reset()
    // The size limit is what makes the stream seekable for FFmpeg.
    val grabber = grabberFromStream(stream, Int.MAX_VALUE).apply {
        format = "mp4"
        setVideoOption("threads", "auto")
        pixelFormat = avutil.AV_PIX_FMT_BGRA
        size?.let { (width, height) ->
            imageWidth = width
            imageHeight = height
        }
    }
    try {
        grabber.startUnlocked()
    } catch (e: Exception) {
        grabber.releaseUnlockedQuietly()
        throw e
    }
    return grabber
}

private fun Frame.lookForBars(finder: BlackBars): Bars {
    val pixels = image?.firstOrNull() as? ByteBuffer ?: return Bars.None
    return finder.look(imageWidth, imageHeight) { x, y ->
        val at = y * imageStride + x * 4
        maxOf(pixels.get(at).toInt() and 0xFF, pixels.get(at + 1).toInt() and 0xFF, pixels.get(at + 2).toInt() and 0xFF)
    }
}

private fun toBitmap(frame: Frame): ImageBitmap? {
    val buffer = (frame.image?.firstOrNull() as? ByteBuffer)?.duplicate() ?: return null
    if (frame.imageWidth <= 0 || frame.imageHeight <= 0) return null
    val pixels = ByteArray(frame.imageStride * frame.imageHeight)
    buffer.position(0)
    buffer.get(pixels, 0, minOf(pixels.size, buffer.remaining()))
    val info = ImageInfo(frame.imageWidth, frame.imageHeight, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
    return Image.makeRaster(info, pixels, frame.imageStride).toComposeImageBitmap()
}

/** Further than this from its target, the video seeks instead of waiting or catching up. */
private const val JUMP_MS = 1_500L
private const val SEEK_SETTLE_MS = 5_000L
private const val END_MARGIN_MS = 500L
private const val WAIT_STEP_MS = 40L
private const val IDLE_MS = 100L
private const val LATE_MS = 120L
private const val BARS_CHECK_MS = 300L

/** While catching up a picture is still shown this often, so a slow machine sees a slow video and not a still one. */
private const val CATCH_UP_GAP_MS = 500L
