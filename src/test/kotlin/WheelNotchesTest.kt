import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.alananasss.kittytune.core.AwtFreeScroll
import com.alananasss.kittytune.core.WaylandWheelEcho
import com.alananasss.kittytune.ui.main.WheelNotches
import com.alananasss.kittytune.ui.main.WheelSeek
import com.alananasss.kittytune.ui.main.pageWheel
import com.alananasss.kittytune.ui.main.seekWheel
import com.alananasss.kittytune.ui.main.turn
import com.alananasss.kittytune.ui.main.volumeWheel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import org.junit.After
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A notch of the wheel is one step, whatever the scroll speed set in the system. */
class WheelNotchesTest {

    /** One notch under KDE: 1.5 at the normal speed, times the factor of the slider; 0.7 is the least KWin sends. */
    private val kdeNotches = listOf(0.7f, 1.1f, 1.5f, 2.25f, 3f, 7.5f, 30f)

    private object FrameClock : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            delay(8)
            return onFrame(System.nanoTime())
        }
    }

    @After
    fun noLinesLeft() {
        AwtFreeScroll.linesPerNotch = 1f
    }

    private class Scene(content: @Composable () -> Unit) : AutoCloseable {
        private val scene = ImageComposeScene(300, 600, Density(1f)) { content() }
        private var now = 0L

        init {
            frames(3)
        }

        fun frames(count: Int) = repeat(count) { now += 16; scene.render(now * 1_000_000L) }

        /** [delta] as the system sends it; the native build multiplies it by the lines of a notch. */
        fun wheel(delta: Float) {
            scene.sendPointerEvent(
                PointerEventType.Scroll, Offset(150f, 300f), Offset(0f, delta * AwtFreeScroll.linesPerNotch), timeMillis = now,
            )
        }

        override fun close() = scene.close()
    }

    private fun volumeAfter(start: Float, vararg deltas: Float, gapFrames: Int = 20): Float {
        var volume = start
        Scene { Box(Modifier.fillMaxSize().volumeWheel({ volume }) { volume = it }) }.use { scene ->
            deltas.forEach { scene.wheel(it); scene.frames(gapFrames) }
        }
        return volume
    }

    @Test
    fun `a notch is five percent of volume at every scroll speed, in both builds`() {
        for (lines in listOf(1f, 3f)) {
            AwtFreeScroll.linesPerNotch = lines
            for (notch in kdeNotches) {
                assertEquals(0.45f, volumeAfter(0.5f, notch), 0.001f, "down, $notch x $lines")
                assertEquals(0.55f, volumeAfter(0.5f, -notch), 0.001f, "up, $notch x $lines")
                assertEquals(0.35f, volumeAfter(0.5f, notch, notch, notch), 0.001f, "three, $notch x $lines")
            }
        }
    }

    @Test
    fun `a fast spin counts every notch`() {
        for (notch in kdeNotches) assertEquals(0.3f, volumeAfter(0.5f, *FloatArray(4) { notch }, gapFrames = 1), 0.001f, "$notch")
    }

    @Test
    fun `a slow notch on its own, as macOS sends it, is a notch too`() {
        assertEquals(0.4f, volumeAfter(0.5f, 0.1f, 0.1f), 0.001f)
    }

    @Test
    fun `a light touch on a touchpad is a step or two, not one per event`() {
        val after = volumeAfter(0.5f, *FloatArray(15) { 0.1f }, gapFrames = 1)
        assertTrue(after in 0.399f..0.451f, "fifteen small events went from 50% to $after")
    }

    @Test
    fun `a quick swipe is not a notch per event`() {
        val wheel = WheelNotches(notchDelta = 1.5f)
        val swipe = listOf(0.8f, 1.2f, 1.9f, 2.4f, 2f, 1.3f, 0.6f, 0.2f)
        val steps = swipe.withIndex().sumOf { (i, delta) -> wheel.steps(delta, 1_000L + i * 8) }
        assertTrue(steps in 5..8, "10.4 is about seven notches, got $steps")
    }

    @Test
    fun `small deltas add up, and turning round starts again`() {
        val wheel = WheelNotches(notchDelta = 1f)
        assertEquals(1, wheel.steps(0.125f, 0L), "the first is felt at once")
        assertEquals(0, (1..7).sumOf { wheel.steps(0.125f, it * 10L) })
        assertEquals(1, wheel.steps(0.125f, 80L))
        assertEquals(0, (9..12).sumOf { wheel.steps(0.125f, it * 10L) })
        assertEquals(0, (13..19).sumOf { wheel.steps(-0.125f, it * 10L) })
        assertEquals(-1, wheel.steps(-0.125f, 200L))
    }

    @Test
    fun `a notch over the seek bar is the step that was chosen`() {
        for (lines in listOf(1f, 3f)) for (notch in kdeNotches) {
            AwtFreeScroll.linesPerNotch = lines
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + FrameClock)
            val moves = CopyOnWriteArrayList<Long>()
            // Seeking itself is WheelSeekTest's; here only how far a notch aims.
            val wheel = WheelSeek(scope, { 60_000L }, { 60_000L }, { 240_000L }, { 5f }, { moves += it })
            Scene { Box(Modifier.fillMaxSize().seekWheel(wheel)) }.use { scene ->
                scene.wheel(-notch)
                Thread.sleep(260)
            }
            scope.cancel()
            assertEquals(listOf(65_000L), moves.toList(), "$notch x $lines")
        }
    }

    private fun pagesAfter(start: Int, vararg deltas: Float, gapFrames: Int = 60): Int {
        lateinit var pager: PagerState
        Scene {
            pager = rememberPagerState(start) { 20 }
            val scope = rememberCoroutineScope()
            VerticalPager(pager, Modifier.fillMaxSize().pageWheel(remember { { pages: Int -> pager.turn(pages, scope) } })) {
                Box(Modifier.fillMaxSize())
            }
        }.use { scene ->
            deltas.forEach { scene.wheel(it); scene.frames(gapFrames) }
            scene.frames(90)
        }
        return pager.settledPage
    }

    @Test
    fun `a notch turns one page at every scroll speed`() {
        for (lines in listOf(1f, 3f)) for (notch in kdeNotches) {
            AwtFreeScroll.linesPerNotch = lines
            assertEquals(6, pagesAfter(5, notch), "down, $notch x $lines")
            assertEquals(4, pagesAfter(5, -notch), "up, $notch x $lines")
            assertEquals(7, pagesAfter(5, notch, notch), "two, $notch x $lines")
        }
    }

    @Test
    fun `a notch during the slide goes one page further`() {
        assertEquals(8, pagesAfter(5, 1.5f, 1.5f, 1.5f, gapFrames = 3))
        assertEquals(5, pagesAfter(5, 1.5f, -1.5f, gapFrames = 3))
    }

    @Test
    fun `a touchpad still drags the pages`() {
        val after = pagesAfter(5, *FloatArray(40) { 0.6f }, gapFrames = 1)
        assertTrue(after > 5, "the pager follows the fingers, got $after")
        assertEquals(5, pagesAfter(5, 0.2f, 0.2f, gapFrames = 1), "and a light touch settles back")
    }

    @Test
    fun `the two events GTK makes of a notch are one notch`() {
        for (notch in kdeNotches + 1f) {
            val wheel = WheelNotches(notchDelta = 1.5f)
            val steps = (0 until 4).sumOf { wheel.steps(1f, it * 30L) + wheel.steps(notch, it * 30L + 2) }
            assertEquals(4, steps, "$notch")
        }
    }

    @Test
    fun `pages move by the speed of the system, and as far as before at the normal one`() {
        for (notch in kdeNotches + 1f) for (sign in listOf(1f, -1f)) {
            val echoes = WaylandWheelEcho()
            repeat(3) {
                assertEquals(0f, echoes.gain(0f, sign, it * 30L), "the bare direction is dropped")
                assertEquals(notch * sign * 2.5f / 1.5f, notch * sign * echoes.gain(0f, notch * sign, it * 30L + 2), 0.001f)
            }
        }
    }

    @Test
    fun `a touchpad keeps its own delta`() {
        val echoes = WaylandWheelEcho()
        listOf(0.3f, 0.9f, 1.4f, 2f, 0.4f).forEachIndexed { i, dy -> assertEquals(1f, echoes.gain(0.1f, dy, i * 8L)) }
    }
}
