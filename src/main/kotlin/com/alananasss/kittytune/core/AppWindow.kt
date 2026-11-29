package com.alananasss.kittytune.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import dev.nucleusframework.application.NucleusWindow
import dev.nucleusframework.window.tao.TaoWindow

/**
 * Native-window helpers on top of Nucleus' [NucleusWindow].
 *
 * Every window of the app is a Tao window now: there is no AWT `Window` to ask for its peer, its bounds or
 * its visibility. What the code used to read from AWT comes from here instead, through the Tao handle.
 */

private val isWindowsOs = System.getProperty("os.name").lowercase().contains("win")

val NucleusWindow.tao: TaoWindow? get() = unsafe.taoWindow

/** The Win32 handle of this window, or null off Windows or before the native window exists. */
fun NucleusWindow.hwnd(): WinDef.HWND? {
    if (!isWindowsOs) return null
    val raw = runCatching { tao?.nativeHandle }.getOrNull() ?: return null
    if (raw == 0L) return null
    return WinDef.HWND(Pointer(raw))
}

/** Whether the window is on screen: shown and not minimised. */
fun NucleusWindow.isShowingOnScreen(): Boolean {
    if (isMinimized) return false
    val hwnd = hwnd()
    if (hwnd != null) return runCatching { User32.INSTANCE.IsWindowVisible(hwnd) }.getOrDefault(true)
    return WindowShownRegistry.isShown(this)
}

/** Outer bounds in logical (dp) screen coordinates, or null while the window is not realised. */
fun NucleusWindow.boundsDp(): java.awt.Rectangle? = boundsOnScreen()?.let {
    java.awt.Rectangle(it.x.toInt(), it.y.toInt(), it.width.toInt(), it.height.toInt())
}

/**
 * Shown/hidden as reported by Tao, for platforms without a cheap native query. Filled by
 * [TrackWindowShown], which every app window calls once.
 */
internal object WindowShownRegistry {
    private val shown = java.util.Collections.synchronizedMap(java.util.WeakHashMap<NucleusWindow, Boolean>())
    fun set(window: NucleusWindow, value: Boolean) { shown[window] = value }
    fun isShown(window: NucleusWindow): Boolean = shown[window] ?: true
}

/** Records the window's shown state as Tao reports it, and returns it as Compose state. */
@Composable
fun TrackWindowShown(window: NucleusWindow, visible: Boolean): State<Boolean> {
    val state = remember(window) { mutableStateOf(visible) }
    state.value = visible && !window.isMinimized
    WindowShownRegistry.set(window, visible)
    DisposableEffect(window) {
        window.tao?.let { tao ->
            tao.onShown { WindowShownRegistry.set(window, true); state.value = !tao.isMinimized }
            tao.onWillHide { WindowShownRegistry.set(window, false); state.value = false }
            tao.onMinimizedChanged { minimized -> state.value = !minimized && WindowShownRegistry.isShown(window) }
        }
        onDispose { }
    }
    return state
}

/** Brings [window] back from the tray or the taskbar, above everything, with the keyboard focus. */
fun NucleusWindow.raise() {
    runCatching {
        show()
        if (isMinimized) setMinimized(false)
        toFront()
        requestFocus()
    }
    val hwnd = hwnd() ?: return
    runCatching {
        val user32 = User32.INSTANCE
        user32.ShowWindow(hwnd, WinUser.SW_RESTORE)
        user32.SetForegroundWindow(hwnd)
        user32.BringWindowToTop(hwnd)
    }
}

/**
 * Raises a topmost window above other topmost windows of the process (the mini player's settings above the
 * mini player, issue #76). `SetForegroundWindow` activates it; `BringWindowToTop` and a `SetWindowPos` to
 * the topmost band re-assert the order even when the foreground is refused.
 */
fun NucleusWindow.raiseAboveTopmost() {
    toFront()
    val hwnd = hwnd() ?: return
    val user32 = User32.INSTANCE
    runCatching { user32.SetForegroundWindow(hwnd) }
    runCatching { user32.BringWindowToTop(hwnd) }
    runCatching {
        user32.SetWindowPos(
            hwnd, WinDef.HWND(Pointer.createConstant(-1)), 0, 0, 0, 0,
            WinUser.SWP_NOMOVE or WinUser.SWP_NOSIZE or WinUser.SWP_NOACTIVATE,
        )
    }
}

/**
 * Cuts an opaque floating window to a rounded rectangle (compatibility mode, see [FloatingWindowCompat]):
 * a window region on Windows, re-applied as the window is resized. [inset] and [radius] are in dp.
 */
@Composable
fun KeepRoundedRegion(window: NucleusWindow, enabled: Boolean, inset: Double = 0.0, radius: () -> Double) {
    DisposableEffect(window, enabled) {
        if (!enabled || !isWindowsOs) return@DisposableEffect onDispose { }
        fun apply() {
            val hwnd = window.hwnd() ?: return
            val scale = window.tao?.scaleFactor?.takeIf { it > 0f } ?: 1f
            val rect = WinDef.RECT()
            if (!User32.INSTANCE.GetWindowRect(hwnd, rect)) return
            val w = rect.right - rect.left
            val h = rect.bottom - rect.top
            val i = (inset * scale).toInt()
            val d = (radius() * 2 * scale).toInt()
            val region = com.sun.jna.platform.win32.GDI32.INSTANCE.CreateRoundRectRgn(i, i, w - i + 1, h - i + 1, d, d)
            User32.INSTANCE.SetWindowRgn(hwnd, region, true)
        }
        var active = true
        window.tao?.onResized { _, _ -> if (active) runCatching { apply() } }
        runCatching { apply() }
        onDispose { active = false }
    }
}
