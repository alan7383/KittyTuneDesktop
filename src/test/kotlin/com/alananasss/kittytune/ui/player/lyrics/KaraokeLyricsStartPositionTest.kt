package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.ui.main.PanelLyricsStyle
import com.alananasss.kittytune.ui.player.lyrics.accompanist.KaraokeLyricsView
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import org.jetbrains.skia.Bitmap
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KaraokeLyricsStartPositionTest {

    private fun sampleLyrics(): SyncedLyrics {
        val lines = (0 until 14).map { index ->
            SyncedLine(
                content = "Line $index sample lyrics text",
                translation = null,
                start = 1_000 + index * 2_000,
                end = 2_800 + index * 2_000,
            )
        }
        return SyncedLyrics(lines)
    }

    private fun firstVisibleTextRow(bitmap: Bitmap): Int? {
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val color = bitmap.getColor(x, y)
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                if (maxOf(r, g, b) > 10) return y
            }
        }
        return null
    }

    private fun maxBrightness(bitmap: Bitmap): Int {
        var best = 0
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val color = bitmap.getColor(x, y)
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF
                best = maxOf(best, r, g, b)
            }
        }
        return best
    }

    private fun renderLayout(
        startsAtTop: Boolean,
        positionMs: Int = 0,
        followLaterMs: Int? = null,
    ): Triple<Int, Int, Int> {
        val lyrics = sampleLyrics()
        val position = mutableIntStateOf(positionMs)
        var capturedListState: androidx.compose.foundation.lazy.LazyListState? = null
        val scene = ImageComposeScene(width = 400, height = 500, density = Density(1f)) {
            val listState = rememberLazyListState()
            capturedListState = listState
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                KaraokeLyricsView(
                    listState = listState,
                    lyrics = lyrics,
                    currentPosition = { position.intValue },
                    onLineClicked = {},
                    onLinePressed = {},
                    modifier = Modifier.fillMaxSize(),
                    normalLineTextStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    textColor = Color.White,
                    offset = 180.dp,
                    startsAtTop = startsAtTop,
                    keepAliveZone = 72.dp,
                )
            }
        }
        try {
            var timeNs = 0L
            repeat(30) {
                timeNs += 16_666_667L
                scene.render(timeNs).close()
            }
            if (followLaterMs != null) {
                position.intValue = followLaterMs
                repeat(45) {
                    timeNs += 16_666_667L
                    scene.render(timeNs).close()
                }
            }
            timeNs += 16_666_667L
            val state = capturedListState!!
            return scene.render(timeNs).use { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    val maxBright = maxBrightness(bitmap)
                    val firstRow = firstVisibleTextRow(bitmap)
                        ?: error("Expected lyrics text pixels to render for startsAtTop=$startsAtTop (maxBright=$maxBright)")
                    Triple(firstRow, maxBright, state.firstVisibleItemIndex * 10_000 + state.firstVisibleItemScrollOffset)
                }
            }
        } finally {
            scene.close()
        }
    }

    @Test
    fun sidebarStartsAtTopWithoutEmptyHalfPaneAndNoTopFadeOnFirstLine() {
        val (topAlignedY, topMaxBright, _) = renderLayout(startsAtTop = true)
        val (centeredOffsetY, _, _) = renderLayout(startsAtTop = false)

        assertTrue(
            topAlignedY in 6..40,
            "With startsAtTop=true, first line should start near the top (actual y=$topAlignedY)"
        )
        assertTrue(
            topMaxBright > 40,
            "First line should not be dimmed out by top edge fade at scroll 0 (maxBright=$topMaxBright)"
        )
        assertTrue(
            centeredOffsetY >= 150,
            "With startsAtTop=false, first line starts near viewport offset (actual y=$centeredOffsetY)"
        )
        assertTrue(
            centeredOffsetY - topAlignedY >= 120,
            "startsAtTop=true should eliminate empty top gap (top=$topAlignedY vs centered=$centeredOffsetY)"
        )
    }

    @Test
    fun sidebarAutoScrollsOncePlaybackReachesLowerLines() {
        val (_, _, initialScrollMetric) = renderLayout(startsAtTop = true, positionMs = 0)
        val (_, _, laterScrollMetric) = renderLayout(startsAtTop = true, positionMs = 0, followLaterMs = 21_000)

        assertEquals(0, initialScrollMetric, "Sidebar should remain at scroll 0 when track starts")
        assertTrue(
            laterScrollMetric > 0,
            "Sidebar should scroll forward once playback advances past viewport anchor (metric=$laterScrollMetric)"
        )
    }

    @Test
    fun panelAndCompactStylesKeepCompactTopInset() {
        assertEquals(0.03f, PanelLyricsStyle.Panel.topInsetFraction)
        assertEquals(0.03f, PanelLyricsStyle.Compact.topInsetFraction)
    }
}
