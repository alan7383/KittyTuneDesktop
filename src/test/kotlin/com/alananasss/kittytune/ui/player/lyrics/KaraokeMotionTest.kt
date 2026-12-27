package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.ui.player.lyrics.accompanist.KaraokeLyricsView
import com.alananasss.kittytune.ui.player.lyrics.accompanist.KaraokeMotion
import com.alananasss.kittytune.ui.player.lyrics.accompanist.focusStarts
import com.alananasss.kittytune.ui.utils.fadingEdge
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The lyrics' motion settings: what each does to the frame, since four of them once did nothing at all. */
class KaraokeMotionTest {
    private val words = listOf(
        "Hold" to 0L, "me" to 400L, "under" to 700L, "forever" to 1_200L,
    )

    private fun lines(): List<LyricLine> = (0 until 8).map { i ->
        val at = 1_000L + i * 5_000L
        LyricLine(
            text = "Hold me under forever",
            startTime = at,
            endTime = at + 4_000L,
            words = words.mapIndexed { w, (text, start) ->
                val end = words.getOrNull(w + 1)?.second ?: 4_000L
                LyricWord(text = if (w == words.lastIndex) text else "$text ", startTime = at + start, endTime = at + end)
            },
            translation = "Retiens-moi pour toujours",
            romanization = "hold mi ander",
        )
    }

    private fun render(motion: KaraokeMotion, position: Int = 13_200, name: String? = null, blur: Boolean = true): Bitmap {
        val lyrics = buildSyncedLyrics(lines(), isWordSynced = true)
        var list: androidx.compose.foundation.lazy.LazyListState? = null
        val scene = ImageComposeScene(width = 700, height = 620, density = Density(1f)) {
            Box(Modifier.fillMaxSize().background(Color(0xFF20305A))) {
                KaraokeLyricsView(
                    listState = rememberLazyListState().also { list = it },
                    lyrics = lyrics,
                    currentPosition = { position },
                    onLineClicked = {},
                    onLinePressed = {},
                    modifier = Modifier.fillMaxSize(),
                    normalLineTextStyle = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, lineHeight = 52.sp),
                    phoneticTextStyle = TextStyle(fontSize = 20.sp),
                    translationTextStyle = TextStyle(fontSize = 20.sp),
                    textColor = Color.White,
                    blendMode = androidx.compose.ui.graphics.BlendMode.SrcOver,
                    offset = 200.dp,
                    activeScale = 1.08f,
                    useBlurEffect = blur,
                    motion = motion,
                )
            }
        }
        try {
            for (frame in 1L..90L) scene.render(frame * 16_666_667L).close()
            assertEquals(2, list!!.firstVisibleItemIndex, "the view opens on the line being sung")
            return scene.render(1_600_000_000L).use { image ->
                if (name != null) {
                    val out = File("build/previews/$name.png").apply { parentFile.mkdirs() }
                    image.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) }
                }
                Bitmap.makeFromImage(image)
            }
        } finally {
            scene.close()
        }
    }

    private fun differs(a: Bitmap, b: Bitmap): Int {
        var n = 0
        for (y in 0 until a.height) for (x in 0 until a.width) if (a.getColor(x, y) != b.getColor(x, y)) n++
        return n
    }

    @Test
    fun every_setting_reaches_the_frame() {
        val base = render(KaraokeMotion(), name = "lyrics-motion-default")
        assertEquals(0, differs(base, render(KaraokeMotion())), "the same settings draw the same frame")
        val changes = mapOf(
            "glow" to KaraokeMotion(glow = 2f),
            "no glow" to KaraokeMotion(glow = 0f),
            "bounce" to KaraokeMotion(bounce = 2f),
            "edge" to KaraokeMotion(edge = 0.25f),
            "whole words" to KaraokeMotion(fillsSmoothly = false),
            "blur" to KaraokeMotion(blurStrength = 0.3f),
            "resting opacity" to KaraokeMotion(restingOpacity = 0.8f),
            "hide passed" to KaraokeMotion(hidesPassed = true),
            "romanization first" to KaraokeMotion(romanizationFirst = true),
        )
        for ((name, motion) in changes) {
            val file = "lyrics-motion-${name.replace(' ', '-')}"
            assertTrue(differs(base, render(motion, name = file)) > 40, "$name changes nothing")
        }
    }

    @Test
    fun the_view_turns_early_only_into_quiet() {
        val starts = intArrayOf(2_000, 6_000, 8_000, 8_100)
        val ends = intArrayOf(4_000, 8_000, 9_000, 9_500)
        assertContentEquals(starts, focusStarts(starts, ends, anticipates = false))
        val early = focusStarts(starts, ends, anticipates = true)
        assertEquals(1_400, early[0])
        assertEquals(5_400, early[1])
        assertEquals(7_840, early[2], "sung back to back: just a little early")
        assertTrue(early.toList().zipWithNext().all { (a, b) -> a < b }, "the lines keep their order")
        assertTrue(early.indices.all { early[it] <= starts[it] })
        assertEquals(0, focusStarts(intArrayOf(0), intArrayOf(500), true)[0])
    }

    /** The full screen as it comes out of the box: the melted cover, and the words adding their light to it. */
    @Test
    fun luminous_words_take_the_colour_behind_them() {
        val sleeve = com.alananasss.kittytune.ui.player.sketchSleeve(
            listOf(Color(0xFFE8632B), Color(0xFF1D3C8F), Color(0xFFC4286A), Color(0xFF19A595)),
        )
        val painter = com.alananasss.kittytune.ui.player.FluidPainter()
        val lyrics = buildSyncedLyrics(lines(), isWordSynced = true)
        fun shot(mode: androidx.compose.ui.graphics.BlendMode, name: String): Bitmap {
            val scene = ImageComposeScene(width = 1100, height = 700, density = Density(1f)) {
                Box(Modifier.fillMaxSize()) {
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val frame = com.alananasss.kittytune.ui.player.FluidFrame(
                            size.width, size.height, 9f, 3, com.alananasss.kittytune.data.local.FluidLook.of(com.alananasss.kittytune.data.local.FluidScene.MESH), 0f, emptyList(), sleeve, null, 1f,
                        )
                        painter.draw(drawContext.canvas.skiaCanvas, frame)
                    }
                    KaraokeLyricsView(
                        listState = rememberLazyListState(),
                        lyrics = lyrics,
                        currentPosition = { 13_200 },
                        onLineClicked = {},
                        onLinePressed = {},
                        modifier = Modifier.fillMaxSize().fadingEdge(androidx.compose.ui.graphics.SolidColor(Color.Black), mode),
                        normalLineTextStyle = TextStyle(fontSize = 48.sp, fontWeight = FontWeight.Bold, lineHeight = 62.sp),
                        phoneticTextStyle = TextStyle(fontSize = 24.sp),
                        translationTextStyle = TextStyle(fontSize = 24.sp),
                        textColor = Color.White.copy(alpha = 0.94f),
                        blendMode = androidx.compose.ui.graphics.BlendMode.SrcOver,
                        offset = 220.dp,
                        activeScale = 1.08f,
                    )
                }
            }
            try {
                for (frame in 1L..90L) scene.render(frame * 16_666_667L).close()
                return scene.render(1_600_000_000L).use { image ->
                    val out = File("build/previews/$name.png").apply { parentFile.mkdirs() }
                    image.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) }
                    Bitmap.makeFromImage(image)
                }
            } finally {
                scene.close()
            }
        }
        val plain = shot(androidx.compose.ui.graphics.BlendMode.SrcOver, "lyrics-on-mesh-plain")
        val luminous = shot(androidx.compose.ui.graphics.BlendMode.Plus, "lyrics-on-mesh-luminous")
        assertTrue(differs(plain, luminous) > 1_000, "the light never reaches the background")
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Test
    fun a_click_on_the_words_still_seeks() {
        val lyrics = buildSyncedLyrics(lines(), isWordSynced = true)
        var clicked: Int? = null
        val scene = ImageComposeScene(width = 700, height = 620, density = Density(1f)) {
            KaraokeLyricsView(
                listState = rememberLazyListState(),
                lyrics = lyrics,
                currentPosition = { 13_200 },
                onLineClicked = { clicked = it.start },
                onLinePressed = {},
                modifier = Modifier.fillMaxSize(),
                normalLineTextStyle = TextStyle(fontSize = 40.sp, lineHeight = 52.sp),
                offset = 200.dp,
            )
        }
        try {
            var time = 0L
            fun frames(count: Int) = repeat(count) { time += 16_666_667L; scene.render(time).close() }
            frames(60)
            val at = androidx.compose.ui.geometry.Offset(90f, 232f)
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, at)
            frames(2)
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, at)
            frames(2)
            scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, at)
            frames(2)
            assertEquals(11_000, clicked, "the line's real start, not the moment the view turned to it")
        } finally {
            scene.close()
        }
    }
}
