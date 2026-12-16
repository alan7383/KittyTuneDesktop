package com.alananasss.kittytune.ui.player.cover

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.alananasss.kittytune.data.cover.HlsVariantResolver
import com.alananasss.kittytune.data.YoutubeAudioResolver
import com.alananasss.kittytune.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.Frame
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import java.nio.ByteBuffer
import kotlin.math.max

/** Decodes are app-wide and shared: every CanvasVideo showing one URL splits one stream. */
private val canvasHubScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val canvasHub = SharedDecodeHub<ImageBitmap>(canvasHubScope) { url, emit ->
    decodeCanvasFrames(url, emit = emit)
}

@Composable
fun CanvasVideo(
    canvasUrl: String,
    isPlaying: Boolean = true,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    clipStartMs: Long = 0,
    clipEndMs: Long? = null,
    onError: (() -> Unit)? = null,
) {
    val handleError by rememberUpdatedState(onError)
    var currentBitmap by remember(canvasUrl, clipStartMs, clipEndMs) { mutableStateOf<ImageBitmap?>(null) }
    var isVideoReady by remember(canvasUrl, clipStartMs, clipEndMs) { mutableStateOf(false) }

    val alpha by animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = tween(durationMillis = 350)
    )

    // Nobody can see a minimised or covered window, and a decode it does not show still costs a frame a
    // twentieth of a second: a ~1 MB image on the heap and its native Skia copy, left for the collector to
    // free. Stopping here and resuming on the last frame is invisible, the way the other ambient effects
    // already stop (issue #66).
    val isWindowSeen = com.alananasss.kittytune.core.LocalWindowSeen.current
    LaunchedEffect(canvasUrl, isPlaying, isWindowSeen, clipStartMs, clipEndMs) {
        if (canvasUrl.isBlank() || !isPlaying || !isWindowSeen) return@LaunchedEffect
        if (handleError != null || clipEndMs != null) {
            decodeCanvasFrames(canvasUrl, clipStartMs, clipEndMs) { bitmap ->
                if (bitmap != null) {
                    currentBitmap = bitmap
                    isVideoReady = true
                }
            }
            if (isActive) {
                currentBitmap = null
                isVideoReady = false
                handleError?.invoke()
            }
            return@LaunchedEffect
        }
        // StateFlow replays the latest frame, so resuming shows an image immediately
        // instead of flashing the placeholder while the decoder spins back up.
        val frames = canvasHub.flowFor(canvasUrl)
        try {
            frames.collect { frame ->
                if (frame != null) {
                    currentBitmap = frame
                    isVideoReady = true
                }
            }
        } finally {
            canvasHub.release(canvasUrl)
        }
    }

    Box(modifier = modifier) {
        currentBitmap?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(alpha)
            )
        }
    }
}

/**
 * The single decode behind every viewer of [canvasUrl]: open, downscale, then emit frames
 * until cancelled. Errors end the job; the hub drops it so the next viewer starts fresh.
 */
private suspend fun CoroutineScope.decodeCanvasFrames(
    canvasUrl: String,
    clipStartMs: Long = 0,
    clipEndMs: Long? = null,
    emit: (ImageBitmap?) -> Unit,
) {
    withContext(Dispatchers.IO) {
        // Silence FFmpeg low-level C logging
        runCatching { avutil.av_log_set_level(avutil.AV_LOG_ERROR) }

        // Resolve master HLS playlist to single optimal stream to avoid probing all 20+ variants
        val streamUrl = if (clipEndMs == null) HlsVariantResolver.resolveOptimalVariant(canvasUrl) else canvasUrl
        val isApple = streamUrl.contains("apple.com") || streamUrl.contains("itunes.apple.com")

        var grabber: FFmpegFrameGrabber? = null
        try {
            grabber = openCanvasGrabber(streamUrl, isApple, clipEndMs != null, decodeSize = null)

            // A canvas is ambience, always drawn downscaled: decoding it full-res feeds
            // full-size frames through H.264, pixel conversion and a Skia upload for
            // nothing. Probe once, reopen scaled when worth it.
            val probed = grabber.imageWidth to grabber.imageHeight
            val longest = max(probed.first, probed.second)
            if (probed.first > 0 && probed.second > 0 && longest > CANVAS_MAX_DECODE_DIM) {
                val scale = CANVAS_MAX_DECODE_DIM.toDouble() / longest
                runCatching { grabber.stop() }
                runCatching { grabber.release() }
                grabber = openCanvasGrabber(
                    streamUrl, isApple, clipEndMs != null,
                    decodeSize = (probed.first * scale).toInt() to (probed.second * scale).toInt(),
                )
            }

            val fps = grabber.frameRate.takeIf { it > 0 && it.isFinite() } ?: 30.0
            val targetFrameDelayMs = max(CANVAS_TARGET_FRAME_DELAY_MS, (1000.0 / fps).toLong())

            val startUs = clipStartMs * 1000
            val endUs = clipEndMs?.times(1000)
            if (startUs > 0) grabber.setVideoTimestamp(startUs)
            while (isActive) {
                val frameStart = System.currentTimeMillis()
                var frame = grabber.grabImage()
                if (frame == null || endUs != null && frame.timestamp >= endUs) {
                    // Loop video
                    runCatching {
                        grabber.setVideoTimestamp(startUs)
                    }.onFailure {
                        grabber.restart()
                        if (startUs > 0) grabber.setVideoTimestamp(startUs)
                    }
                    frame = grabber.grabImage()
                    if (frame == null) break
                }

                frameToComposeImageBitmap(frame)?.let(emit)

                val elapsed = System.currentTimeMillis() - frameStart
                val sleepMs = max(4L, targetFrameDelayMs - elapsed)
                delay(sleepMs)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w("CanvasVideo", "Error decoding canvas video: ${e.javaClass.simpleName}")
        } finally {
            runCatching {
                grabber?.stop()
                grabber?.release()
            }
        }
    }
}

/**
 * Canvas video is ambience, not cinema: 20 fps is indistinguishable on what is usually a
 * blurred backdrop, and halves decode, conversion and recomposition cost versus full rate.
 */
private const val CANVAS_TARGET_FRAME_DELAY_MS = 50L

/**
 * Longest edge decoded, in pixels. The draw is always downscaled, so anything above this
 * only feeds bigger frames through the decoder, the Java2D conversion and the Skia upload.
 */
private const val CANVAS_MAX_DECODE_DIM = 480

private fun openCanvasGrabber(
    streamUrl: String,
    isApple: Boolean,
    isYouTube: Boolean,
    decodeSize: Pair<Int, Int>?,
): FFmpegFrameGrabber = FFmpegFrameGrabber(streamUrl).apply {
    setOption("user_agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
    setOption("rw_timeout", "8000000")
    setOption("reconnect", "1")
    setOption("reconnect_streamed", "1")
    setOption("reconnect_delay_max", "2")
    if (isYouTube) {
        val headers = YoutubeAudioResolver.requestHeaders(streamUrl)
        headers["User-Agent"]?.let { setOption("user_agent", it) }
        setOption("headers", headers.filterKeys { it != "User-Agent" }.entries.joinToString("") { (name, value) -> "$name: $value\r\n" })
    } else if (isApple) {
        setOption("headers", "Origin: https://music.apple.com\r\nReferer: https://music.apple.com/\r\n")
    }
    if (decodeSize != null && decodeSize.first > 0 && decodeSize.second > 0) {
        setImageWidth(decodeSize.first)
        setImageHeight(decodeSize.second)
    }
    try {
        start()
    } catch (e: Exception) {
        runCatching { release() }
        throw e
    }
}

/**
 * Converts a decoded JavaCV [Frame] (BGR24/BGRA/GRAY8) directly into a Compose [ImageBitmap]
 * via Skia without instantiating `java.awt.image.BufferedImage` (which would load AWT).
 */
internal fun frameToComposeImageBitmap(frame: Frame?): ImageBitmap? {
    if (frame == null) return null
    val buffers = frame.image ?: return null
    if (buffers.isEmpty()) return null
    val width = frame.imageWidth
    val height = frame.imageHeight
    val channels = frame.imageChannels
    if (width <= 0 || height <= 0) return null
    if (channels != 1 && channels != 3 && channels != 4) return null

    val src = (buffers[0] as? ByteBuffer)?.duplicate() ?: return null
    val rowBytesNeeded = width * channels
    val stride = max(frame.imageStride, rowBytesNeeded)
    val minBytes = (height - 1) * stride + rowBytesNeeded
    if (src.capacity() < minBytes) return null

    val bgra = ByteArray(width * height * 4)
    val row = ByteArray(rowBytesNeeded)
    var dstOff = 0
    for (y in 0 until height) {
        src.position(y * stride)
        src.get(row, 0, rowBytesNeeded)
        when (channels) {
            3 -> {
                var s = 0
                for (x in 0 until width) {
                    bgra[dstOff] = row[s]
                    bgra[dstOff + 1] = row[s + 1]
                    bgra[dstOff + 2] = row[s + 2]
                    bgra[dstOff + 3] = 0xFF.toByte()
                    s += 3
                    dstOff += 4
                }
            }
            4 -> {
                var s = 0
                for (x in 0 until width) {
                    bgra[dstOff] = row[s]
                    bgra[dstOff + 1] = row[s + 1]
                    bgra[dstOff + 2] = row[s + 2]
                    bgra[dstOff + 3] = row[s + 3]
                    s += 4
                    dstOff += 4
                }
            }
            else -> {
                for (x in 0 until width) {
                    val v = row[x]
                    bgra[dstOff] = v
                    bgra[dstOff + 1] = v
                    bgra[dstOff + 2] = v
                    bgra[dstOff + 3] = 0xFF.toByte()
                    dstOff += 4
                }
            }
        }
    }

    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
    return SkiaImage.makeRaster(info, bgra, width * 4).toComposeImageBitmap()
}
