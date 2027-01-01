package com.alananasss.kittytune.core

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.ComposeScene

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

    @JvmStatic
    fun dispatch(scene: ComposeScene, x: Float, y: Float, dx: Float, dy: Float, linesPerNotch: Int, keyboardModifiers: Int) {
        val lines = linesPerNotch.coerceAtLeast(1).toFloat()
        this.linesPerNotch = lines
        scene.sendPointerEvent(
            eventType = PointerEventType.Scroll,
            position = Offset(x, y),
            scrollDelta = Offset(dx * lines, dy * lines),
            type = PointerType.Mouse,
            keyboardModifiers = PointerKeyboardModifiers(keyboardModifiers),
        )
    }
}
