package com.alananasss.kittytune.core.image

import androidx.compose.ui.graphics.toComposeImageBitmap
import java.io.File
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Color as SkColor
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/**
 * An image as ARGB pixels (0xAARRGGBB, not premultiplied, row by row): what `BufferedImage.getRGB` gave, for the
 * code that reads or writes single pixels (colour extraction, fingerprints, the pet's photo analysis).
 */
class ArgbImage(val width: Int, val height: Int, val pixels: IntArray = IntArray(width * height)) {
    init {
        require(width > 0 && height > 0 && pixels.size == width * height) { "Bad image size ${width}x$height" }
    }

    fun getRGB(x: Int, y: Int): Int = pixels[y * width + x]

    fun setRGB(x: Int, y: Int, argb: Int) {
        pixels[y * width + x] = argb
    }

    /** The [w]×[h] region at [x], [y], as a new image (what `BufferedImage.getSubimage` gave, copied). */
    fun crop(x: Int, y: Int, w: Int, h: Int): ArgbImage {
        require(x >= 0 && y >= 0 && w > 0 && h > 0 && x + w <= width && y + h <= height) { "Crop outside the image" }
        val out = IntArray(w * h)
        for (row in 0 until h) System.arraycopy(pixels, (y + row) * width + x, out, row * w, w)
        return ArgbImage(w, h, out)
    }
}

/** The pixels as an image Compose can draw. */
fun ArgbImage.toComposeImageBitmap(): androidx.compose.ui.graphics.ImageBitmap = SkiaImages.fromArgb(this).toComposeImageBitmap()

/**
 * Decoding, scaling and encoding images with Skia, which Compose already ships, instead of `javax.imageio` and
 * `java.awt.image`: those load AWT's native library, which the native build does without.
 */
object SkiaImages {
    private val argbInfo = { w: Int, h: Int -> ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL) }

    /** Decodes PNG, JPEG, WebP, GIF (first frame) or BMP bytes, or null when they are not an image. */
    fun decode(bytes: ByteArray?): Image? {
        if (bytes == null || bytes.isEmpty()) return null
        return runCatching { Image.makeFromEncoded(bytes) }.getOrNull()?.takeIf { it.width > 0 && it.height > 0 }
    }

    fun decode(file: File?): Image? = file?.takeIf { it.isFile }?.let { runCatching { decode(it.readBytes()) }.getOrNull() }

    /** [image] drawn at [width]×[height] with smooth sampling, over [background] when given (ARGB). */
    fun scaled(image: Image, width: Int, height: Int, background: Int? = null): Image {
        val surface = Surface.makeRaster(ImageInfo(width, height, ColorType.N32, ColorAlphaType.PREMUL))
        surface.use {
            val canvas = it.canvas
            if (background != null) canvas.clear(background) else canvas.clear(SkColor.TRANSPARENT)
            canvas.drawImageRect(
                image,
                Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
                Rect.makeWH(width.toFloat(), height.toFloat()),
                SamplingMode.LINEAR,
                null,
                true,
            )
            return it.makeImageSnapshot()
        }
    }

    /** [image] shrunk, keeping its proportions, so that its longest edge is at most [maxSide]; never enlarged. */
    fun fitWithin(image: Image, maxSide: Int): Image {
        val longest = maxOf(image.width, image.height)
        if (longest <= maxSide) return image
        val scale = maxSide.toFloat() / longest
        return scaled(image, (image.width * scale).toInt().coerceAtLeast(1), (image.height * scale).toInt().coerceAtLeast(1))
    }

    /** The pixels of [image], as ARGB. */
    fun toArgb(image: Image): ArgbImage {
        val w = image.width
        val h = image.height
        val bitmap = Bitmap()
        bitmap.use { b ->
            b.allocPixels(argbInfo(w, h))
            check(image.readPixels(b, 0, 0)) { "Could not read the image's pixels" }
            val bytes = checkNotNull(b.readPixels(argbInfo(w, h), w * 4, 0, 0)) { "Could not read the image's pixels" }
            val pixels = IntArray(w * h)
            // BGRA bytes are an ARGB int read little-endian.
            java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(pixels)
            return ArgbImage(w, h, pixels)
        }
    }

    /** An image from ARGB pixels. */
    fun fromArgb(argb: ArgbImage): Image {
        val bytes = java.nio.ByteBuffer.allocate(argb.pixels.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        bytes.asIntBuffer().put(argb.pixels)
        return Image.makeRaster(argbInfo(argb.width, argb.height), bytes.array(), argb.width * 4)
    }

    /** Decodes and shrinks to at most [maxSide], straight to pixels: colour extraction and fingerprints. */
    fun decodeArgb(bytes: ByteArray?, maxSide: Int): ArgbImage? = decode(bytes)?.let { toArgb(fitWithin(it, maxSide)) }

    fun decodeArgb(file: File?, maxSide: Int): ArgbImage? = decode(file)?.let { toArgb(fitWithin(it, maxSide)) }

    /**
     * Encodes [image] as PNG, or as JPEG at [quality] (0..100). JPEG has no transparency, so a translucent image is
     * first laid over [jpegBackground] (ARGB), the way the AWT code drew it over a solid colour before writing.
     */
    fun encode(image: Image, format: Format, quality: Int = 90, jpegBackground: Int = 0xFF000000.toInt()): ByteArray {
        val source = if (format == Format.JPEG) scaled(image, image.width, image.height, jpegBackground) else image
        val encoded = source.encodeToData(
            if (format == Format.JPEG) EncodedImageFormat.JPEG else EncodedImageFormat.PNG,
            quality.coerceIn(0, 100),
        )
        return checkNotNull(encoded) { "Could not encode the image" }.bytes
    }

    fun write(image: Image, file: File, format: Format, quality: Int = 90, jpegBackground: Int = 0xFF000000.toInt()) {
        file.parentFile?.mkdirs()
        file.writeBytes(encode(image, format, quality, jpegBackground))
    }

    enum class Format { PNG, JPEG }
}
