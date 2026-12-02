import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.DpSize
import com.alananasss.kittytune.core.ScreenGeometry
import com.alananasss.kittytune.core.ScreenRect
import com.alananasss.kittytune.core.WindowShownRegistry
import com.alananasss.kittytune.core.boundsDp
import com.alananasss.kittytune.core.hwnd
import com.alananasss.kittytune.core.isShowingOnScreen
import dev.nucleusframework.application.NucleusWindow
import dev.nucleusframework.application.NucleusWindowBounds
import dev.nucleusframework.application.NucleusWindowUnsafe
import dev.nucleusframework.window.tao.TaoWindow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Verifies Nucleus floating window helpers (`WindowShownRegistry`, `ScreenGeometry`, `boundsDp`,
 * `isShowingOnScreen`, `hwnd`) without touching the AWT toolkit.
 */
class FloatingComposeWindowTest {

    private fun fakeWindow(
        minimized: Boolean = false,
        bounds: NucleusWindowBounds? = null,
    ): NucleusWindow = object : NucleusWindow {
        override val isFocused: Boolean = false
        override val isMinimized: Boolean = minimized
        override val isMaximized: Boolean = false
        override val isFullscreen: Boolean = false
        override fun boundsOnScreen(): NucleusWindowBounds? = bounds
        override fun show() {}
        override fun hide() {}
        override fun toFront() {}
        override fun requestFocus() {}
        override fun setMinimized(minimized: Boolean) {}
        override fun setMaximized(maximized: Boolean) {}
        override fun setFullscreen(fullscreen: Boolean) {}
        override fun setAlwaysOnTop(alwaysOnTop: Boolean) {}
        override fun setMinimumSize(size: DpSize?) {}
        override fun setIcon(painter: Painter?) {}
        override fun close() {}
        override val focusFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val minimizedFlow: StateFlow<Boolean> = MutableStateFlow(minimized)
        override val maximizedFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val fullscreenFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val unsafe: NucleusWindowUnsafe = object : NucleusWindowUnsafe {
            override val taoWindow: TaoWindow? = null
            override val taoHandle: Long? = null
        }
    }

    @Test
    fun `WindowShownRegistry tracks shown state per NucleusWindow`() {
        val window = fakeWindow(minimized = false)
        assertTrue(WindowShownRegistry.isShown(window))
        assertTrue(window.isShowingOnScreen())

        WindowShownRegistry.set(window, false)
        assertFalse(WindowShownRegistry.isShown(window))
        assertFalse(window.isShowingOnScreen())

        WindowShownRegistry.set(window, true)
        assertTrue(WindowShownRegistry.isShown(window))
        assertTrue(window.isShowingOnScreen())
    }

    @Test
    fun `minimized window never reports showing on screen`() {
        val window = fakeWindow(minimized = true)
        WindowShownRegistry.set(window, true)
        assertFalse(window.isShowingOnScreen())
    }

    @Test
    fun `unrealized NucleusWindow reports null hwnd and maps boundsDp`() {
        val withoutBounds = fakeWindow(bounds = null)
        assertNull(withoutBounds.hwnd())
        assertNull(withoutBounds.boundsDp())

        val withBounds = fakeWindow(bounds = NucleusWindowBounds(12f, 24f, 400f, 120f))
        val rect = withBounds.boundsDp()
        assertEquals(com.alananasss.kittytune.core.ScreenRect(12, 24, 400, 120), rect)
    }

    @Test
    fun `ScreenRect contains and ScreenGeometry usable bounds are well-formed`() {
        val rect = ScreenRect(10, 20, 100, 50)
        assertTrue(rect.contains(10, 20))
        assertTrue(rect.contains(109, 69))
        assertFalse(rect.contains(110, 20))
        assertFalse(rect.contains(10, 70))

        val usable = ScreenGeometry.usableAt()
        assertTrue(usable.width > 0)
        assertTrue(usable.height > 0)
        assertTrue(ScreenGeometry.scaleAt() >= 1f)
    }
}
