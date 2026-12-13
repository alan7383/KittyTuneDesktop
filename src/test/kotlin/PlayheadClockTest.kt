import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import com.alananasss.kittytune.core.LocalWindowSeen
import com.alananasss.kittytune.data.PlaybackTrackKey
import com.alananasss.kittytune.media.CrossfadePlayback
import com.alananasss.kittytune.ui.player.slider.PlayheadClock
import com.alananasss.kittytune.ui.player.slider.rememberMixTransition
import com.alananasss.kittytune.ui.player.slider.rememberSmoothPlayhead
import com.alananasss.kittytune.ui.player.slider.rememberSliderWavePhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayheadClockTest {
    private val frameNanos = 16_000_000L

    @Test
    fun `slider wave resumes from its last visible phase`() {
        var seen by mutableStateOf(true)
        var phase = 0f
        val scene = ImageComposeScene(width = 1, height = 1) {
            CompositionLocalProvider(LocalWindowSeen provides seen) {
                phase = rememberSliderWavePhase(true, speedPx = 50f, wavelengthPx = 80f).floatValue
            }
        }
        try {
            repeat(5) { scene.render(it * frameNanos).close() }
            assertTrue(phase > 0f)

            seen = false
            scene.render(5 * frameNanos).close()
            val before = phase
            scene.render(2_000_000_000L).close()
            assertEquals(before, phase)

            seen = true
            val restored = 3_000_000_000L
            scene.render(restored).close()
            assertEquals(before, phase)
            scene.render(restored + frameNanos).close()
            assertEquals(before, phase)
            scene.render(restored + 2 * frameNanos).close()
            scene.render(restored + 3 * frameNanos).close()
            assertTrue(phase > before)
            assertTrue(phase - before <= 1.601f)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `restoring during a mix skips the old track glide`() {
        val outgoing = PlaybackTrackKey("local", "outgoing")
        val incoming = PlaybackTrackKey("local", "incoming")
        val fade = MutableStateFlow<CrossfadePlayback?>(null)
        var seen by mutableStateOf(true)
        var track by mutableStateOf(outgoing)
        var reported by mutableStateOf(0.9f)
        var displayed = 0f
        val scene = ImageComposeScene(width = 1, height = 1) {
            CompositionLocalProvider(LocalWindowSeen provides seen) {
                val mix = rememberMixTransition(isLocal = true, liveMix = fade)
                val shown = mix.shownFraction(reported, track)
                SideEffect { displayed = shown }
            }
        }
        try {
            scene.render(0L).close()
            assertEquals(0.9f, displayed)
            seen = false
            scene.render(frameNanos).close()

            fade.value = CrossfadePlayback(1L, incoming, progress = 0.3f)
            track = incoming
            reported = 0.1f
            seen = true
            scene.render(2 * frameNanos).close()
            assertEquals(0.1f, displayed)
            reported = 0.11f
            scene.render(3 * frameNanos).close()
            assertEquals(0.11f, displayed)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `restoring the window immediately shows the latest position`() {
        var seen by mutableStateOf(true)
        var reported by mutableLongStateOf(10_000L)
        var displayed = 0L
        val scene = ImageComposeScene(width = 1, height = 1) {
            CompositionLocalProvider(LocalWindowSeen provides seen) {
                val shown = rememberSmoothPlayhead({ reported }, true, false, "track", 0L)
                SideEffect { displayed = shown }
            }
        }
        try {
            scene.render(0L).close()
            assertEquals(10_000L, displayed)

            seen = false
            scene.render(frameNanos).close()
            reported = 60_000L
            scene.render(2 * frameNanos).close()
            assertEquals(60_000L, displayed)

            seen = true
            reported = 61_000L
            scene.render(3 * frameNanos).close()
            assertEquals(61_000L, displayed)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `a click shows its committed position in the first frame`() {
        var reported by mutableLongStateOf(10_000L)
        var revision by mutableLongStateOf(0L)
        var displayed = 0L
        val scene = ImageComposeScene(width = 1, height = 1) {
            val shown = rememberSmoothPlayhead(
                reportedMs = { reported },
                isRunning = false,
                followsInput = false,
                trackKey = "track",
                seekRevision = revision,
            )
            SideEffect { displayed = shown }
        }
        try {
            scene.render(0L).close()
            assertEquals(10_000L, displayed)

            Snapshot.withMutableSnapshot {
                reported = 80_000L
                revision++
            }
            // Deliver invalidations before rendering; do not race the global snapshot observer.
            Snapshot.sendApplyNotifications()
            scene.render(frameNanos).close()
            assertEquals(80_000L, displayed)

            Snapshot.withMutableSnapshot {
                reported = 50_000L
                revision++
                reported = 25_000L
                revision++
            }
            Snapshot.sendApplyNotifications()
            scene.render(2 * frameNanos).close()
            assertEquals(25_000L, displayed)
            scene.render(3 * frameNanos).close()
            assertEquals(25_000L, displayed)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `rapid seeks hold the latest target while the decoder catches up`() {
        var reported by mutableLongStateOf(10_000L)
        var revision by mutableLongStateOf(0L)
        var seeking by mutableStateOf(false)
        var displayed = 0L
        val scene = ImageComposeScene(width = 1, height = 1) {
            val shown = rememberSmoothPlayhead({ reported }, true, seeking, "track", revision)
            SideEffect { displayed = shown }
        }
        try {
            val start = System.nanoTime()
            scene.render(start).close()
            seeking = true
            reported = 15_000L
            revision++
            scene.render(start + frameNanos).close()
            assertEquals(15_000L, displayed)

            reported = 20_000L
            revision++
            repeat(25) { frame ->
                scene.render(start + (frame + 2) * frameNanos).close()
                assertEquals(20_000L, displayed)
            }

            seeking = false
            reported = 20_032L
            scene.render(start + 30 * frameNanos).close()
            assertEquals(20_032L, displayed)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `moves every frame between reports and never steps back`() {
        val clock = PlayheadClock()
        var now = 0L
        clock.step(0L, "a", direct = false, running = true, now = now)
        var reported = 0L
        var last = 0L
        repeat(300) { frame ->
            now += frameNanos
            if (frame % 15 == 14) reported += 240L // a report every 240 ms, in engine-sized steps
            val shown = clock.step(reported, "a", direct = false, running = true, now = now)
            assertTrue(shown >= last, "frame $frame went back from $last to $shown")
            last = shown
        }
        assertTrue(kotlin.math.abs(last - now / 1_000_000) < 300, "drifted to $last at ${now / 1_000_000} ms")
    }

    @Test
    fun `a delayed report does not pull the running playhead backwards`() {
        val clock = PlayheadClock()
        val start = 1_000_000_000L
        clock.step(40_000L, "a", direct = false, running = true, now = start)
        var before = 40_000L
        repeat(20) { frame ->
            before = clock.step(40_000L, "a", direct = false, running = true, now = start + (frame + 1) * frameNanos)
        }
        val next = clock.step(40_025L, "a", direct = false, running = true, now = start + 21 * frameNanos)
        assertTrue(next >= before, "a late frame moved the playhead from $before to $next")
    }

    @Test
    fun `a seek slides instead of jumping`() {
        val clock = PlayheadClock()
        var now = 0L
        clock.step(10_000L, "a", direct = false, running = false, now = now)
        now += frameNanos
        val first = clock.step(60_000L, "a", direct = false, running = false, now = now)
        assertTrue(first in 10_000L until 60_000L, "jumped straight to $first")
        repeat(30) { now += frameNanos; clock.step(60_000L, "a", direct = false, running = false, now = now) }
        assertEquals(60_000L, clock.step(60_000L, "a", direct = false, running = false, now = now + frameNanos))
    }

    @Test
    fun `a new track starts at its own position`() {
        val clock = PlayheadClock()
        clock.step(170_000L, "a", direct = false, running = true, now = 0L)
        assertEquals(0L, clock.step(0L, "b", direct = false, running = true, now = frameNanos))
    }
}
