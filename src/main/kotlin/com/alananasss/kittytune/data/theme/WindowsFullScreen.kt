package com.alananasss.kittytune.data.theme

import com.alananasss.kittytune.core.hwnd
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.COM.Unknown
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WTypes
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.PointerByReference
import dev.nucleusframework.application.NucleusWindow
import java.util.concurrent.Executors

/**
 * Borderless full screen for the main window.
 *
 * Tao implements it natively (on Windows a borderless window sized to the monitor, kept under DWM so
 * screenshots, overlays and other monitors keep working).
 *
 * Z-order & taskbar handoff (#10):
 * - While KittyTune is fullscreen AND focused, `ITaskbarList2::MarkFullscreenWindow(hwnd, TRUE)`
 *   keeps the taskbar tucked behind the window so fullscreen covers everything cleanly.
 * - The window is explicitly kept non-topmost (`HWND_NOTOPMOST`), and the moment focus leaves
 *   KittyTune (e.g. clicking another app on the taskbar or Alt+Tab), `MarkFullscreenWindow(hwnd, FALSE)`
 *   releases the shell fullscreen lock so any other app rises smoothly above KittyTune fullscreen and
 *   can be used or minimized without ever exiting fullscreen.
 */
object WindowsFullScreen {

    val isWindows: Boolean = System.getProperty("os.name").lowercase().contains("win")

    /**
     * Turns off Nucleus's DirectComposition copy of every frame, which froze the mouse pointer in full screen.
     *
     * Nucleus presents each frame through a blt swapchain, and while a window overhangs the desktop it copies the
     * frame into a flip-model DirectComposition swapchain as well, for the pixels a blt present loses off-screen.
     * Its full screen overhangs the monitor on purpose (two pixels, to stay out of independent flip), so in full
     * screen the copy runs on every frame, and PresentMon showed it promoted to a hardware overlay plane
     * ("Hardware Composed: Independent Flip") over the whole monitor. There the pointer stopped being redrawn: the
     * mouse still moved, clicked and hovered, the picture of the pointer stood still (seen on an AMD GPU, native
     * build, since the move to Nucleus). Without the copy the full screen is one composed blt present, as it was.
     *
     * What the copy buys elsewhere is small for this app: a window dragged partly off-screen is repainted when it
     * moves back instead of being copied (Nucleus's path for GPUs without the mirror), and the off-screen pixels of a
     * maximised window's invisible border are not drawn. `-Dnucleus.tao.windowsFrameMirror=true` brings it back.
     */
    fun turnOffFrameMirror() {
        if (isWindows && System.getProperty(FRAME_MIRROR_PROPERTY) == null) {
            System.setProperty(FRAME_MIRROR_PROPERTY, "false")
        }
    }

    private const val FRAME_MIRROR_PROPERTY = "nucleus.tao.windowsFrameMirror"

    private val CLSID_TaskbarList = Guid.GUID("{56FDF344-FD6D-11d0-958A-006097C9A090}")
    private val IID_ITaskbarList2 = Guid.GUID("{602D4995-B13A-429B-A66E-1935E44F4317}")
    private val HWND_NOTOPMOST = WinDef.HWND(Pointer.createConstant(-2))
    private const val WS_EX_TOPMOST = 0x00000008
    private const val SWP_NON_TOPMOST_FLAGS =
        WinUser.SWP_NOMOVE or WinUser.SWP_NOSIZE or WinUser.SWP_NOACTIVATE or WinUser.SWP_NOSENDCHANGING

    /** Single serial daemon thread so MarkFullscreenWindow(true/false) calls never race out of order. */
    private val taskbarExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "taskbar-fullscreen").apply { isDaemon = true }
    }

    @Volatile
    var isFullScreen: Boolean = false
        private set

    @Volatile
    internal var taskbarMarkedFullscreen: Boolean = false
        private set

    /** Testable hook for Win32 shell fullscreen marking. */
    @Volatile
    internal var shellFullscreenMarker: (WinDef.HWND, Boolean) -> Unit = { hwnd, fullscreen ->
        taskbarExecutor.execute { markFullscreenWindow(hwnd, fullscreen) }
    }

    /** Testable hook for clearing WS_EX_TOPMOST on Windows. */
    @Volatile
    internal var nonTopmostEnforcer: (WinDef.HWND) -> Unit = ::clearTopmostWin32

    fun resetForTesting() {
        isFullScreen = false
        taskbarMarkedFullscreen = false
        shellFullscreenMarker = { hwnd, fullscreen ->
            taskbarExecutor.execute { markFullscreenWindow(hwnd, fullscreen) }
        }
        nonTopmostEnforcer = ::clearTopmostWin32
    }

    fun enter(window: NucleusWindow?): Boolean {
        if (window == null) return false
        runCatching { window.setAlwaysOnTop(false) }
        window.setFullscreen(true)
        isFullScreen = true
        val focused = runCatching { window.isFocused }.getOrDefault(true)
        window.hwnd()?.let { hwnd ->
            ensureNonTopmost(hwnd)
            updateTaskbarFullscreenMark(hwnd, shouldMark = focused)
            // Re-assert non-topmost after Tao's native fullscreen transition settles on Windows.
            taskbarExecutor.execute {
                runCatching { Thread.sleep(150) }
                if (isFullScreen) ensureNonTopmost(hwnd)
            }
        }
        return true
    }

    /**
     * Tracks focus changes while fullscreen (#10):
     * - Losing focus releases the shell fullscreen mark and keeps the window non-topmost so another app
     *   activated from the taskbar or Alt+Tab pops cleanly in front of KittyTune.
     * - Regaining focus re-engages the fullscreen mark so KittyTune covers the taskbar again.
     */
    fun onFocusChanged(window: NucleusWindow?, focused: Boolean) {
        if (!isFullScreen || window == null) return
        runCatching { window.setAlwaysOnTop(false) }
        window.hwnd()?.let { hwnd ->
            ensureNonTopmost(hwnd)
            updateTaskbarFullscreenMark(hwnd, shouldMark = focused)
        }
    }

    fun exit(window: NucleusWindow?): Boolean {
        if (window == null) return false
        isFullScreen = false
        window.hwnd()?.let { hwnd ->
            ensureNonTopmost(hwnd)
            updateTaskbarFullscreenMark(hwnd, shouldMark = false)
        }
        window.setFullscreen(false)
        return true
    }

    internal fun applyFocusStateForHandle(hwnd: WinDef.HWND, focused: Boolean) {
        if (!isFullScreen) return
        ensureNonTopmost(hwnd)
        updateTaskbarFullscreenMark(hwnd, shouldMark = focused)
    }

    private fun ensureNonTopmost(hwnd: WinDef.HWND) {
        runCatching { nonTopmostEnforcer(hwnd) }
    }

    @Synchronized
    private fun updateTaskbarFullscreenMark(hwnd: WinDef.HWND, shouldMark: Boolean) {
        if (taskbarMarkedFullscreen == shouldMark) return
        taskbarMarkedFullscreen = shouldMark
        runCatching { shellFullscreenMarker(hwnd, shouldMark) }
    }

    private fun clearTopmostWin32(hwnd: WinDef.HWND) {
        runCatching {
            val exStyle = User32.INSTANCE.GetWindowLong(hwnd, WinUser.GWL_EXSTYLE)
            if ((exStyle and WS_EX_TOPMOST) != 0) {
                User32.INSTANCE.SetWindowPos(hwnd, HWND_NOTOPMOST, 0, 0, 0, 0, SWP_NON_TOPMOST_FLAGS)
            }
        }
    }

    /**
     * Win32 ITaskbarList2 COM wrapper via JNA.
     * Method 3: HrInit()
     * Method 8: MarkFullscreenWindow(HWND hwnd, BOOL fFullscreen)
     */
    internal class TaskbarList2(pvInstance: Pointer) : Unknown(pvInstance) {
        fun hrInit(): Int {
            return _invokeNativeInt(3, arrayOf(pointer))
        }

        fun markFullscreenWindow(hwnd: WinDef.HWND, fullscreen: Boolean): Int {
            return _invokeNativeInt(8, arrayOf(pointer, hwnd, if (fullscreen) 1 else 0))
        }
    }

    /**
     * Informs Windows Explorer Shell that a window is fullscreen or windowed,
     * so that the taskbar stays behind the window while KittyTune is focused,
     * and lets other apps surface cleanly on top when focus moves away.
     */
    private fun markFullscreenWindow(hwnd: WinDef.HWND, fullscreen: Boolean) {
        runCatching {
            val coInitHr = Ole32.INSTANCE.CoInitializeEx(Pointer.NULL, Ole32.COINIT_APARTMENTTHREADED)
            val shouldUninit = coInitHr.toInt() == 0 || coInitHr.toInt() == 1
            try {
                val ppv = PointerByReference()
                val hr = Ole32.INSTANCE.CoCreateInstance(
                    CLSID_TaskbarList,
                    Pointer.NULL,
                    WTypes.CLSCTX_ALL,
                    IID_ITaskbarList2,
                    ppv
                )
                if (hr.toInt() == 0 && ppv.value != null && ppv.value != Pointer.NULL) {
                    val taskbarList = TaskbarList2(ppv.value)
                    try {
                        taskbarList.hrInit()
                        taskbarList.markFullscreenWindow(hwnd, fullscreen)
                    } finally {
                        taskbarList.Release()
                    }
                }
            } finally {
                if (shouldUninit) {
                    Ole32.INSTANCE.CoUninitialize()
                }
            }
        }
    }

}
