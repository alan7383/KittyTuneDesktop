@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package com.alananasss.kittytune.core

import androidx.compose.ui.input.pointer.PointerIcon

/**
 * Cursors Nucleus draws natively but does not list in its public `TaoPointerIcons`. They used to be AWT
 * `Cursor`s wrapped in a `PointerIcon`, which loaded AWT just to pick a system cursor.
 */
object NativeCursors {
    /** The diagonal resize cursor (top-left to bottom-right), for bottom-right resize grips. */
    val ResizeNwSe: PointerIcon =
        dev.nucleusframework.window.tao.TaoPointerIcon(dev.nucleusframework.window.tao.TaoCursorIcon.NWSE_RESIZE)
}
