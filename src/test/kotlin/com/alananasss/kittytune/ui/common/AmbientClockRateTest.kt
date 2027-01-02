package com.alananasss.kittytune.ui.common

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ImageComposeScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Test
import kotlin.test.assertTrue

class AmbientClockRateTest {
    /** How many of 60 frames of the window, drawn as fast as they come, reach what waits on the clock. */
    private fun ticks(followsDisplay: Boolean): Int = runBlocking(Dispatchers.Main) {
        var ticks = 0
        val scene = ImageComposeScene(10, 10) {
            ProvideAmbientClock(followsDisplay) {
                val clock = LocalAmbientClock.current
                LaunchedEffect(clock) { while (true) withAmbientFrameNanos(clock) { ticks++ } }
            }
        }
        try {
            for (i in 1..60) {
                scene.render(i * 6_000_000L).close()
                repeat(5) { yield() }
            }
        } finally {
            scene.close()
        }
        ticks
    }

    @Test
    fun a_page_can_have_every_frame_of_the_display() {
        assertTrue(ticks(followsDisplay = true) >= 57)
        assertTrue(ticks(followsDisplay = false) < 40)
    }
}
