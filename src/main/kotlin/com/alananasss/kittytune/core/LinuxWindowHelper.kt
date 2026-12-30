package com.alananasss.kittytune.core

import dev.nucleusframework.application.NucleusWindow

/**
 * Platform facts for the floating windows (mini player, Kitty pet).
 *
 * Keeping them out of the taskbar and Alt+Tab used to take X11 atoms and Win32 styles applied to AWT
 * frames; Nucleus does it with `hiddenFromDock` (WS_EX_TOOLWINDOW on Windows, the skip-taskbar hint on
 * Linux). Moving them with the pointer is a native window move asked of the compositor, which also works
 * on native Wayland, where a client cannot place its own windows.
 */
object LinuxWindowHelper {

    val isLinux: Boolean by lazy {
        val os = System.getProperty("os.name").lowercase()
        os.contains("linux") || os.contains("nix")
    }

    val isWindows: Boolean by lazy {
        System.getProperty("os.name").lowercase().contains("win")
    }

    val isWayland: Boolean by lazy {
        isLinux && (
            System.getenv("WAYLAND_DISPLAY") != null ||
                System.getenv("XDG_SESSION_TYPE")?.equals("wayland", ignoreCase = true) == true
            )
    }

    /**
     * The app's windows are native Wayland ones: Tao picks Wayland whenever WAYLAND_DISPLAY is set, unless
     * GDK_BACKEND says x11. Such a window can neither place itself nor learn where it is.
     */
    val nativeWaylandWindows: Boolean by lazy {
        isLinux && !System.getenv("WAYLAND_DISPLAY").isNullOrEmpty() &&
            System.getenv("GDK_BACKEND")?.trim()?.startsWith("x11") != true
    }

    /**
     * Hands the move of [window] to the window manager, as a press on a title bar would. Call from the
     * pointer press that starts the drag. Returns false when the native window is not there yet.
     */
    fun startNativeMove(window: NucleusWindow): Boolean {
        val tao = window.tao ?: return false
        return runCatching { tao.dragWindow(); true }.getOrDefault(false)
    }
}
