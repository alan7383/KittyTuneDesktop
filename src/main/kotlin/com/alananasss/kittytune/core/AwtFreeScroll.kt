package com.alananasss.kittytune.core

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.ComposeScene
import kotlin.math.abs

/**
 * A mouse-wheel scroll handed to Compose without a `java.awt.event.MouseWheelEvent` (native build only, through
 * Target_dev_nucleusframework_window_tao_event_TaoSyntheticMouseWheelEventKt, which reads Nucleus' scroll event).
 *
 * Nucleus wraps every wheel event in a synthetic AWT MouseWheelEvent, only so that Compose can read the wheel's
 * lines-per-notch from it. MouseEvent's static initialiser starts AWT's toolkit, which the native build does not
 * ship: every wheel scroll failed. Without a native event Compose counts one line per notch, so the delta is sent
 * already multiplied by the notch's lines: the scroll distance is the same.
 */
@OptIn(androidx.compose.ui.InternalComposeUiApi::class)
object AwtFreeScroll {
    /** What the deltas Compose receives are multiplied by: 1 as long as nothing came through here. */
    @Volatile
    var linesPerNotch: Float = 1f
        internal set

    private val echoes = WaylandWheelEcho()

    @JvmStatic
    fun dispatch(scene: ComposeScene, x: Float, y: Float, dx: Float, dy: Float, linesPerNotch: Int, keyboardModifiers: Int) {
        val lines = linesPerNotch.coerceAtLeast(1).toFloat()
        this.linesPerNotch = lines
        val gain = if (LinuxWindowHelper.nativeWaylandWindows) echoes.gain(dx, dy, System.nanoTime() / 1_000_000L) else 1f
        if (gain == 0f) return
        scene.sendPointerEvent(
            eventType = PointerEventType.Scroll,
            position = Offset(x, y),
            scrollDelta = Offset(dx * lines * gain, dy * lines * gain),
            type = PointerType.Mouse,
            keyboardModifiers = PointerKeyboardModifiers(keyboardModifiers),
        )
    }
}

/**
 * Makes one event of the two GTK sends for a notch of the wheel under Wayland.
 *
 * They come a couple of milliseconds apart: a bare direction, which Nucleus turns into a delta of 1, then the
 * delta the system's scroll speed gives the notch, 1.5 at the normal one. Pages went by both, so part of every
 * notch ignored that speed, and at a low one most of it did. The first is dropped, and the second carries what
 * the two did together at the normal speed, so pages move as far as before there and in proportion elsewhere.
 *
 * A desktop whose own delta is 1 sends two alike, so only one in a row is dropped. A touchpad has no first event.
 */
internal class WaylandWheelEcho {
    private var droppedAt = Long.MIN_VALUE / 2

    /** What to multiply this event's delta by: 0 to drop it. */
    fun gain(dx: Float, dy: Float, atMs: Long): Float {
        if (atMs - droppedAt <= PAIR_MS) {
            droppedAt = Long.MIN_VALUE / 2
            return NOTCH_GAIN
        }
        val bareDirection = (dx == 0f && abs(dy) == 1f) || (dy == 0f && abs(dx) == 1f)
        if (!bareDirection) return 1f
        droppedAt = atMs
        return 0f
    }

    companion object {
        /** The two halves of a notch are this close; two notches never are. */
        const val PAIR_MS = 6L

        /** (1 + 1.5) / 1.5. */
        const val NOTCH_GAIN = 5f / 3f
    }
}
