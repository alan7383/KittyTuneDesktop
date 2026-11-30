import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.alananasss.kittytune.core.hwnd
import com.alananasss.kittytune.data.theme.WindowsFullScreen
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import dev.nucleusframework.application.Window
import dev.nucleusframework.application.nucleusApplication
import kotlinx.coroutines.delay
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Fullscreen must cover exactly one monitor, whatever the display scaling (issue #66: "in full-screen
 * mode, the content spills over to the second monitor").
 *
 * Runs inside an isolated child JVM because Tao's native event loop terminates the process on exit.
 */
class WindowsFullScreenDpiTest {

    @Before
    @After
    fun resetState() {
        WindowsFullScreen.resetForTesting()
    }

    @Test
    fun fullscreenCoversExactlyTheMonitorAndRestoresTheNativeRectangle() {
        assumeTrue("Only runs on Windows", WindowsFullScreen.isWindows)
        assumeFalse("Requires graphical environment", GraphicsEnvironment.isHeadless())

        val javaExe = File(System.getProperty("java.home"), "bin/java.exe").absolutePath
        val cp = System.getProperty("java.class.path").replace('\\', '/')
        val argsFile = File.createTempFile("kittytune-fs-dpi-", ".args")
        try {
            argsFile.writeText("-cp \"$cp\"\n")
            val cmd = buildList {
                add(javaExe)
                System.getProperty("sun.java2d.uiScale")?.let { add("-Dsun.java2d.uiScale=$it") }
                add("@${argsFile.absolutePath}")
                add("WindowsFullScreenDpiProbe")
            }
            val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val finished = proc.waitFor(30, TimeUnit.SECONDS)
            if (!finished) proc.destroyForcibly()
            val output = proc.inputStream.bufferedReader().readText()
            assertTrue("Fullscreen DPI probe timed out:\n$output", finished)
            assertTrue("Fullscreen DPI probe failed (exit=${proc.exitValue()}):\n$output", proc.exitValue() == 0)
        } finally {
            argsFile.delete()
        }
    }
}

object WindowsFullScreenDpiProbe {
    private fun nativeRect(hwnd: WinDef.HWND): Rectangle {
        val r = WinDef.RECT()
        User32.INSTANCE.GetWindowRect(hwnd, r)
        return Rectangle(r.left, r.top, r.right - r.left, r.bottom - r.top)
    }

    private fun monitorRect(hwnd: WinDef.HWND): Rectangle {
        val mon = User32.INSTANCE.MonitorFromWindow(hwnd, WinUser.MONITOR_DEFAULTTONEAREST)
        val mi = WinUser.MONITORINFO()
        User32.INSTANCE.GetMonitorInfo(mon, mi)
        val m = mi.rcMonitor
        return Rectangle(m.left, m.top, m.right - m.left, m.bottom - m.top)
    }

    @JvmStatic
    fun main(args: Array<String>) {
        var failure: Throwable? = null
        nucleusApplication(args, enableSingleInstance = false) {
            val state = WindowState(position = WindowPosition(100.dp, 100.dp), size = DpSize(500.dp, 400.dp))
            Window(
                onCloseRequest = { exitApplication() },
                state = state,
                title = "DpiFullscreenProbe",
                undecorated = true,
            ) {
                val window = nucleusWindow
                LaunchedEffect(window) {
                    runCatching {
                        delay(400)
                        val hwnd = checkNotNull(window.hwnd()) { "Window HWND must be realized" }
                        val before = nativeRect(hwnd)

                        check(WindowsFullScreen.enter(window)) { "enter() must return true" }
                        delay(500)

                        val monitor = monitorRect(hwnd)
                        val actual = nativeRect(hwnd)
                        check(
                            abs(monitor.x - actual.x) <= 1 &&
                                abs(monitor.y - actual.y) <= 1 &&
                                abs(monitor.width - actual.width) <= 1 &&
                                abs(monitor.height - actual.height) <= 1
                        ) { "Fullscreen must cover monitor: expected=$monitor actual=$actual" }

                        check(WindowsFullScreen.exit(window)) { "exit() must return true" }
                        delay(500)

                        val afterExit = nativeRect(hwnd)
                        check(
                            abs(before.x - afterExit.x) <= 1 &&
                                abs(before.y - afterExit.y) <= 1 &&
                                abs(before.width - afterExit.width) <= 1 &&
                                abs(before.height - afterExit.height) <= 1
                        ) { "Leaving fullscreen must restore rectangle: before=$before after=$afterExit" }
                    }.onFailure { failure = it }
                    exitApplication()
                }
            }
        }
        failure?.let {
            it.printStackTrace()
            System.exit(1)
        }
    }
}
