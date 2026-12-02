package com.alananasss.kittytune.core

import com.sun.jna.Native
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import dev.nucleusframework.window.tao.TaoScreenGeometry
import dev.nucleusframework.window.tao.TaoWindow

/** A rectangle in logical (dp) screen coordinates, the unit of Compose window positions. */
data class ScreenRect(val x: Int, val y: Int, val width: Int, val height: Int) {
    fun contains(px: Int, py: Int): Boolean = px >= x && py >= y && px < x + width && py < y + height
}

/**
 * Screens and pointer, without AWT's `GraphicsEnvironment`, `Toolkit.getScreenInsets` or `MouseInfo`.
 *
 * Windows answers per monitor (the work area of the monitor under a point, at that monitor's own scale), which
 * is what placing a window on a second screen needs. macOS and Linux get the primary monitor's work area from
 * Tao; positions there are the compositor's business anyway (native Wayland ignores them).
 */
object ScreenGeometry {
    private val isWindows = System.getProperty("os.name").lowercase().contains("win")
    private val isMac = System.getProperty("os.name").lowercase().let { it.contains("mac") || it.contains("darwin") }

    @com.sun.jna.Structure.FieldOrder("x", "y")
    open class CGPoint : com.sun.jna.Structure() {
        @JvmField var x: Double = 0.0
        @JvmField var y: Double = 0.0

        class ByValue : CGPoint(), com.sun.jna.Structure.ByValue
    }

    private interface CoreGraphics : com.sun.jna.Library {
        fun CGEventCreate(source: com.sun.jna.Pointer?): com.sun.jna.Pointer?
        fun CGEventGetLocation(event: com.sun.jna.Pointer): CGPoint.ByValue
    }

    private interface CoreFoundation : com.sun.jna.Library {
        fun CFRelease(cf: com.sun.jna.Pointer)
    }

    private val coreGraphics: CoreGraphics? by lazy {
        if (isMac) runCatching { Native.load("CoreGraphics", CoreGraphics::class.java) }.getOrNull() else null
    }
    private val coreFoundation: CoreFoundation? by lazy {
        if (isMac) runCatching { Native.load("CoreFoundation", CoreFoundation::class.java) }.getOrNull() else null
    }

    private interface Shcore : StdCallLibrary {
        fun GetDpiForMonitor(monitor: WinUser.HMONITOR, type: Int, dpiX: IntByReference, dpiY: IntByReference): Int
    }

    private val shcore: Shcore? by lazy { if (isWindows) runCatching { Native.load("shcore", Shcore::class.java) }.getOrNull() else null }

    private fun monitorScale(monitor: WinUser.HMONITOR): Float {
        val x = IntByReference()
        val y = IntByReference()
        val ok = runCatching { shcore?.GetDpiForMonitor(monitor, 0, x, y) == 0 }.getOrDefault(false)
        return if (ok && x.value > 0) x.value / 96f else 1f
    }

    private fun windowsWorkArea(monitor: WinUser.HMONITOR): Pair<ScreenRect, ScreenRect> {
        val info = WinUser.MONITORINFO()
        User32.INSTANCE.GetMonitorInfo(monitor, info)
        val s = monitorScale(monitor)
        fun WinDef.RECT.dp() = ScreenRect((left / s).toInt(), (top / s).toInt(), ((right - left) / s).toInt(), ((bottom - top) / s).toInt())
        return info.rcWork.dp() to info.rcMonitor.dp()
    }

    /** The usable area (screen minus taskbar) of the monitor nearest to the dp point, or of the primary one. */
    fun usableAt(xDp: Int? = null, yDp: Int? = null, window: TaoWindow? = null): ScreenRect =
        areaAt(xDp, yDp, window).first

    /** The whole monitor nearest to the dp point. */
    fun screenAt(xDp: Int? = null, yDp: Int? = null, window: TaoWindow? = null): ScreenRect =
        areaAt(xDp, yDp, window).second

    /** The scale of the monitor nearest to the dp point (1.0 at 96 dpi). */
    fun scaleAt(xDp: Int? = null, yDp: Int? = null, window: TaoWindow? = null): Float {
        if (isWindows) {
            val monitor = monitorNear(xDp, yDp)
            if (monitor != null) return monitorScale(monitor)
        }
        return runCatching { TaoScreenGeometry.primaryMonitorScaleFactor(window) }.getOrDefault(1f).coerceAtLeast(1f)
    }

    private class MonitorMatcher(
        private val xDp: Int,
        private val yDp: Int,
    ) : WinUser.MONITORENUMPROC {
        var found: WinUser.HMONITOR? = null

        override fun apply(
            monitor: WinUser.HMONITOR,
            hdc: WinDef.HDC?,
            rect: WinDef.RECT?,
            data: WinDef.LPARAM?,
        ): Int {
            val (_, screen) = windowsWorkArea(monitor)
            return if (screen.contains(xDp, yDp)) {
                found = monitor
                0
            } else {
                1
            }
        }
    }

    private fun monitorNear(xDp: Int?, yDp: Int?): WinUser.HMONITOR? = runCatching {
        val user32 = User32.INSTANCE
        if (xDp == null || yDp == null) {
            return@runCatching user32.MonitorFromPoint(WinDef.POINT.ByValue(0, 0), WinUser.MONITOR_DEFAULTTOPRIMARY)
        }
        // dp to px needs the monitor's scale, which needs the monitor: try each monitor's own scale.
        val matcher = MonitorMatcher(xDp, yDp)
        user32.EnumDisplayMonitors(null, null, matcher, null)
        matcher.found ?: user32.MonitorFromPoint(WinDef.POINT.ByValue(0, 0), WinUser.MONITOR_DEFAULTTOPRIMARY)
    }.getOrNull()

    private fun areaAt(xDp: Int?, yDp: Int?, window: TaoWindow?): Pair<ScreenRect, ScreenRect> {
        if (isWindows) {
            val monitor = monitorNear(xDp, yDp)
            if (monitor != null) return runCatching { windowsWorkArea(monitor) }.getOrNull() ?: fallback()
        }
        val px = runCatching { TaoScreenGeometry.primaryMonitorWorkAreaPx(window) }.getOrNull()
        val scale = runCatching { TaoScreenGeometry.primaryMonitorScaleFactor(window) }.getOrDefault(1f).takeIf { it > 0f } ?: 1f
        if (px == null || px.size < 4) return fallback()
        val work = ScreenRect((px[0] / scale).toInt(), (px[1] / scale).toInt(), (px[2] / scale).toInt(), (px[3] / scale).toInt())
        return work to work
    }

    private fun fallback(): Pair<ScreenRect, ScreenRect> {
        val r = ScreenRect(0, 0, 1440, 900)
        return r to r
    }

    /**
     * Where the pointer is, in dp, where the platform tells us without a window: Windows, macOS
     * (global Quartz top-left coordinates), and Hyprland through its IPC socket (a Wayland client
     * is never told where the pointer or its own windows are on screen; Hyprland's logical
     * coordinates are XWayland's, which is where the floating menus' panels live). Null elsewhere.
     */
    fun pointerDp(): Pair<Int, Int>? {
        if (isMac) return macPointerDp()
        if (!isWindows) return hyprlandPointer()
        return runCatching {
            val point = WinDef.POINT()
            if (!User32.INSTANCE.GetCursorPos(point)) return null
            val monitor = User32.INSTANCE.MonitorFromPoint(WinDef.POINT.ByValue(point.x, point.y), WinUser.MONITOR_DEFAULTTONEAREST)
            val scale = monitorScale(monitor)
            (point.x / scale).toInt() to (point.y / scale).toInt()
        }.getOrNull()
    }

    private fun macPointerDp(): Pair<Int, Int>? = runCatching {
        val cg = coreGraphics ?: return null
        val cf = coreFoundation ?: return null
        val ev = cg.CGEventCreate(null) ?: return null
        try {
            val pt = cg.CGEventGetLocation(ev)
            pt.x.toInt() to pt.y.toInt()
        } finally {
            cf.CFRelease(ev)
        }
    }.getOrNull()

    private val hyprlandSocket: java.nio.file.Path? by lazy {
        val signature = System.getenv("HYPRLAND_INSTANCE_SIGNATURE")?.takeIf { it.isNotBlank() } ?: return@lazy null
        val runtime = System.getenv("XDG_RUNTIME_DIR")?.takeIf { it.isNotBlank() } ?: return@lazy null
        java.nio.file.Path.of(runtime, "hypr", signature, ".socket.sock").takeIf { java.nio.file.Files.exists(it) }
    }

    private val cursorPosJson = Regex("\"x\"\\s*:\\s*(-?\\d+)[\\s\\S]*?\"y\"\\s*:\\s*(-?\\d+)")

    private fun hyprlandPointer(): Pair<Int, Int>? {
        val path = hyprlandSocket ?: return null
        return runCatching {
            java.nio.channels.SocketChannel.open(java.net.StandardProtocolFamily.UNIX).use { channel ->
                channel.connect(java.net.UnixDomainSocketAddress.of(path))
                channel.write(java.nio.ByteBuffer.wrap("j/cursorpos".toByteArray()))
                val reply = java.io.ByteArrayOutputStream()
                val buffer = java.nio.ByteBuffer.allocate(256)
                while (channel.read(buffer.clear()) > 0) reply.write(buffer.array(), 0, buffer.position())
                val match = cursorPosJson.find(reply.toString(Charsets.UTF_8)) ?: return null
                match.groupValues[1].toInt() to match.groupValues[2].toInt()
            }
        }.getOrNull()
    }
}
