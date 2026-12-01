package com.alananasss.kittytune.core

/**
 * RGB to HSB and back, without `java.awt.Color`: loading that class loads AWT's native library.
 *
 * The same algorithm as `Color.RGBtoHSB` / `Color.HSBtoRGB`, so the colours derived from a cover stay what they were.
 */
object Hsb {
    /** Hue, saturation and brightness of an 8-bit RGB colour, each in 0..1 (into [out] when given). */
    fun fromRgb(r: Int, g: Int, b: Int, out: FloatArray? = null): FloatArray {
        val hsb = out ?: FloatArray(3)
        val cmax = maxOf(r, g, b)
        val cmin = minOf(r, g, b)
        val brightness = cmax / 255f
        val saturation = if (cmax != 0) (cmax - cmin).toFloat() / cmax else 0f
        var hue: Float
        if (saturation == 0f) {
            hue = 0f
        } else {
            val range = (cmax - cmin).toFloat()
            val redc = (cmax - r) / range
            val greenc = (cmax - g) / range
            val bluec = (cmax - b) / range
            hue = when {
                r == cmax -> bluec - greenc
                g == cmax -> 2f + redc - bluec
                else -> 4f + greenc - redc
            } / 6f
            if (hue < 0) hue += 1f
        }
        hsb[0] = hue
        hsb[1] = saturation
        hsb[2] = brightness
        return hsb
    }

    /** The opaque ARGB colour for a hue, saturation and brightness in 0..1. */
    fun toRgb(hue: Float, saturation: Float, brightness: Float): Int {
        var r = 0
        var g = 0
        var b = 0
        if (saturation == 0f) {
            val v = (brightness * 255f + 0.5f).toInt()
            r = v; g = v; b = v
        } else {
            val h = (hue - kotlin.math.floor(hue)) * 6f
            val f = h - kotlin.math.floor(h)
            val p = brightness * (1f - saturation)
            val q = brightness * (1f - saturation * f)
            val t = brightness * (1f - saturation * (1f - f))
            fun c(x: Float) = (x * 255f + 0.5f).toInt()
            when (h.toInt()) {
                0 -> { r = c(brightness); g = c(t); b = c(p) }
                1 -> { r = c(q); g = c(brightness); b = c(p) }
                2 -> { r = c(p); g = c(brightness); b = c(t) }
                3 -> { r = c(p); g = c(q); b = c(brightness) }
                4 -> { r = c(t); g = c(p); b = c(brightness) }
                5 -> { r = c(brightness); g = c(p); b = c(q) }
            }
        }
        return (0xff shl 24) or (r shl 16) or (g shl 8) or b
    }
}
