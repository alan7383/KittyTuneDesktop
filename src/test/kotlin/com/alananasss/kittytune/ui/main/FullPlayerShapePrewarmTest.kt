@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import java.util.concurrent.FutureTask
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Before its transition starts, the full player is drawn once behind the shape at progress 0 to get it ready. That
 * only stays unseen if the shape at 0 covers the whole window, every corner included, whatever shape and window.
 */
class FullPlayerShapePrewarmTest {

    @Test
    fun prewarm_runs_off_the_ui_thread_and_the_shape_at_0_hides_the_whole_window() {
        registerSkikoComposeImplementation()
        val warmup = FutureTask { FullPlayerShapeTransition.prewarm() }
        Thread(warmup).start()
        warmup.get()

        val path = Path()
        for (seed in 0 until 60) {
            val transition = FullPlayerShapeTransition(Random(seed))
            for (size in listOf(Size(1280f, 720f), Size(3840f, 2160f), Size(900f, 1600f))) {
                transition.cutout(size, 0f, path)
                val skia = path.asSkiaPath()
                for ((x, y) in listOf(0f to 0f, size.width to 0f, 0f to size.height, size.width to size.height)) {
                    assertTrue(skia.contains(x, y), "seed $seed, $size: corner ($x, $y) shows the player")
                }
            }
        }
    }
}
