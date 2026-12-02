package com.alananasss.kittytune.ui.game

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.File

/** Renders the arcade and each game to build/previews, and drives a few inputs, so a broken screen fails here. */
@OptIn(InternalComposeUiApi::class)
class ArcadeRenderTest {
    private fun render(name: String, game: GameId?, dark: Boolean = true, w: Int = 1000, h: Int = 760, drive: (ImageComposeScene, () -> Unit) -> Unit = { _, _ -> }) {
        val previous = Strings.appLanguage
        Strings.appLanguage = "fr"
        val scene = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                ArcadeScreen(current = game, onSelect = {}, onBack = {}, onClose = {}, modifier = Modifier.fillMaxSize())
            }
        }
        var time = 0L
        val frames = {
            repeat(40) {
                time += 16_000_000L
                scene.render(time).close()
            }
        }
        try {
            frames()
            drive(scene, frames)
            val out = File("build/previews/arcade-$name.png").apply { parentFile.mkdirs() }
            scene.render(time).use { img -> img.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) } }
        } finally {
            scene.close()
            Strings.appLanguage = previous
        }
    }

    @Test fun hub() = render("hub", null)
    @Test fun hubLight() = render("hub-light", null, dark = false, w = 700, h = 900)
    @Test fun blocks() = render("blocks", GameId.BLOCKS) { scene, frames ->
        // Pick up the middle piece of the tray and hold it over the board.
        scene.sendPointerEvent(PointerEventType.Press, Offset(500f, 680f))
        frames()
        scene.sendPointerEvent(PointerEventType.Move, Offset(470f, 380f))
        frames()
    }
    @Test fun blocksDrop() = render("blocks-drop", GameId.BLOCKS) { scene, frames ->
        // Drop each tray piece somewhere on the board: placements, clears and refills must all hold.
        for (slot in 0..2) for (target in listOf(Offset(330f, 260f), Offset(500f, 420f), Offset(620f, 560f))) {
            val from = Offset(500f + (slot - 1) * 147f, 680f)
            scene.sendPointerEvent(PointerEventType.Press, from)
            scene.sendPointerEvent(PointerEventType.Move, target)
            scene.sendPointerEvent(PointerEventType.Release, target)
            frames()
        }
    }
    @Test fun mines() = render("mines", GameId.MINES) { scene, frames ->
        scene.sendPointerEvent(PointerEventType.Press, Offset(500f, 420f))
        scene.sendPointerEvent(PointerEventType.Release, Offset(500f, 420f))
        frames()
    }
    @Test fun bricks() = render("bricks", GameId.BRICKS) { scene, frames ->
        scene.sendPointerEvent(PointerEventType.Move, Offset(380f, 300f))
        frames()
    }
    @Test fun merge() = render("merge", GameId.MERGE)
    @Test fun stack() = render("stack", GameId.STACK) { scene, frames ->
        // A few moves, a turn and a drop from the keyboard.
        for (k in listOf(Key.DirectionLeft, Key.DirectionUp, Key.Spacebar, Key.DirectionRight, Key.DirectionRight, Key.Spacebar)) {
            scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown))
            scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp))
            frames()
        }
    }
    @Test fun runnerNoSong() = render("runner-no-song", GameId.RUNNER)

    /** Lyric Run fed a made-up song: the screen at [atMs] into it, run started (or not), the cat on the words. */
    private fun renderRun(name: String, atMs: Long, dark: Boolean = true, start: Boolean = true, auto: Boolean = false, w: Int = 1000, h: Int = 760, frames: Int = 50) {
        val previous = Strings.appLanguage
        Strings.appLanguage = "fr"
        var time = 0L
        fun line(start: Long, vararg words: String, wordMs: Long = 330L): com.alananasss.kittytune.ui.player.lyrics.LyricLine {
            var at = start
            val timed = words.map { com.alananasss.kittytune.ui.player.lyrics.LyricWord(it, at, at + wordMs).also { at += wordMs } }
            return com.alananasss.kittytune.ui.player.lyrics.LyricLine(words.joinToString(" "), start, at, timed)
        }
        val lines = buildList {
            var t = 1_000L
            repeat(3) { r ->
                add(line(t, "walking", "down", "the", "street$r")); t += 2_200L
                add(line(t, "lights", "are", "fading", "out$r")); t += 2_200L
                add(line(t, "we", "run", "run", "tonight")); t += 2_000L
                add(line(t, "under", "the", "neon", "light!")); t += 2_000L
                if (r == 0) t += 6_000L
            }
        }
        val feed = RunFeed(1L, "Neon Night", lines, 40_000L, playing = true, loading = false, position = { atMs + time / 1_000_000L }, onPlay = {}, onSkip = {})
        val scene = ImageComposeScene(width = w, height = h, density = Density(1f)) {
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(16.dp)) { LyricRunScreen(feed) }
            }
        }
        try {
            repeat(5) {
                time += 16_000_000L
                scene.render(time).close()
            }
            if (auto) {
                // The auto toggle sits left of the restart button, top right.
                scene.sendPointerEvent(PointerEventType.Press, Offset(w - 16f - 52f - 10f - 26f, 44f))
                scene.sendPointerEvent(PointerEventType.Release, Offset(w - 16f - 52f - 10f - 26f, 44f))
            } else if (start) {
                // A tap on the stage starts the run, like the Dino's first jump.
                scene.sendPointerEvent(PointerEventType.Press, Offset(60f, h - 90f))
                scene.sendPointerEvent(PointerEventType.Release, Offset(60f, h - 90f))
            }
            repeat(frames) {
                time += 16_000_000L
                scene.render(time).close()
            }
            val out = File("build/previews/arcade-$name.png").apply { parentFile.mkdirs() }
            scene.render(time).use { img -> img.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) } }
        } finally {
            scene.close()
            Strings.appLanguage = previous
        }
    }

    @Test fun runnerReady() = renderRun("runner-ready", 3_000, start = false)
    @Test fun runnerReadyPhone() = renderRun("runner-ready-phone", 3_000, start = false, dark = false, w = 420, h = 860)
    @Test fun runner() = renderRun("runner", 3_200, frames = 60)
    @Test fun runnerChorus() = renderRun("runner-chorus", 5_200, auto = true, frames = 70)
    @Test fun runnerLight() = renderRun("runner-light", 3_400, dark = false, w = 420, h = 860, auto = true)
    @Test fun runnerFloat() = renderRun("runner-float", 10_500, auto = true)
}
