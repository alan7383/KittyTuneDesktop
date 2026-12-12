package com.alananasss.kittytune.ui.player.mini

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.MiniPlayerControlsSide
import com.alananasss.kittytune.data.local.MiniPlayerTextAlign
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO

class MiniPlayerAppearanceTest {
    @Test
    fun `artwork and progress options preserve the existing cover and progress preferences`() {
        val saved = Prefs.flow.value
        try {
            val prefs = PlayerPreferences()
            prefs.setMiniPlayerShowCover(false)
            prefs.setMiniPlayerShowProgress(false)
            prefs.setMiniPlayerCoverAsBackground(true)
            prefs.setMiniPlayerProgressFill(true)

            assertFalse(prefs.getMiniPlayerShowCover())
            assertFalse(prefs.getMiniPlayerShowProgress())
            assertTrue(prefs.getMiniPlayerCoverAsBackground())
            assertTrue(prefs.getMiniPlayerProgressFill())

            prefs.setMiniPlayerCoverAsBackground(false)
            assertTrue(prefs.getMiniPlayerProgressFill())
        } finally {
            Prefs.restore(saved)
        }
    }

    @Test
    fun `fill follows playback and can be combined with the artwork background`() {
        val fill = mutableStateOf(true)
        val backdrop = mutableStateOf(false)
        val progress = mutableFloatStateOf(0.5f)
        val artwork = File.createTempFile("kittytune-mini-player", ".png")
        val cover = BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB)
        val graphics = cover.createGraphics()
        try {
            graphics.color = java.awt.Color(95, 140, 212)
            graphics.fillRect(0, 0, cover.width, cover.height)
            ImageIO.write(cover, "png", artwork)
        } finally {
            graphics.dispose()
        }

        // The app's loader: the default one cannot read the address of a local file.
        @OptIn(coil3.annotation.DelicateCoilApi::class)
        coil3.SingletonImageLoader.setUnsafe(com.alananasss.kittytune.ui.ImageLoaderFactory.create())

        val scene = ImageComposeScene(width = 320, height = 72) {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF181820))) {
                    MiniPlayerAppearance(
                        artwork = artwork.toURI().toString(),
                        coverAsBackground = backdrop.value,
                        progressFill = fill.value,
                        progress = { progress.floatValue },
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Mini player", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        var timestamp = 0L
        fun frame(): Pair<BufferedImage, ByteArray> {
            repeat(4) {
                timestamp += 16_000_000L
                scene.render(timestamp).close()
            }
            val bytes = scene.render(timestamp).use { image ->
                image.encodeToData(EncodedImageFormat.PNG)!!.use { it.bytes }
            }
            return ImageIO.read(ByteArrayInputStream(bytes)) to bytes
        }

        try {
            val half = frame().first
            assertNotEquals(half.getRGB(60, 12), half.getRGB(220, 12))

            progress.floatValue = 0f
            val zero = frame().first
            assertEquals(zero.getRGB(60, 12), zero.getRGB(220, 12))

            backdrop.value = true
            progress.floatValue = 0.5f
            fun hasBlueCover(image: BufferedImage): Boolean {
                val pixel = java.awt.Color(image.getRGB(220, 12))
                return pixel.blue - pixel.red > 20
            }
            var combinedFrame = frame()
            val deadline = System.nanoTime() + 2_000_000_000L
            while (!hasBlueCover(combinedFrame.first) && System.nanoTime() < deadline) {
                Thread.sleep(10)
                combinedFrame = frame()
            }
            val (combined, preview) = combinedFrame
            assertTrue("The supplied cover must be visible through the scrim", hasBlueCover(combined))
            assertNotEquals(combined.getRGB(60, 12), combined.getRGB(220, 12))

            fill.value = false
            val backdropOnly = frame().first
            assertNotEquals(combined.getRGB(60, 12), backdropOnly.getRGB(60, 12))
            assertEquals(combined.getRGB(220, 12), backdropOnly.getRGB(220, 12))

            File("build/previews/desktop-mini-player-appearance.png").apply {
                parentFile.mkdirs()
                writeBytes(preview)
            }
        } finally {
            scene.close()
            artwork.delete()
        }
    }

    @Test
    fun `bar layout places text and controls for left, center with either side, and right`() {
        val align = mutableStateOf(MiniPlayerTextAlign.START)
        val controlsSide = mutableStateOf(MiniPlayerControlsSide.END)
        val showControls = mutableStateOf(true)
        var coverX = -1f
        var controlsX = -1f
        var textX = -1f
        var textW = -1

        val scene = ImageComposeScene(width = 500, height = 72, density = Density(1f)) {
            val plan = resolveMiniPlayerLayoutPlan(align.value, controlsSide.value)
            val cover: @Composable () -> Unit = {
                Box(Modifier.size(40.dp).onGloballyPositioned { coverX = it.positionInRoot().x })
            }
            val controls: @Composable () -> Unit = {
                if (showControls.value) {
                    Box(Modifier.size(120.dp, 32.dp).onGloballyPositioned { controlsX = it.positionInRoot().x })
                }
            }
            MiniPlayerBarLayout(
                textAlign = align.value,
                spacing = 12.dp,
                modifier = Modifier.fillMaxSize(),
                startSlot = if (plan.controlsAtStart) controls else cover,
                endSlot = if (plan.controlsAtStart) cover else controls,
            ) {
                Box(
                    Modifier
                        .size(100.dp, 24.dp)
                        .onGloballyPositioned {
                            textX = it.positionInRoot().x
                            textW = it.size.width
                        }
                )
            }
        }

        var t = 0L
        fun render() {
            repeat(2) {
                t += 16_000_000L
                scene.render(t).close()
            }
        }

        try {
            // Left: cover on left (0), text after cover+gap (52), controls on right (380).
            render()
            assertEquals(0f, coverX, 0.5f)
            assertEquals(52f, textX, 0.5f)
            assertEquals(380f, controlsX, 0.5f)
            assertEquals(100, textW)

            // Right: controls on left (0), cover on right (460), text flush left of cover-gap (460 - 12 - 100 = 348).
            align.value = MiniPlayerTextAlign.END
            render()
            assertEquals(0f, controlsX, 0.5f)
            assertEquals(348f, textX, 0.5f)
            assertEquals(460f, coverX, 0.5f)

            // Center + controls on right: cover on left (0), controls on right (380), text truly centered ((500 - 100) / 2 = 200).
            align.value = MiniPlayerTextAlign.CENTER
            controlsSide.value = MiniPlayerControlsSide.END
            render()
            assertEquals(0f, coverX, 0.5f)
            assertEquals(200f, textX, 0.5f)
            assertEquals(380f, controlsX, 0.5f)

            // Hiding controls on hover-out keeps centered text rock-steady at 200.
            showControls.value = false
            render()
            assertEquals(200f, textX, 0.5f)

            // Center + controls on left: controls on left (0), cover on right (460), text still truly centered at 200.
            showControls.value = true
            controlsSide.value = MiniPlayerControlsSide.START
            render()
            assertEquals(0f, controlsX, 0.5f)
            assertEquals(200f, textX, 0.5f)
            assertEquals(460f, coverX, 0.5f)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `mini lyric display fills a line-timed lyric when enabled and draws static when disabled`() {
        val fillEnabled = mutableStateOf(true)
        val position = mutableFloatStateOf(2_000f)
        val line = LyricLine(text = "Hello world from KittyTune", startTime = 0L, endTime = 4_000L)
        val scheme = darkColorScheme(
            primary = Color(0xFFFF3030),
            onSurface = Color(0xFFFFFFFF),
            onSurfaceVariant = Color(0xFF909090),
        )

        val scene = ImageComposeScene(width = 360, height = 48, density = Density(1f)) {
            MaterialTheme(colorScheme = scheme) {
                Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                    MiniLyricDisplay(
                        line = line,
                        positionMs = { position.floatValue },
                        fillAnimation = fillEnabled.value,
                        sweepEnabled = false,
                        maxChunkChars = 60,
                    )
                }
            }
        }

        var t = 0L
        fun countRedPixels(): Pair<Int, Int> {
            repeat(2) {
                t += 16_000_000L
                scene.render(t).close()
            }
            t += 16_000_000L
            return scene.render(t).use { image ->
                Bitmap.makeFromImage(image).use { bmp ->
                    var leftRed = 0
                    var rightRed = 0
                    val mid = bmp.width / 2
                    for (y in 0 until bmp.height) {
                        for (x in 0 until bmp.width) {
                            val argb = bmp.getColor(x, y)
                            val r = (argb shr 16) and 0xFF
                            val g = (argb shr 8) and 0xFF
                            val b = argb and 0xFF
                            if (r - g > 60 && r - b > 60) {
                                if (x < mid) leftRed++ else rightRed++
                            }
                        }
                    }
                    leftRed to rightRed
                }
            }
        }

        try {
            // Halfway through the line: left half is filled with primary red, right half is not yet filled.
            val (halfLeft, halfRight) = countRedPixels()
            assertTrue("Left half should have primary-filled pixels at midpoint (got $halfLeft)", halfLeft > 20)
            assertTrue("Left half ($halfLeft) should have far more filled pixels than right half ($halfRight)", halfLeft > halfRight * 3)

            // End of the line: both halves are filled.
            position.floatValue = 4_000f
            val (endLeft, endRight) = countRedPixels()
            assertTrue("Both halves should be filled at line end (left=$endLeft, right=$endRight)", endLeft > 20 && endRight > 20)

            // Fill animation disabled: after the smooth colour settle, draws static onSurface white text with zero primary fill pixels.
            fillEnabled.value = false
            position.floatValue = 2_000f
            repeat(35) {
                t += 16_000_000L
                scene.render(t).close()
            }
            val (offLeft, offRight) = countRedPixels()
            assertEquals(0, offLeft)
            assertEquals(0, offRight)
        } finally {
            scene.close()
        }
    }
}
