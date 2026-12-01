import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.DpSize
import com.alananasss.kittytune.core.hwnd
import com.alananasss.kittytune.data.theme.WindowsFullScreen
import dev.nucleusframework.application.NucleusWindow
import dev.nucleusframework.application.NucleusWindowUnsafe
import dev.nucleusframework.window.tao.TaoWindow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WindowsFullScreenTest {

    private class FakeNucleusWindow : NucleusWindow {
        var lastFullscreenRequested: Boolean? = null
        var fullscreenCallCount = 0

        override val isFocused: Boolean = false
        override val isMinimized: Boolean = false
        override val isMaximized: Boolean = false
        override val isFullscreen: Boolean get() = lastFullscreenRequested == true
        override fun show() {}
        override fun hide() {}
        override fun toFront() {}
        override fun requestFocus() {}
        override fun setMinimized(minimized: Boolean) {}
        override fun setMaximized(maximized: Boolean) {}
        override fun setFullscreen(fullscreen: Boolean) {
            lastFullscreenRequested = fullscreen
            fullscreenCallCount++
        }
        override fun setAlwaysOnTop(alwaysOnTop: Boolean) {}
        override fun setMinimumSize(size: DpSize?) {}
        override fun setIcon(painter: Painter?) {}
        override fun close() {}
        override val focusFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val minimizedFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val maximizedFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val fullscreenFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val unsafe: NucleusWindowUnsafe = object : NucleusWindowUnsafe {
            override val taoWindow: TaoWindow? = null
            override val taoHandle: Long? = null
        }
    }

    @Before
    @After
    fun resetState() {
        WindowsFullScreen.resetForTesting()
    }

    @Test
    fun testNullWindowHandling() {
        assertFalse("Entering fullscreen with null window should return false safely", WindowsFullScreen.enter(null))
        assertFalse("Exiting fullscreen with null window should return false safely", WindowsFullScreen.exit(null))
        assertFalse("isFullScreen should initially be false", WindowsFullScreen.isFullScreen)
    }

    @Test
    fun testUnrealizedWindowHandling() {
        val window = FakeNucleusWindow()
        assertNull("Unrealized window should return null HWND", window.hwnd())

        assertTrue("Entering fullscreen delegates to NucleusWindow", WindowsFullScreen.enter(window))
        assertTrue("isFullScreen must reflect enter()", WindowsFullScreen.isFullScreen)
        assertEquals(true, window.lastFullscreenRequested)

        assertTrue("Exiting fullscreen delegates to NucleusWindow", WindowsFullScreen.exit(window))
        assertFalse("isFullScreen must reflect exit()", WindowsFullScreen.isFullScreen)
        assertEquals(false, window.lastFullscreenRequested)
        assertEquals(2, window.fullscreenCallCount)
    }

    @Test
    fun testClampFloatingBoundsMultiMonitor() {
        // Monitor 1: Primary [0, 0, 1920, 1080]
        val mon1Usable = com.alananasss.kittytune.core.ScreenRect(0, 40, 1920, 1040)
        val clamped1 = com.alananasss.kittytune.clampFloatingBounds(1200, 800, 200, 100, mon1Usable)
        assertEquals(200, clamped1.x)
        assertEquals(100, clamped1.y)
        assertEquals(1200, clamped1.width)
        assertEquals(800, clamped1.height)

        // Monitor 2: Right side [1920, 0, 1920, 1080]
        val mon2Usable = com.alananasss.kittytune.core.ScreenRect(1920, 40, 1920, 1040)
        val clamped2 = com.alananasss.kittytune.clampFloatingBounds(1200, 800, 2100, 150, mon2Usable)
        assertEquals(2100, clamped2.x)
        assertEquals(150, clamped2.y)
        assertEquals(1200, clamped2.width)
        assertEquals(800, clamped2.height)

        // Monitor 3: Left side (negative coordinates) [-1920, 0, 1920, 1080]
        val mon3Usable = com.alananasss.kittytune.core.ScreenRect(-1920, 0, 1920, 1080)
        val clamped3 = com.alananasss.kittytune.clampFloatingBounds(1200, 800, -1500, 100, mon3Usable)
        assertEquals(-1500, clamped3.x)
        assertEquals(100, clamped3.y)
        assertEquals(1200, clamped3.width)
        assertEquals(800, clamped3.height)

        // Overflow clamping on negative monitor
        val clampedOverflow = com.alananasss.kittytune.clampFloatingBounds(1200, 800, -500, 100, mon3Usable)
        // maxX is 0, so x should be clamped to 0 - 1200 = -1200
        assertEquals(-1200, clampedOverflow.x)
    }

    @Test
    fun testTaskbarList2WrapperConstructsSafely() {
        val dummy = WindowsFullScreen.TaskbarList2(com.sun.jna.Pointer.createConstant(0x1000L))
        assertEquals(0x1000L, com.sun.jna.Pointer.nativeValue(dummy.pointer))
    }
}
