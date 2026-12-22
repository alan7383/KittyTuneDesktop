package com.alananasss.kittytune.data.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.image.ArgbImage
import com.alananasss.kittytune.core.image.SkiaImages
import com.alananasss.kittytune.ui.player.ArtworkPalette
import java.io.File
import java.security.MessageDigest
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Surface

/** A wallpaper ready to draw, with the brightness of its extremes, which decide how see-through panels may get. */
class Wallpaper(val image: ImageBitmap, val darkest: Color, val brightest: Color)

/** The images behind the app: imported once, shrunk and re-encoded, then named after their content. */
object Wallpapers {
    val dir: File get() = File(AppDirs.dataDir, "wallpapers").apply { mkdirs() }

    /** Wider than this is only memory: the image sits behind panels, and the graphics cache is 32 MB. */
    private const val MAX_SIDE = 2048

    /** A blurred image has no detail left to lose, so it is kept much smaller. */
    private const val MAX_BLURRED_SIDE = 960

    /** Refuses a file that would take hundreds of megabytes to open. */
    const val MAX_FILE_BYTES = 40L * 1024 * 1024
    private const val MAX_PIXELS = 100_000_000L

    fun file(name: String?): File? {
        if (name == null || name != File(name).name) return null
        return File(dir, name).takeIf { it.isFile }
    }

    fun import(source: File): String? =
        if (source.length() > MAX_FILE_BYTES) null else runCatching { import(source.readBytes()) }.getOrNull()

    /** Stores [bytes] as a wallpaper and returns its name, or null when they are not an image. */
    fun import(bytes: ByteArray): String? {
        val image = SkiaImages.decode(bytes) ?: return null
        return image.use {
            if (it.width.toLong() * it.height > MAX_PIXELS) return null
            val fitted = SkiaImages.fitWithin(it, MAX_SIDE)
            val jpeg = SkiaImages.encode(fitted, SkiaImages.Format.JPEG, quality = 88)
            val hash = MessageDigest.getInstance("SHA-256").digest(jpeg).take(10).joinToString("") { b -> "%02x".format(b) }
            val name = "$hash.jpg"
            val target = File(dir, name)
            if (!target.isFile) target.writeBytes(jpeg)
            name
        }
    }

    /** Removes the images no longer in use. Saved themes carry their own copy, so only [current] matters. */
    fun prune(current: String?) {
        dir.listFiles()?.forEach { if (it.isFile && it.name != current) it.delete() }
    }

    /** [file] decoded, shrunk to [maxSide] and blurred by [blur] percent. Slow: call it off the UI thread. */
    fun load(file: File, blur: Int, maxSide: Int = MAX_SIDE): Wallpaper? = runCatching { load(file.readBytes(), blur, maxSide) }.getOrNull()

    fun load(bytes: ByteArray, blur: Int, maxSide: Int = MAX_SIDE): Wallpaper? {
        val decoded = SkiaImages.decode(bytes) ?: return null
        return decoded.use {
            val fitted = SkiaImages.fitWithin(it, if (blur > 0) minOf(maxSide, MAX_BLURRED_SIDE) else maxSide)
            val ready = if (blur > 0) blurred(fitted, blur) else fitted
            val (darkest, brightest) = extremes(SkiaImages.toArgb(SkiaImages.fitWithin(ready, 48)))
            Wallpaper(ready.toComposeImageBitmap(), darkest, brightest)
        }
    }

    /** The colour to build a palette from so that the app matches the image. */
    fun seedOf(file: File): Color? = SkiaImages.decodeArgb(file, 128)?.let { ArtworkPalette.dominantSeed(it) }

    private fun blurred(image: Image, percent: Int): Image {
        // Proportional to the image, so the same setting looks the same whatever its size.
        val sigma = image.width * 0.03f * percent / 100f
        val surface = Surface.makeRaster(ImageInfo(image.width, image.height, ColorType.N32, ColorAlphaType.PREMUL))
        return surface.use {
            Paint().use { paint ->
                paint.imageFilter = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
                it.canvas.drawImage(image, 0f, 0f, paint)
            }
            it.makeImageSnapshot()
        }
    }

    /** The 5th and 95th percentile by brightness: a lone white pixel should not decide for the whole window. */
    private fun extremes(image: ArgbImage): Pair<Color, Color> {
        fun brightness(argb: Int) = ((argb shr 16) and 0xFF) * 299 + ((argb shr 8) and 0xFF) * 587 + (argb and 0xFF) * 114
        val sorted = image.pixels.sortedBy(::brightness)
        fun at(share: Float) = Color(sorted[((sorted.size - 1) * share).toInt()] or 0xFF000000.toInt())
        return at(0.05f) to at(0.95f)
    }
}
