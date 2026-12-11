package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The full player opens as a shape growing from the middle: nothing, then the middle only, then every corner. */
class FullPlayerRevealTest {

    @Test
    fun grows_from_the_middle_to_every_corner() {
        val progress = mutableFloatStateOf(0f)
        val scene = ImageComposeScene(width = 960, height = 540, density = Density(1f)) {
            val shapes = rememberRevealShapes()
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer { shape = shapes.at(progress.value); clip = true }
                        .background(Color.White)
                )
            }
        }
        fun at(p: Float): Image {
            progress.value = p
            return scene.render()
        }
        val dir = File(System.getProperty("e2e.shots") ?: "build/reveal-shots").apply { mkdirs() }
        try {
            for (p in listOf(0f, 0.1f, 0.4f, 0.7f, 1f)) {
                val image = at(p)
                File(dir, "reveal-$p.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                val pixels = org.jetbrains.skia.Bitmap.makeFromImage(image)
                val centre = pixels.getColor(480, 270)
                val corner = pixels.getColor(2, 2)
                val farCorner = pixels.getColor(957, 537)
                when (p) {
                    0f -> assertEquals(BLACK, centre, "nothing shows before it starts")
                    0.4f -> { assertEquals(WHITE, centre, "the middle shows first"); assertEquals(BLACK, corner, "the corners come last") }
                    1f -> { assertEquals(WHITE, corner); assertEquals(WHITE, farCorner, "the whole window once it is open") }
                }
            }
        } finally {
            scene.close()
        }
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
