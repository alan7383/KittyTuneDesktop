package com.alananasss.kittytune.core.image

import org.jetbrains.skia.Color4f
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Shader

/** Small drawing helpers for the cards painted with Skia instead of Java2D. */
object SkiaDraw {
    /**
     * A linear gradient through [colors] (ARGB) from ([x0], [y0]) to ([x1], [y1]), clamped beyond its ends like
     * java.awt.GradientPaint / LinearGradientPaint. [positions], when given, places each colour along the line (0..1).
     */
    fun linearGradient(x0: Float, y0: Float, x1: Float, y1: Float, colors: IntArray, positions: FloatArray? = null): Shader =
        Shader.makeLinearGradient(
            x0, y0, x1, y1,
            Gradient(Gradient.Colors(Array(colors.size) { Color4f(colors[it]) }, positions, FilterTileMode.CLAMP), Gradient.Interpolation()),
        )
}
