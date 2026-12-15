package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.theme.getDynamicTypography
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Renders a half-sung line with the Sweep animation and the three gap indicators to build/previews. */
class LyricsSweepRenderTest {

    @Test
    fun noteFillsWithPlaybackAndFollowsSeeks() {
        val position = mutableLongStateOf(0L)
        val scene = ImageComposeScene(width = 160, height = 80, density = Density(1f)) {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                InstrumentalGapIndicator(
                    kind = InstrumentalIndicatorStyleKind.NOTE,
                    startMs = 1_000L,
                    endMs = 11_000L,
                    positionProvider = { position.longValue },
                    accentColor = Color.White,
                    contentColor = Color.Gray,
                )
            }
        }
        try {
            var timeNs = 0L
            fun colorsAt(ms: Long): Pair<Int, Int> {
                position.longValue = ms
                timeNs += 16_666_667L
                return scene.render(timeNs).use { image ->
                    Bitmap.makeFromImage(image).use { bitmap ->
                        var litPixels = 0
                        var notePixels = 0
                        for (y in 0 until bitmap.height) {
                            for (x in 0 until bitmap.width) {
                                val brightness = (bitmap.getColor(x, y) shr 16) and 0xFF
                                if (brightness > 60) {
                                    assertTrue(x in 62 until 98, "The fill stays inside the icon's width")
                                    notePixels++
                                }
                                if (brightness > 240) litPixels++
                            }
                        }
                        litPixels to notePixels
                    }
                }
            }

            // The note's life over the gap (see GapEnvelope): nothing before it, an even fill, full just before it
            // leaves, and gone a second before the vocal (tester round, item 4).
            val (_, before) = colorsAt(0L)
            val (during, _) = colorsAt(5_500L)
            val (filled, visibleNote) = colorsAt(9_400L)
            val (_, gone) = colorsAt(10_200L)

            assertEquals(0, before, "Nothing shows before the gap")
            assertTrue(visibleNote > 0, "The note is on screen near the end of the gap")
            assertTrue(during in 1 until filled, "The note is partially lit halfway through the gap")
            assertTrue(filled > visibleNote * 0.8f, "The note is nearly full before it leaves")
            assertEquals(0, gone, "The note is gone a second before the vocal")
            assertEquals(during, colorsAt(5_500L).first)
        } finally {
            scene.close()
        }
    }

    @Test
    fun sweepAndIndicators() {
        assumeTrue("run through headlessTest (isolated profile)", System.getenv("APPDATA")?.contains("test-profile") == true)
        val line = LyricLine(text = "Spend my days locked in a haze", startTime = 0L, endTime = 4_000L)
        val scene = ImageComposeScene(width = 800, height = 520, density = Density(1f)) {
            SoundTuneTheme(
                themeMode = AppThemeMode.DARK, dynamicColor = false, pureBlack = false,
                keyColor = 0xFFFF7A1A.toInt(), colorStyle = "Expressive",
                typography = getDynamicTypography(true, 400, 100f, 0f, 0f, 0f, 14f),
            ) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        val style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 46.sp)
                        LyricLineText(
                            line = line, isActive = true, positionMs = { 2_000f }, wordSync = false, fillEffect = false,
                            activeStyle = style, inactiveStyle = style, activeColor = Color.White,
                            inactiveColor = Color.Gray, unsungColor = Color.Gray, textAlign = TextAlign.Start,
                            sweep = LyricSweepSpec(Color.White, Color.White.copy(alpha = 0.45f), progress = { 0.5f }),
                        )
                        listOf(
                            InstrumentalIndicatorStyle.NOTE_WAVE,
                            InstrumentalIndicatorStyle.CIRCLE,
                            InstrumentalIndicatorStyle.DOTS,
                        ).forEach { style ->
                            InstrumentalLineIndicator(
                                style = style, startMs = 0L, endMs = 10_000L, positionProvider = { 4_000L },
                                textAlign = TextAlign.Start, accentColor = Color.White, contentColor = Color.Gray,
                            )
                        }
                    }
                }
            }
        }
        try {
            val output = File("build/previews/lyrics-sweep-indicators.png").apply { parentFile.mkdirs() }
            // Several frames: the gap indicators fade in over a few hundred milliseconds.
            for (ms in 0L..1_500L step 100L) scene.render(ms * 1_000_000L).close()
            scene.render(2_000_000_000L).use { image ->
                image.encodeToData(EncodedImageFormat.PNG)!!.use { data -> output.writeBytes(data.bytes) }
            }
        } finally {
            scene.close()
        }
    }
}
