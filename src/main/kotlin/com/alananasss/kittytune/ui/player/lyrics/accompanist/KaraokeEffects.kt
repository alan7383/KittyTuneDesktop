package com.alananasss.kittytune.ui.player.lyrics.accompanist

import androidx.compose.animation.core.Easing
import androidx.compose.ui.graphics.Paint

internal val LayerPaint = Paint()

// Quadratic curves through the original karaoke animation control points.
internal val Bounce = Easing { t -> t * (1f - t) / 0.21f }

internal fun DipAndRise(dip: Double): Easing = Easing { t ->
    (t * (2 * t - 1 - 4 * dip * (1 - t))).toFloat()
}

internal fun Swell(swell: Double): Easing = Easing { t ->
    (4 * swell * t * (1 - t)).toFloat()
}
