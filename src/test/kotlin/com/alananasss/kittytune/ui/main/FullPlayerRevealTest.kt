@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.registerSkikoComposeImplementation
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The full player comes in as the "material shape" overview carried to the end: the app (black) is cut down to a shape
 * that shrinks to nothing in the middle while the full player (white) fills in around it.
 */
class FullPlayerRevealTest {

    @Test
    fun app_shrinks_into_a_shape_until_only_the_full_player_is_left() {
        registerSkikoComposeImplementation()
        val progress = mutableFloatStateOf(0f)
        val transition = FullPlayerShapeTransition(Random(7))
        val scene = ImageComposeScene(width = 960, height = 540, density = Density(1f)) {
            val cutout = remember { Path() }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            if (transition.hasCutout(progress.value)) {
                                transition.cutout(size, progress.value, cutout)
                                drawPath(cutout, Color.Black, blendMode = BlendMode.DstOut)
                            }
                        }
                        .background(Color.Red)
                ) {
                    Box(
                        Modifier.fillMaxSize()
                            .graphicsLayer { alpha = transition.playerAlpha(progress.value) }
                            .background(Color.White)
                    )
                }
            }
        }
        fun at(p: Float): Image {
            progress.value = p
            return scene.render()
        }
        val dir = File(System.getProperty("e2e.shots") ?: "build/reveal-shots").apply { mkdirs() }
        try {
            for (p in listOf(0f, 0.3f, 0.6f, 0.9f, 1f)) {
                val image = at(p)
                File(dir, "reveal-$p.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                val pixels = org.jetbrains.skia.Bitmap.makeFromImage(image)
                val centre = pixels.getColor(480, 270)
                val corner = pixels.getColor(2, 2)
                val farCorner = pixels.getColor(957, 537)
                when (p) {
                    0f -> { assertEquals(BLACK, centre); assertEquals(BLACK, corner, "the app shows everywhere at first") }
                    0.3f -> {
                        assertEquals(BLACK, centre, "the app is still there, inside the shape")
                        assertEquals(RED, corner, "the theme's colour fills in around it, solid")
                    }
                    0.6f -> assertEquals(BLACK, centre)
                    1f -> {
                        assertEquals(WHITE, centre, "the shape has closed completely")
                        assertEquals(WHITE, corner)
                        assertEquals(WHITE, farCorner)
                    }
                }
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun adaptive_backdrop_reaches_the_selected_color_as_the_player_starts_fading_in() {
        val transition = FullPlayerShapeTransition(Random(7))
        assertEquals(Color.Red, transition.backdropColor(Color.Red, null, 0.6f))
        for (target in listOf(Color.Blue, Color.Black)) {
            assertEquals(Color.Red, transition.backdropColor(Color.Red, target, 0f))
            val middle = transition.backdropColor(Color.Red, target, 0.3f)
            assertNotEquals(Color.Red, middle)
            assertNotEquals(target, middle)
            assertEquals(1f, middle.alpha)
            assertEquals(0f, transition.playerAlpha(0.6f))
            assertEquals(target, transition.backdropColor(Color.Red, target, 0.6f))
            assertEquals(target, transition.backdropColor(Color.Red, target, 0.9f))
        }
    }

    @Test
    fun curves_end_where_they_should() {
        assertEquals(1f, FullPlayerShapeTransition.EnterEasing.transform(1f))
        assertEquals(0f, FullPlayerShapeTransition.EnterEasing.transform(0f), 1e-4f)
        // The way in never goes past 1: the shape cannot be smaller than nothing.
        for (i in 0..100) assertTrue(FullPlayerShapeTransition.EnterEasing.transform(i / 100f) <= 1f)
        // Both ways run the cut curve, so the shape is moving for the whole duration.
        assertEquals(1f, FullPlayerShapeTransition.ExitEasing.transform(1f))
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val RED = 0xFFFF0000.toInt()
    }
}
