package com.alananasss.kittytune.data.theme

import com.alananasss.kittytune.core.hwnd
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.COM.Unknown
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.WTypes
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.PointerByReference
import dev.nucleusframework.application.NucleusWindow

/**
 * Borderless full screen for the main window.
 *
 * Tao implements it natively (on Windows a borderless window sized to the monitor, kept under DWM so
 * screenshots, overlays and other monitors keep working — what this object used to do by hand on the AWT
 * frame). What is left here is the shell hint: `ITaskbarList2::MarkFullscreenWindow` keeps the taskbar
 * behind the window even when another monitor takes the focus.
 */
object WindowsFullScreen {

    val isWindows: Boolean = System.getProperty("os.name").lowercase().contains("win")

    private val CLSID_TaskbarList = Guid.GUID("{56FDF344-FD6D-11d0-958A-006097C9A090}")
    private val IID_ITaskbarList2 = Guid.GUID("{602D4995-B13A-429B-A66E-1935E44F4317}")

    @Volatile
    var isFullScreen: Boolean = false
        private set

    fun resetForTesting() {
        isFullScreen = false
    }

    fun enter(window: NucleusWindow?): Boolean {
        if (window == null) return false
        window.setFullscreen(true)
        isFullScreen = true
        window.hwnd()?.let { hwnd -> Thread({ markFullscreenWindow(hwnd, true) }, "taskbar-fullscreen").apply { isDaemon = true }.start() }
        return true
    }

    fun exit(window: NucleusWindow?): Boolean {
        if (window == null) return false
        window.hwnd()?.let { hwnd -> Thread({ markFullscreenWindow(hwnd, false) }, "taskbar-fullscreen").apply { isDaemon = true }.start() }
        window.setFullscreen(false)
        isFullScreen = false
        return true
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
     * so that the taskbar remains behind the fullscreen window even on multi-monitor focus loss.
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
