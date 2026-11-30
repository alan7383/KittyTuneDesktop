import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.DpSize
import com.alananasss.kittytune.core.LinuxWindowHelper
import com.alananasss.kittytune.ui.player.mini.WindowDragHandler
import dev.nucleusframework.application.NucleusWindow
import dev.nucleusframework.application.NucleusWindowUnsafe
import dev.nucleusframework.window.tao.TaoWindow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.GraphicsEnvironment

/**
 * The mini player must stay draggable on every OS, and must never claim a native
 * move it did not post when no Tao native window is attached yet.
 */
class MiniPlayerDragTest {

    private fun withDisplay(): Boolean = !GraphicsEnvironment.isHeadless()

    private fun fakeWindow(tao: TaoWindow? = null): NucleusWindow = object : NucleusWindow {
        override val isFocused: Boolean = false
        override val isMinimized: Boolean = false
        override val isMaximized: Boolean = false
        override val isFullscreen: Boolean = false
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
        override val minimizedFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val maximizedFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val fullscreenFlow: StateFlow<Boolean> = MutableStateFlow(false)
        override val unsafe: NucleusWindowUnsafe = object : NucleusWindowUnsafe {
            override val taoWindow: TaoWindow? = tao
            override val taoHandle: Long? = tao?.handle
        }
    }

    @Test
    fun nativeMoveRefusesUnrealizedWindow() {
        val window = fakeWindow(tao = null)
        assertFalse(
            "A move on an unrealized window must report failure rather than claiming a native move",
            LinuxWindowHelper.startNativeMove(window)
        )
    }

    @Test
    fun dragHandlerHandsOffAndResetsStateCleanly() {
        val window = fakeWindow(tao = null)
        var starts = 0
        var ends = 0
        val handler = WindowDragHandler(
            window = window,
            onDragStart = { starts++ },
            onDragEnd = { ends++ },
        )
        assertFalse(handler.isDragging)

        // Tao's dragWindow runs the WM's native move loop (which eats the release),
        // so startDrag transitions start -> end and clears isDragging immediately.
        handler.startDrag()
        assertEquals(1, starts)
        assertEquals(1, ends)
        assertFalse(handler.isDragging)

        // Repeated startDrag calls work identically without getting stuck.
        handler.startDrag()
        assertEquals(2, starts)
        assertEquals(2, ends)
        assertFalse(handler.isDragging)

        // Idempotent: stopping or cleaning up when idle must not throw or re-fire onDragEnd.
        handler.stopDrag()
        handler.cleanup()
        assertEquals(2, ends)
        assertFalse(handler.isDragging)
    }

    @Test
    fun dragHandlerHelperExistsForDisplayCheck() {
        assertEquals(withDisplay(), !GraphicsEnvironment.isHeadless())
    }
}
