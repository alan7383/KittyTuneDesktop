package com.alananasss.kittytune.ui

import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.pxOrElse
import okio.ByteString.Companion.encodeUtf8
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Data
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.svg.SVGDOM
import org.jetbrains.skia.svg.SVGLength
import org.jetbrains.skia.svg.SVGLengthUnit

/** Draws a downloaded SVG, such as SoundCloud's track badges, at the size it is shown: Coil only reads bitmaps. */
internal class SvgDecoder(private val source: ImageSource, private val options: Options) : Decoder {
    override suspend fun decode(): DecodeResult {
        val bytes = source.use { it.source().readByteArray() }
        val width = options.size.width.pxOrElse { DEFAULT_PX }
        val height = options.size.height.pxOrElse { width }
        val side = minOf(width, height).coerceIn(1, MAX_PX)
        val bitmap = Bitmap().apply { check(allocPixels(ImageInfo.makeN32Premul(side, side))) }
        Data.makeFromBytes(bytes).use { data ->
            SVGDOM(data).use { dom ->
                val root = checkNotNull(dom.root) { "Not an SVG" }
                if (root.viewBox == null) root.viewBox = Rect.makeWH(root.width.value, root.height.value)
                root.width = SVGLength(100f, SVGLengthUnit.PERCENTAGE)
                root.height = SVGLength(100f, SVGLengthUnit.PERCENTAGE)
                dom.setContainerSize(side.toFloat(), side.toFloat())
                Canvas(bitmap).use { dom.render(it) }
            }
        }
        bitmap.setImmutable()
        return DecodeResult(bitmap.asImage(), isSampled = true)
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? =
            if (result.source.source().rangeEquals(0, SVG)) SvgDecoder(result.source, options) else null
    }

    private companion object {
        val SVG = "<svg".encodeUtf8()
        const val DEFAULT_PX = 128
        const val MAX_PX = 1024
    }
}
