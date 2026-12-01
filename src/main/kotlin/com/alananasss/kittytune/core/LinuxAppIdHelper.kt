package com.alananasss.kittytune.core

import java.io.File
import java.nio.file.Files

/**
 * Ensures the Linux window manager / compositor associates KittyTune windows
 * with the correct application ID ("kittytune"), icon, and .desktop launcher.
 *
 * The windows are Tao (GTK) windows: on Wayland the compositor pairs them with the launcher through
 * the xdg_toplevel app_id, on X11 through `WM_CLASS`. Nucleus sends both from its app metadata, set
 * here. Compositors like Hyprland and shells like Quickshell / end-4 dotfiles resolve icons and window
 * rules from them.
 *
 * Also ensures that DISPLAY and XAUTHORITY are valid for the windows that still go through
 * XWayland (Nucleus' X11 popups).
 * Under modern Linux desktop environments (e.g. KDE Plasma / KWin, GNOME/Mutter, Hyprland),
 * Xwayland requires MIT-MAGIC-COOKIE authentication located in `/run/user/<uid>/xauth_*`.
 * If KittyTune is launched without XAUTHORITY in its inherited process environment (e.g. via
 * Gradle daemon with configuration cache, IDEs, desktop shortcuts, or subshells), AWT's
 * `X11GraphicsEnvironment.initDisplay` fails with "Can't connect to X11 window server using ':0'".
 * This helper discovers active Xauthority files and sets them at both libc and filesystem level
 * before Toolkit initialization.
 */
object LinuxAppIdHelper {

    const val APP_ID = LinuxDesktopIdentity.APP_ID

    @Volatile
    private var applied = false

    private interface GLib : com.sun.jna.Library {
        fun g_set_prgname(name: String)
    }

    /**
     * Names the program for GTK, before anything initialises it. The windows are GTK windows, and GTK takes their
     * Wayland app_id and X11 WM_CLASS from the program name, which is the executable's name ("KittyTune") unless set:
     * Nucleus' own startup.wm.class only reaches AWT windows. Without this the native build's windows did not match
     * kittytune.desktop, so docks and taskbars showed them without their launcher.
     */
    fun setProgramName(appId: String = APP_ID) {
        if (!System.getProperty("os.name").orEmpty().lowercase().contains("linux")) return
        runCatching { com.sun.jna.Native.load("glib-2.0", GLib::class.java).g_set_prgname(appId) }
            .onFailure { println("[LinuxAppIdHelper] g_set_prgname failed: ${it.message}") }
    }

    fun apply(appId: String = APP_ID) {
        if (applied) return
        val os = System.getProperty("os.name")?.lowercase().orEmpty()
        if (!os.contains("linux") && !os.contains("nix")) return
        applied = true

        // 1. Ensure valid DISPLAY and XAUTHORITY before initializing any X11/AWT subsystem
        ensureX11Environment()

        // 2. The window identity. Tao sends the Wayland app_id and the X11 WM_CLASS itself; it takes them
        //    from Nucleus' app metadata, which a jpackage build (not packaged by the Nucleus plugin) supplies
        //    through these properties. Compositors and docks match them against kittytune.desktop.
        System.setProperty("nucleus.app.linux.desktop.entry.id", appId)
        System.setProperty("nucleus.app.linux.startup.wm.class", appId)
    }

    private fun ensureX11Environment() {
        try {
            fixDisplay()
            fixXauthority()
        } catch (t: Throwable) {
            println("[LinuxAppIdHelper] Failed to prepare X11 environment: ${t.message}")
        }
    }

    private fun fixDisplay() {
        var display = System.getenv("DISPLAY")
        val x11SocketsDir = File("/tmp/.X11-unix")
        val availableDisplays = if (x11SocketsDir.isDirectory) {
            x11SocketsDir.listFiles()?.mapNotNull { file ->
                file.name.removePrefix("X").toIntOrNull()
            }?.sorted() ?: emptyList()
        } else {
            emptyList()
        }

        if (display.isNullOrBlank()) {
            if (availableDisplays.isNotEmpty()) {
                val targetDisplay = ":${availableDisplays.first()}"
                setNativeEnv("DISPLAY", targetDisplay)
                System.setProperty("display", targetDisplay)
            }
        } else {
            val currentNum = display.removePrefix(":").substringBefore(".").substringBefore(":").toIntOrNull()
            if (currentNum != null && availableDisplays.isNotEmpty() && !availableDisplays.contains(currentNum)) {
                val targetDisplay = ":${availableDisplays.first()}"
                setNativeEnv("DISPLAY", targetDisplay)
                System.setProperty("display", targetDisplay)
            }
        }
    }

    private fun fixXauthority() {
        val currentXauth = System.getenv("XAUTHORITY")
        if (!currentXauth.isNullOrBlank()) {
            val f = File(currentXauth)
            if (f.isFile && f.canRead() && f.length() > 0) {
                syncHomeXauthority(f)
                return
            }
        }

        val candidates = mutableListOf<File>()

        // 1. Check $XDG_RUNTIME_DIR or /run/user/<uid>
        val runtimeDirStr = System.getenv("XDG_RUNTIME_DIR")
        val runtimeDir = if (!runtimeDirStr.isNullOrBlank()) {
            File(runtimeDirStr)
        } else {
            File("/run/user").listFiles()?.firstOrNull { it.isDirectory && it.canRead() }
        }

        if (runtimeDir != null && runtimeDir.isDirectory) {
            runtimeDir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.startsWith("xauth") ||
                            file.name.contains("Xwaylandauth") ||
                            file.name.contains("xauthority", ignoreCase = true))) {
                    candidates.add(file)
                }
            }
        }

        // 2. Check /tmp
        File("/tmp").listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("xauth")) {
                candidates.add(file)
            }
        }

        // 3. Check ~/.Xauthority
        val homeXauth = File(System.getProperty("user.home"), ".Xauthority")
        if (homeXauth.isFile && !Files.isSymbolicLink(homeXauth.toPath())) {
            candidates.add(homeXauth)
        }

        val validCandidate = candidates
            .filter { it.canRead() && it.length() > 0 }
            .maxWithOrNull(compareBy { it.lastModified() })

        if (validCandidate != null) {
            setNativeEnv("XAUTHORITY", validCandidate.absolutePath)
            System.setProperty("xauthority", validCandidate.absolutePath)
            syncHomeXauthority(validCandidate)
        }
    }

    private fun syncHomeXauthority(targetFile: File) {
        try {
            val homeXauth = File(System.getProperty("user.home"), ".Xauthority")
            val linkPath = homeXauth.toPath()
            val targetPath = targetFile.toPath()

            if (Files.isSymbolicLink(linkPath)) {
                val currentTarget = runCatching { Files.readSymbolicLink(linkPath) }.getOrNull()
                if (currentTarget == targetPath) {
                    return
                }
                Files.deleteIfExists(linkPath)
            } else if (homeXauth.exists()) {
                if (homeXauth.canonicalPath == targetFile.canonicalPath) {
                    return
                }
                if (homeXauth.length() > 0) return
                Files.deleteIfExists(linkPath)
            }
            Files.createSymbolicLink(linkPath, targetPath)
        } catch (_: Throwable) {
            // Non-fatal if user home is read-only or symlink cannot be created
        }
    }

    private fun setNativeEnv(name: String, value: String) {
        try {
            com.sun.jna.NativeLibrary.getInstance("c").getFunction("setenv")
                .invokeInt(arrayOf<Any>(name, value, 1))
        } catch (_: Throwable) {
            // JNA might fail or libc might have different name on esoteric platforms
        }
    }

    private fun setViaUnsafe(clazz: Class<*>, field: java.lang.reflect.Field, value: String) {
        try {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val theUnsafeField = unsafeClass.getDeclaredField("theUnsafe")
            theUnsafeField.isAccessible = true
            val unsafe = theUnsafeField.get(null)

            val staticFieldBase = unsafeClass.getMethod("staticFieldBase", java.lang.reflect.Field::class.java)
            val staticFieldOffset = unsafeClass.getMethod("staticFieldOffset", java.lang.reflect.Field::class.java)
            val putObject = unsafeClass.getMethod("putObject", Any::class.java, Long::class.javaPrimitiveType, Any::class.java)

            val base = staticFieldBase.invoke(unsafe, field)
            val offset = staticFieldOffset.invoke(unsafe, field) as Long
            putObject.invoke(unsafe, base, offset, value)
        } catch (t: Throwable) {
            println("[LinuxAppIdHelper] Unsafe fallback failed: ${t.message}")
        }
    }
}
