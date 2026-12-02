package com.alananasss.kittytune.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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

/**
 * Whether the window is minimised, asked of the system where it can be (IsIconic on Windows).
 *
 * [NucleusWindow.isMinimized] mirrors a flow fed by a Tao callback that has a single slot: anyone registering
 * `onMinimizedChanged` after Nucleus takes the slot, and from then on the flag stays at whatever it last was.
 * The system's own answer cannot go stale that way.
 */
fun NucleusWindow.isMinimizedNow(): Boolean {
    val hwnd = hwnd()
    if (hwnd != null) {
        // IsIconic, which JNA's User32 does not map: the WS_MINIMIZE style bit.
        return runCatching { User32.INSTANCE.GetWindowLong(hwnd, WinUser.GWL_STYLE) and WS_MINIMIZE != 0 }
            .getOrDefault(isMinimized)
    }
    return runCatching { tao?.isMinimized }.getOrNull() ?: isMinimized
}

private const val WS_MINIMIZE = 0x20000000
private const val WS_POPUP = 0x80000000.toInt()
private const val WS_CAPTION = 0x00C00000
private const val WS_SYSMENU = 0x00080000
private const val WS_MINIMIZEBOX = 0x00020000
private const val WS_MAXIMIZEBOX = 0x00010000
private const val NATIVE_CAPTION = WS_CAPTION or WS_SYSMENU or WS_MINIMIZEBOX or WS_MAXIMIZEBOX

/**
 * Takes the native caption off a borderless window (Windows only; a no-op elsewhere or when already done).
 *
 * Tao creates undecorated windows with WS_CAPTION and hides the title bar by drawing over it. When such a window
 * is activated (a click, the start of a drag) Windows repaints its own non-client area first, and the classic
 * caption ("KittyTune Mini Player" and its close box) shows for a moment. A popup-style window has no caption
 * for Windows to paint, and dragging by HTCAPTION hit-tests still works on it.
 */
fun NucleusWindow.removeNativeCaption() {
    val hwnd = hwnd() ?: return
    runCatching { NoNonClientPaint.install(hwnd) }
    runCatching {
        val user32 = User32.INSTANCE
        val style = user32.GetWindowLong(hwnd, WinUser.GWL_STYLE)
        if (style and NATIVE_CAPTION == 0 && style and WS_POPUP != 0) return
        user32.SetWindowLong(hwnd, WinUser.GWL_STYLE, (style and NATIVE_CAPTION.inv()) or WS_POPUP)
        user32.SetWindowPos(
            hwnd, null, 0, 0, 0, 0,
            WinUser.SWP_NOMOVE or WinUser.SWP_NOSIZE or WinUser.SWP_NOZORDER or WinUser.SWP_NOACTIVATE or WinUser.SWP_FRAMECHANGED,
        )
    }
}

/**
 * Keeps Windows from painting a non-client area over a borderless window.
 *
 * Even without a caption style, DefWindowProc repaints the non-client area when the window is activated
 * (WM_NCACTIVATE) and on WM_NCPAINT, and over Tao's transparent surface that shows as the classic title bar for a
 * moment. The window is subclassed (SetWindowSubclass, on the thread that owns it: Tao's loop, where composition
 * effects run): WM_NCACTIVATE goes on with lParam -1, which tells DefWindowProc not to repaint, and WM_NCPAINT is
 * dropped. Every other message goes to Tao unchanged.
 */
private object NoNonClientPaint {
    private const val WM_NCPAINT = 0x0085
    private const val WM_NCACTIVATE = 0x0086
    private const val WM_NCDESTROY = 0x0082
    private val SUBCLASS_ID = com.sun.jna.platform.win32.BaseTSD.ULONG_PTR(0x4B54_4E43) // "KTNC"

    interface SubclassProc : com.sun.jna.win32.StdCallLibrary.StdCallCallback {
        fun callback(
            hWnd: WinDef.HWND, uMsg: Int, wParam: WinDef.WPARAM, lParam: WinDef.LPARAM,
            uIdSubclass: com.sun.jna.platform.win32.BaseTSD.ULONG_PTR, dwRefData: com.sun.jna.platform.win32.BaseTSD.ULONG_PTR,
        ): WinDef.LRESULT
    }

    @Suppress("FunctionName")
    private interface Comctl32 : com.sun.jna.win32.StdCallLibrary {
        fun SetWindowSubclass(hWnd: WinDef.HWND, pfnSubclass: SubclassProc, uIdSubclass: com.sun.jna.platform.win32.BaseTSD.ULONG_PTR, dwRefData: com.sun.jna.platform.win32.BaseTSD.ULONG_PTR): Boolean
        fun RemoveWindowSubclass(hWnd: WinDef.HWND, pfnSubclass: SubclassProc, uIdSubclass: com.sun.jna.platform.win32.BaseTSD.ULONG_PTR): Boolean
        fun DefSubclassProc(hWnd: WinDef.HWND, uMsg: Int, wParam: WinDef.WPARAM, lParam: WinDef.LPARAM): WinDef.LRESULT
    }

    private val comctl32 by lazy { com.sun.jna.Native.load("comctl32", Comctl32::class.java) }
    private val installed = java.util.Collections.synchronizedSet(HashSet<Long>())

    /** One callback for every window, held here so it is never collected while Windows can call it. */
    private val proc = object : SubclassProc {
        override fun callback(
            hWnd: WinDef.HWND, uMsg: Int, wParam: WinDef.WPARAM, lParam: WinDef.LPARAM,
            uIdSubclass: com.sun.jna.platform.win32.BaseTSD.ULONG_PTR, dwRefData: com.sun.jna.platform.win32.BaseTSD.ULONG_PTR,
        ): WinDef.LRESULT = when (uMsg) {
            WM_NCPAINT -> WinDef.LRESULT(0)
            WM_NCACTIVATE -> comctl32.DefSubclassProc(hWnd, uMsg, wParam, WinDef.LPARAM(-1))
            WM_NCDESTROY -> {
                installed.remove(Pointer.nativeValue(hWnd.pointer))
                comctl32.RemoveWindowSubclass(hWnd, this, SUBCLASS_ID)
                comctl32.DefSubclassProc(hWnd, uMsg, wParam, lParam)
            }
            else -> comctl32.DefSubclassProc(hWnd, uMsg, wParam, lParam)
        }
    }

    fun install(hwnd: WinDef.HWND) {
        val key = Pointer.nativeValue(hwnd.pointer)
        if (!installed.add(key)) return
        if (!comctl32.SetWindowSubclass(hwnd, proc, SUBCLASS_ID, com.sun.jna.platform.win32.BaseTSD.ULONG_PTR(0))) installed.remove(key)
    }
}

/** Whether the window is on screen: shown and not minimised. */
fun NucleusWindow.isShowingOnScreen(): Boolean {
    if (isMinimizedNow()) return false
    val hwnd = hwnd()
    if (hwnd != null) return runCatching { User32.INSTANCE.IsWindowVisible(hwnd) }.getOrDefault(true)
    return WindowShownRegistry.isShown(this)
}

/** Outer bounds in logical (dp) screen coordinates, or null while the window is not realised. */
fun NucleusWindow.boundsDp(): com.alananasss.kittytune.core.ScreenRect? = boundsOnScreen()?.let {
    com.alananasss.kittytune.core.ScreenRect(it.x.toInt(), it.y.toInt(), it.width.toInt(), it.height.toInt())
}

/**
 * Shown/hidden as reported by Tao, for platforms without a cheap native query. Filled by
 * [TrackWindowShown], which every app window calls once.
 */
internal object WindowShownRegistry {
    private val shown = java.util.Collections.synchronizedMap(java.util.WeakHashMap<NucleusWindow, Boolean>())
    fun set(window: NucleusWindow, value: Boolean) { shown[window] = value }
    fun isShown(window: NucleusWindow): Boolean = shown[window] ?: true

    private val flows = java.util.WeakHashMap<NucleusWindow, kotlinx.coroutines.flow.MutableStateFlow<Boolean>>()

    /** The window's shown state as a flow, for code that must follow it while nothing recomposes. */
    @Synchronized
    fun flowOf(window: NucleusWindow): kotlinx.coroutines.flow.MutableStateFlow<Boolean> =
        flows.getOrPut(window) { kotlinx.coroutines.flow.MutableStateFlow(states[window]?.value ?: true) }

    private val states = java.util.WeakHashMap<NucleusWindow, androidx.compose.runtime.MutableState<Boolean>>()
    private val withCallbacks = java.util.Collections.newSetFromMap(java.util.WeakHashMap<NucleusWindow, Boolean>())

    @Synchronized
    fun stateOf(window: NucleusWindow, initial: Boolean): androidx.compose.runtime.MutableState<Boolean> =
        states.getOrPut(window) { mutableStateOf(initial) }

    /** True once per window: the caller installs the window's callbacks. */
    @Synchronized
    fun claimCallbacks(window: NucleusWindow): Boolean = window.tao != null && withCallbacks.add(window)
}

/**
 * Records the window's shown state as Tao reports it, and returns it as Compose state.
 *
 * One state per window, whoever asks: Tao's window callbacks have a single slot each, so when the seen-tracking
 * and the memory trim each registered their own, the later one silently took the callbacks from the first, and
 * the window's "can anyone see this" never heard of a minimise: the ambient pulse, the playhead and the pet kept
 * drawing for a minimised window.
 */
@Composable
fun TrackWindowShown(window: NucleusWindow, visible: Boolean): State<Boolean> {
    val state = remember(window) { WindowShownRegistry.stateOf(window, visible && !window.isMinimizedNow()) }
    val flow = remember(window) { WindowShownRegistry.flowOf(window) }
    val publish: (Boolean) -> Unit = remember(window) { { shown -> state.value = shown; flow.value = shown } }
    publish(visible && !window.isMinimizedNow())
    WindowShownRegistry.set(window, visible)
    DisposableEffect(window) {
        if (WindowShownRegistry.claimCallbacks(window)) {
            window.tao?.let { tao ->
                tao.onShown { WindowShownRegistry.set(window, true); publish(!window.isMinimizedNow()) }
                tao.onWillHide { WindowShownRegistry.set(window, false); publish(false) }
            }
        }
        onDispose { }
    }
    // Nucleus keeps Tao's minimise callback for itself and publishes it here; taking that callback over (as this
    // used to) also froze the window's own isMinimized/minimizedFlow at their last value.
    LaunchedEffect(window) {
        window.minimizedFlow.collect { minimized ->
            publish(!minimized && !window.isMinimizedNow() && WindowShownRegistry.isShown(window))
        }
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
