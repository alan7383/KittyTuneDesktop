import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.alananasss.kittytune.core.hwnd
import com.alananasss.kittytune.data.theme.WindowsFullScreen
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import dev.nucleusframework.application.Window
import dev.nucleusframework.application.nucleusApplication
import kotlinx.coroutines.delay
import org.junit.After
import org.junit.Assert.assertFalse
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

class WindowsFullScreenIntegrationTest {

    @Before
    @After
    fun resetState() {
        WindowsFullScreen.resetForTesting()
    }

    @Test
    fun testPlatformDetection() {
        val osName = System.getProperty("os.name").lowercase()
        if (osName.contains("win")) {
            assertTrue("WindowsFullScreen.isWindows should be true on Windows/Wine", WindowsFullScreen.isWindows)
        } else {
            assertFalse("WindowsFullScreen.isWindows should be false on non-Windows", WindowsFullScreen.isWindows)
        }
    }

    @Test
    fun testNonWindowsGracefulHandling() {
        assumeFalse("Only runs on non-Windows", WindowsFullScreen.isWindows)
        assertFalse(WindowsFullScreen.enter(null))
        assertFalse(WindowsFullScreen.exit(null))
    }

    @Test
    fun testWindowsFullscreenEnterAndExitRestoresBounds() {
        assumeTrue("Only runs on Windows/Wine", WindowsFullScreen.isWindows)
        assumeFalse("Requires graphical environment", GraphicsEnvironment.isHeadless())

        val javaExe = File(System.getProperty("java.home"), "bin/java.exe").absolutePath
        val cp = System.getProperty("java.class.path").replace('\\', '/')
        val argsFile = File.createTempFile("kittytune-fs-int-", ".args")
        try {
            argsFile.writeText("-cp \"$cp\"\n")
            val proc = ProcessBuilder(javaExe, "@${argsFile.absolutePath}", "WindowsFullScreenIntegrationProbe")
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(45, TimeUnit.SECONDS)
            if (!finished) proc.destroyForcibly()
            val output = proc.inputStream.bufferedReader().readText()
            assertTrue("Fullscreen integration probe timed out:\n$output", finished)
            assertTrue("Fullscreen integration probe failed (exit=${proc.exitValue()}):\n$output", proc.exitValue() == 0)
        } finally {
            argsFile.delete()
        }
    }
}

object WindowsFullScreenIntegrationProbe {
    private fun nativeRect(hwnd: WinDef.HWND): Rectangle {
        val r = WinDef.RECT()
        User32.INSTANCE.GetWindowRect(hwnd, r)
        return Rectangle(r.left, r.top, r.right - r.left, r.bottom - r.top)
    }

    @JvmStatic
    fun main(args: Array<String>) {
        var failure: Throwable? = null
        nucleusApplication(args, enableSingleInstance = false) {
            val state = WindowState(position = WindowPosition(150.dp, 120.dp), size = DpSize(800.dp, 600.dp))
            Window(
                onCloseRequest = { exitApplication() },
                state = state,
                title = "IntegrationFullscreenProbe",
                undecorated = false,
            ) {
                val window = nucleusWindow
                LaunchedEffect(window) {
                    runCatching {
                        delay(400)
                        val hwnd = checkNotNull(window.hwnd()) { "Native window HWND must be resolved" }
                        val initial = nativeRect(hwnd)

                        for (i in 1..3) {
                            check(WindowsFullScreen.enter(window)) { "Iteration $i: enter() failed" }
                            check(WindowsFullScreen.isFullScreen) { "Iteration $i: isFullScreen must be true" }
                            delay(350)

                            check(WindowsFullScreen.exit(window)) { "Iteration $i: exit() failed" }
                            check(!WindowsFullScreen.isFullScreen) { "Iteration $i: isFullScreen must be false" }
                            delay(350)

                            val after = nativeRect(hwnd)
                            check(
                                abs(initial.x - after.x) <= 2 &&
                                    abs(initial.y - after.y) <= 2 &&
                                    abs(initial.width - after.width) <= 2 &&
                                    abs(initial.height - after.height) <= 2
                            ) { "Iteration $i: bounds drifted initial=$initial after=$after" }
                        }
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
