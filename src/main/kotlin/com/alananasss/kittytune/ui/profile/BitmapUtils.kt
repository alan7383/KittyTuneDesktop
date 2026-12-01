package com.alananasss.kittytune.ui.profile

import org.jetbrains.skia.Image
import kotlin.math.max
import kotlin.math.min

data class ImageState(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

data class CropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

object BitmapUtils {

    /**
     * Crops the image based on the visual transformation applied in the UI, with Skia.
     *
     * @param source The original image.
     * @param cropRect The visible cropping area in container coordinates (pixels).
     * @param imageState Current transformation state (zoom, pan X, pan Y).
     * @param viewWidth Width of the container display area.
     * @param viewHeight Height of the container display area.
     * @param targetWidth Output image width (default 1000px).
     * @param targetHeight Output image height (default 1000px).
     */
    fun cropBitmap(
        source: Image,
        cropRect: CropRect,
        imageState: ImageState,
        viewWidth: Float,
        viewHeight: Float,
        targetWidth: Int = 1000,
        targetHeight: Int = 1000
    ): Image {
        val imageWidth = source.width.toFloat()
        val imageHeight = source.height.toFloat()

        val cx = viewWidth / 2f
        val cy = viewHeight / 2f

        val baseScale = max(cropRect.width / imageWidth, cropRect.height / imageHeight)
        val displayedWidth = imageWidth * baseScale * imageState.scale
        val displayedHeight = imageHeight * baseScale * imageState.scale

        val srcLeft = ((cropRect.left - imageState.offsetX - cx) / displayedWidth + 0.5f) * imageWidth
        val srcTop = ((cropRect.top - imageState.offsetY - cy) / displayedHeight + 0.5f) * imageHeight
        val srcRight = ((cropRect.right - imageState.offsetX - cx) / displayedWidth + 0.5f) * imageWidth
        val srcBottom = ((cropRect.bottom - imageState.offsetY - cy) / displayedHeight + 0.5f) * imageHeight

        val clampedLeft = max(0f, min(srcLeft, srcRight)).coerceIn(0f, imageWidth - 1f)
        val clampedTop = max(0f, min(srcTop, srcBottom)).coerceIn(0f, imageHeight - 1f)
        val clampedRight = min(imageWidth, max(srcLeft, srcRight)).coerceIn(clampedLeft + 1f, imageWidth)
        val clampedBottom = min(imageHeight, max(srcTop, srcBottom)).coerceIn(clampedTop + 1f, imageHeight)

        val cropW = (clampedRight - clampedLeft).toInt().coerceIn(1, source.width - clampedLeft.toInt())
        val cropH = (clampedBottom - clampedTop).toInt().coerceIn(1, source.height - clampedTop.toInt())

        // Cut and scale in one draw, over black: the upload is a JPEG, which has no transparency.
        val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(targetWidth, targetHeight)
        surface.use {
            it.canvas.clear(0xFF000000.toInt())
            it.canvas.drawImageRect(
                source,
                org.jetbrains.skia.Rect.makeXYWH(clampedLeft.toInt().toFloat(), clampedTop.toInt().toFloat(), cropW.toFloat(), cropH.toFloat()),
                org.jetbrains.skia.Rect.makeWH(targetWidth.toFloat(), targetHeight.toFloat()),
                org.jetbrains.skia.SamplingMode.LINEAR,
                org.jetbrains.skia.Paint().apply { isAntiAlias = true },
                true,
            )
            return it.makeImageSnapshot()
        }
    }
}
