package com.alananasss.kittytune.ui.player.slider

import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import com.alananasss.kittytune.core.LocalWindowSeen
import com.alananasss.kittytune.ui.common.LocalAmbientClock
import com.alananasss.kittytune.ui.common.withSlowAmbientFrameNanos

/**
 * Keeps the last drawn phase when the slider stops receiving frames.
 *
 * The wave is what keeps a playing window redrawing: every step of its phase repaints the whole window, and that
 * repaint (Skia and the GPU driver, not Compose) is nearly all the CPU the app spends while music plays. So it
 * moves at half the ambient pulse (~15 steps a second, plenty for a drift of a few pixels a second), and only
 * while the window has the focus: with another app in front, the user is looking at that app, and the wave holds
 * still until they come back. The playhead keeps moving either way.
 */
@Composable
internal fun rememberSliderWavePhase(moving: Boolean, speedPx: Float, wavelengthPx: Float): FloatState {
    val phase = remember { mutableFloatStateOf(0f) }
    val isSeen = LocalWindowSeen.current
    val focused = com.alananasss.kittytune.core.LocalWindowFocused.current
    val clock = LocalAmbientClock.current
    LaunchedEffect(moving, isSeen, focused, speedPx, wavelengthPx, clock) {
        if (!moving || !isSeen || !focused) return@LaunchedEffect
        var previous = withSlowAmbientFrameNanos(clock) { it }
        while (true) {
            withSlowAmbientFrameNanos(clock) { now ->
                // A stalled renderer can miss the visibility change. Skip the gap in that case too.
                val elapsed = now - previous
                if (elapsed in 1L..200_000_000L) {
                    phase.floatValue = (phase.floatValue + elapsed / 1_000_000_000f * speedPx) % wavelengthPx
                }
                previous = now
            }
        }
    }
    return phase
}

/**
 * The phase of every moving wave in the app, from one clock.
 *
 * Each wavy track used to advance its own phase from its own start, so the seek bar and the volume track
 * drifted apart. Reading the phase from the time instead keeps any two waves with the same speed in step.
 */
internal fun wavePhasePx(speedPx: Float, wavelengthPx: Float): Float {
    if (wavelengthPx <= 0f) return 0f
    val seconds = System.nanoTime() / 1_000_000_000.0
    return ((seconds * speedPx) % wavelengthPx).toFloat()
}
