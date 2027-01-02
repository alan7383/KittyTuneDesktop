package com.alananasss.kittytune.ui.player

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.ReliefLook
import com.alananasss.kittytune.data.sync.SyncPlayback
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.player.cover.MusicVideoState
import com.materialkolor.hct.Hct
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The Relief page with a real player behind it, drawn into build/previews. */
class ReliefPageTest {
    private fun sleeve(name: String, top: Color, bottom: Color): String {
        val image = BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            paint = GradientPaint(0f, 0f, top, 300f, 600f, bottom)
            fillRect(0, 0, 600, 600)
            color = Color(255, 235, 190)
            fillOval(330, 170, 130, 130)
            dispose()
        }
        val file = File("build/previews/$name.png").apply { parentFile.mkdirs() }
        ImageIO.write(image, "png", file)
        return file.absolutePath
    }

    private fun SemanticsNode.flatten(): List<SemanticsNode> = listOf(this) + children.flatMap { it.flatten() }

    private inner class Page(val player: PlayerViewModel, val scene: ImageComposeScene, private val name: String, private val mapScale: MutableFloatState) {
        private var time = 0L

        suspend fun advance(ms: Int) {
            repeat(ms / 40) {
                time += 40_000_000L
                scene.render(time).close()
                // The covers and the panels load on other threads.
                delay(10)
            }
        }

        /** The map is drawn without a graphics card here: finely for a picture, and as little as it can otherwise. */
        fun shoot(step: String) {
            mapScale.floatValue = SHOT_SCALE
            scene.render(time).use { image ->
                image.encodeToData(EncodedImageFormat.PNG)!!.use { File("build/previews/relief-page-$name-$step.png").writeBytes(it.bytes) }
            }
            mapScale.floatValue = IDLE_SCALE
        }

        fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.flatten() }
        fun button(label: String) = nodes().firstOrNull { label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        fun tap(label: String) {
            val action = generateSequence(assertNotNull(button(label), "no button \"$label\"")) { it.parent }
                .firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.OnClick)?.action }
            assertTrue(action?.invoke() == true)
        }
    }

    private fun withPage(name: String, width: Int, height: Int, title: String, onExit: () -> Unit = {}, block: suspend Page.() -> Unit) = runBlocking<Unit>(Dispatchers.Main) {
        val prefs = Prefs.snapshot()
        val language = Strings.appLanguage
        val guest = TokenManager.isGuestMode()
        val wasSyncing = SyncPlayback.enabled
        SyncPlayback.enabled = false
        val store = ViewModelStore()
        try {
            Prefs.restore(emptyMap())
            TokenManager.setGuestMode(true)
            Strings.appLanguage = "en"
            AppDatabase.init()
            val player = ViewModelProvider.create(store, viewModelFactory { initializer { PlayerViewModel(Application()) } })[PlayerViewModel::class]
            player.currentTrack = Track(-90100L, title, sleeve("sleeve-a-$name", Color(70, 20, 190), Color(190, 120, 250)), 196_000, User(1L, "Nova Harbour", null), source = "local")
            player.duration = 196_000
            player.currentPosition = 61_000
            player.rawPlainLyrics = "The first line of the song\nAnd a second one under it\nThen one that is long enough to wrap on a narrow page\nAnd the last"
            val mapScale = mutableFloatStateOf(IDLE_SCALE)
            val scene = ImageComposeScene(width, height, Density(1f)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    CompositionLocalProvider(LocalReliefMapScale provides mapScale.floatValue) {
                        ReliefFullPlayer(player, MusicVideoState(), false, {}, {}, onExit)
                    }
                }
            }
            try {
                Page(player, scene, name, mapScale).block()
            } finally {
                scene.close()
            }
        } finally {
            store.clear()
            MusicManager.releasePlayer()
            TokenManager.setGuestMode(guest)
            Strings.appLanguage = language
            Prefs.restore(prefs)
            SyncPlayback.enabled = wasSyncing
        }
    }

    @Test
    fun the_page_opens_its_panels_and_passes_to_the_next_song() {
        var left = false
        withPage("wide", 1280, 800, "Midnight City Lights", { left = true }) {
            advance(900)
            shoot("title")
            for (panel in listOf("player_lyrics", "player_queue", "full_player_related")) {
                tap(str(panel))
                advance(800)
                shoot(panel.substringAfterLast('_'))
            }
            tap(str("full_player_related"))
            advance(800)
            player.currentTrack = Track(-90101L, "Undertow", sleeve("sleeve-b", Color(0, 80, 60), Color(120, 230, 170)), 180_000, User(2L, "Tidewater", null), source = "local")
            // The cover is loaded before anything moves.
            advance(400)
            for (i in 1..6) { advance(176); shoot("turn-$i") }
            advance(900)
            shoot("next")
            val corner = ImageIO.read(File("build/previews/relief-page-wide-next.png")).getRGB(640, 780)
            assertTrue((corner shr 8 and 0xFF) > (corner and 0xFF), "the page kept the first song's purple")
            tap(str("lyrics_exit_fullscreen"))
            assertTrue(left)
        }
    }

    @Test
    fun every_button_stays_on_the_page_at_any_size() {
        for ((name, w, h) in listOf(Triple("full-hd", 1920, 1080), Triple("narrow", 1000, 700), Triple("tiny", 700, 900), Triple("stacked", 480, 860), Triple("low", 1280, 560))) {
            withPage(name, w, h, "A Song With A Rather Long Name (Extended Mix)") {
                advance(700)
                shoot("title")
                for (label in listOf("lyrics_exit_fullscreen", "player_lyrics", "player_queue", "full_player_related", "pref_lyrics_title", "btn_more", "player_previous", "player_play_pause", "player_next", "player_like", "player_button_shuffle", "player_button_repeat", "volume_title")) {
                    val b = assertNotNull(button(str(label)), "$name: no $label").boundsInRoot
                    assertTrue(b.width >= 16f && b.height >= 16f && b.left >= 0f && b.top >= 0f && b.right <= w && b.bottom <= h, "$name: $label at $b")
                }
                tap(str("player_queue"))
                advance(700)
                shoot("queue")
            }
        }
    }

    @Test
    fun the_listeners_look_is_kept_and_shows() = withPage("look", 1280, 800, "Midnight City Lights") {
        advance(700)
        shoot("drawn")
        fun corner(step: String) = ImageIO.read(File("build/previews/relief-page-look-$step.png")).getRGB(640, 780)
        player.updateReliefLook(ReliefLook(isAppColors = true, lines = 1.6f, saturation = 5f))
        assertEquals(ReliefLook(isAppColors = true, lines = 1.6f, saturation = 1.5f), ReliefLook.load())
        advance(200)
        shoot("app-colours")
        assertTrue(corner("drawn") != corner("app-colours"))
        player.updateReliefLook(ReliefLook(saturation = 0f, lines = 0.2f, isStill = true))
        advance(200)
        shoot("grey")
        val grey = Color(corner("grey"))
        assertTrue(maxOf(grey.red, grey.green, grey.blue) - minOf(grey.red, grey.green, grey.blue) < 12, "$grey")
    }

    @Test
    fun the_colours_are_the_covers_own_and_words_can_be_read_on_them() {
        fun hct(c: androidx.compose.ui.graphics.Color) = Hct.fromInt(c.toArgb())
        for (seed in listOf(0xFF2E6B4F, 0xFF8A4B12, 0xFFF0E020, 0xFF101840, 0xFFE06080)) {
            val (base, ink) = reliefColors(androidx.compose.ui.graphics.Color(seed))
            val away = kotlin.math.abs(hct(base).hue - Hct.fromInt(seed.toInt()).hue)
            assertTrue(minOf(away, 360 - away) < 12, "another hue for ${seed.toString(16)}")
            assertTrue(hct(ink).tone - hct(base).tone > 50)
        }
        assertTrue(hct(reliefColors(androidx.compose.ui.graphics.Color(0xFF808080)).first).chroma < 8)
    }

    @Test
    fun a_title_takes_the_size_that_fits() {
        // Every letter is half as wide as it is tall.
        fun fit(text: String, max: Float = 172f) = fitTitle(text, 600f, 2, max, 96f) { it.length * 0.5f }
        assertEquals(listOf("Undertow"), fit("Undertow", 140f).lines)
        assertEquals(listOf("Midnight", "City"), fit("Midnight City").lines)
        val long = fit("A Song With A Rather Long Name And More")
        assertTrue(long.isCut && long.size == 96f && long.lines.size == 2)
        assertEquals("A Song With", long.lines.first())
        assertFalse(fit("Midnight City").isCut)
    }

    private companion object {
        const val SHOT_SCALE = 0.4f
        const val IDLE_SCALE = 0.03f
    }
}
