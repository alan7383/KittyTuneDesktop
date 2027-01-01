package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.alananasss.kittytune.core.AwtFreeScroll
import com.alananasss.kittytune.core.LinuxWindowHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * Turns scroll deltas into wheel notches, for everything that moves by a step and not by a distance.
 *
 * A delta says how far the system wants a page to move, so it carries the scroll speed set in the system: under
 * KDE one notch is 1.5 at the normal speed, 0.75 at half of it and 30 at the top. Multiplying a step by it made
 * the volume jump by a quarter, and by more or less at any other speed. A notch is one notch here, whatever it is
 * worth.
 *
 * Touchpads and high-resolution wheels send the same kind of event, only many small ones. Those are not notches:
 * they come back as the fraction of one they are worth, so a light touch does not count as a dozen.
 *
 * One reader per control: it remembers the event before.
 */
internal class WheelNotches(
    /** The delta one notch has at the normal speed, to measure a touchpad against. */
    private val notchDelta: Float = if (LinuxWindowHelper.isLinux) 1.5f else 1f,
    /**
     * Whether a small delta on its own is a notch. macOS sends a tenth of a line for a slow notch, and some Linux
     * desktops scale the wheel down that far. A touchpad's first move then counts as one notch, never more.
     */
    private val loneSmallIsNotch: Boolean = true,
) {
    private var lastAt = Long.MIN_VALUE / 2
    private var lastSize = 0f
    private var pending = 0f

    /** True while the events are a touchpad's, or a wheel's without notches. */
    var isContinuous = false
        private set

    /** Signed like the delta: 1 or -1 for a notch, the fraction of one for a continuous scroll. */
    fun read(delta: Float, atMs: Long): Float {
        if (delta == 0f) return 0f
        val size = abs(delta)
        val gap = atMs - lastAt
        // GTK makes two events of a notch, a bare direction (1) and then the real delta: that is still one notch.
        if (!isContinuous && lastSize == 1f && gap <= PAIR_MS) {
            lastSize = 0f
            return 0f
        }
        val sameBurst = gap < BURST_MS
        isContinuous = when {
            sameBurst && isContinuous -> true
            size < SMALLEST_NOTCH -> sameBurst || !loneSmallIsNotch
            // Large, but a hand on a wheel is neither that fast nor that uneven: a quick swipe.
            else -> gap < SWIPE_GAP_MS && abs(size - lastSize) > SAME_SIZE
        }
        lastAt = atMs
        lastSize = size
        return if (isContinuous) delta / notchDelta else delta.sign
    }

    /** Whole notches only: what a continuous scroll is worth is kept until it makes one. */
    fun steps(delta: Float, atMs: Long): Int {
        val notches = read(delta, atMs)
        if (notches == 0f) return 0
        if (!isContinuous) {
            pending = 0f
            return notches.toInt()
        }
        if (pending * notches < 0f) pending = 0f
        pending += notches
        val whole = (pending + pending.sign * ROUNDING).toInt()
        pending -= whole
        return whole
    }

    private companion object {
        /** Under this a delta is not a notch of a wheel the compositor counts in notches (KWin sends 0.7 or more). */
        const val SMALLEST_NOTCH = 0.69f

        /** The two events of a notch are this close; two notches never are. */
        const val PAIR_MS = 6L

        /** Events closer than this belong to the same movement. */
        const val BURST_MS = 80L
        const val SWIPE_GAP_MS = 20L
        const val SAME_SIZE = 0.01f
        const val ROUNDING = 0.001f
    }
}

/** The vertical delta as the system sent it, without the lines per notch the native build multiplies it by. */
internal val PointerEvent.wheelDelta: Float
    get() = (changes.firstOrNull()?.scrollDelta?.y ?: 0f) / AwtFreeScroll.linesPerNotch

private val PointerEvent.atMs: Long get() = changes.firstOrNull()?.uptimeMillis ?: 0L

internal fun WheelNotches.read(event: PointerEvent): Float = read(event.wheelDelta, event.atMs)

internal fun WheelNotches.steps(event: PointerEvent): Int = steps(event.wheelDelta, event.atMs)

/** Calls [onSteps] with the notches turned over this, positive for down, and keeps the wheel from scrolling anything else. */
@Composable
internal fun Modifier.wheelSteps(onSteps: (Int) -> Unit): Modifier {
    val turned by rememberUpdatedState(onSteps)
    return pointerInput(Unit) {
        val wheel = WheelNotches()
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Scroll || event.wheelDelta == 0f) continue
                val steps = wheel.steps(event)
                if (steps != 0) turned(steps)
                event.changes.forEach { it.consume() }
            }
        }
    }
}

/**
 * One notch, one page.
 *
 * A pager scrolls by the delta and then settles on the nearest page: a slow wheel fell short and was pulled back,
 * a second notch in time added up with the first, and a fast wheel went several pages on. Notches are taken before
 * the pager sees them. A touchpad still drags the page, as a finger does.
 */
internal fun Modifier.pageWheel(onTurn: (Int) -> Unit): Modifier = pointerInput(onTurn) {
    val wheel = WheelNotches(loneSmallIsNotch = IS_MAC)
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type != PointerEventType.Scroll) continue
            val notches = wheel.read(event)
            if (event.wheelDelta == 0f || wheel.isContinuous) continue
            event.changes.forEach { it.consume() }
            if (notches != 0f) onTurn(notches.toInt())
        }
    }
}

/** Goes [pages] on from where the pager is heading, so a notch during the slide counts too. False at either end. */
internal fun PagerState.turn(pages: Int, scope: CoroutineScope): Boolean {
    val target = (targetPage + pages).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    if (target == targetPage) return false
    scope.launch { animateScrollToPage(target) }
    return true
}

private val IS_MAC = System.getProperty("os.name").orEmpty().startsWith("Mac", ignoreCase = true)
