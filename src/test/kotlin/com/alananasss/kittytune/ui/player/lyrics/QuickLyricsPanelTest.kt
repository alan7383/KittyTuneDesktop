package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.ui.player.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class QuickLyricsPanelTest {
    private class Panel(val player: PlayerViewModel, val scene: ImageComposeScene) {
        private var time = 0L

        suspend fun settle(frames: Int = 45) = repeat(frames) {
            time += 17_000_000L
            scene.render(time).close()
            yield()
        }

        fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.flatten() }
        fun shows(text: String) = nodes().any { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }

        suspend fun tap(text: String) {
            val action = nodes().filter { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }
                .firstNotNullOfOrNull { node ->
                    generateSequence(node) { it.parent }.firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.OnClick)?.action }
                }
            assertTrue(assertNotNull(action, "$text is not there to click").invoke())
            settle()
        }

        suspend fun search(query: String) {
            val field = nodes().first { it.config.getOrNull(SemanticsActions.SetText) != null }
            field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(query))
            settle()
        }

        fun shoot(name: String) = scene.render(time).use { image ->
            val out = File("build/previews/$name.png").apply { parentFile.mkdirs() }
            image.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) }
        }
    }

    private fun panel(
        language: String = "en", width: Int = 1100, height: Int = 780, isDark: Boolean = true, isFullScreen: Boolean = true,
        isDialog: Boolean = false, test: suspend Panel.() -> Unit,
    ) = runBlocking<Unit>(Dispatchers.Main) {
        val prefs = Prefs.snapshot()
        val before = Strings.appLanguage
        val store = ViewModelStore()
        try {
            Prefs.restore(emptyMap())
            Strings.appLanguage = language
            AppDatabase.init()
            val player = ViewModelProvider.create(store, viewModelFactory { initializer { PlayerViewModel(Application()) } })[PlayerViewModel::class]
            val scene = ImageComposeScene(width, height, Density(1f)) {
                MaterialTheme(if (isDark) darkColorScheme() else lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(if (isDark) Color(0xFF20301C) else Color(0xFFB8C4B0)), Alignment.Center) {
                        if (isDialog) QuickLyricsSettingsDialog(player, isFullScreen, onDismiss = {})
                        else QuickLyricsPanel(player, isFullScreen, isSidebar = !isFullScreen, onFocusMode = if (isFullScreen) ({}) else null, onDismiss = {})
                    }
                }
            }
            try {
                Panel(player, scene).apply { settle() }.test()
            } finally {
                scene.close()
            }
        } finally {
            store.clear()
            Strings.appLanguage = before
            Prefs.restore(prefs)
        }
    }

    @Test
    fun the_translation_is_one_click_away() = panel {
        assertFalse(player.lyricsFullScreenTranslationEnabled)
        shoot("quick-essentials-off")
        tap(str("quick_tile_translation"))
        assertTrue(player.lyricsFullScreenTranslationEnabled)
        assertTrue(shows(str("pref_lyrics_translation_lang")), "the language comes with it")
        shoot("quick-essentials")
    }

    @Test
    fun the_language_opens_over_the_dialog() = panel(isDialog = true) {
        tap(str("quick_tile_translation"))
        tap(str("pref_lyrics_translation_lang"))
        assertTrue(shows(str("translation_language_search")))
        shoot("quick-dialog-language")
        // In the panel's own page: there is no second window over it.
        assertTrue(shows(str("quick_tile_translation")).not() && shows(str("quick_page_motion")))
        assertTrue(com.alananasss.kittytune.core.DesktopBackDispatcher.onBack())
        settle()
        assertTrue(shows(str("quick_tile_translation")), "Escape goes one step back, not out")
    }

    @Test
    fun the_translation_service_is_a_page_of_the_panel() = panel("fr") {
        tap(str(QuickPage.TRANSLATION.labelKey))
        tap(str("translation_provider"))
        assertTrue(shows(str("translation_test")))
        shoot("quick-service")
        tap(str("translation_provider"))
        assertTrue(shows(str("translation_group_translators")))
        shoot("quick-service-choice")
        com.alananasss.kittytune.core.DesktopBackDispatcher.onBack(); settle()
        assertTrue(shows(str("translation_test")))
        com.alananasss.kittytune.core.DesktopBackDispatcher.onBack(); settle()
        assertTrue(shows(str("pref_lyrics_translation_title")))
        tap(str(QuickPage.SOURCES.labelKey))
        tap(str("pref_lyrics_order"))
        shoot("quick-order")
    }

    @Test
    fun apple_music_brings_the_original_background_back() = panel("en") {
        player.updateFluidLook(com.alananasss.kittytune.data.local.FluidLook.of(com.alananasss.kittytune.data.local.FluidScene.SAND))
        player.restoreAppleMusicBackground()
        assertEquals(com.alananasss.kittytune.data.local.FluidLook.DEFAULT, player.fluidLook)
        assertEquals(com.alananasss.kittytune.data.local.FluidScene.ARTWORK, player.fluidLook.scene)
    }

    @Test
    fun every_page_opens() = panel("fr") {
        QuickPage.entries.forEach {
            tap(str(it.labelKey))
            shoot("quick-page-${it.name.lowercase()}")
        }
        tap(str(QuickPage.MOTION.labelKey))
        assertFalse(shows(str("lyrics_look_spring")))
        shoot("quick-page-motion")
    }

    @Test
    fun a_search_finds_what_is_folded_away() = panel("fr") {
        search("ressort")
        assertTrue(shows(str("lyrics_look_spring")), "a fine setting is found without unfolding anything")
        assertFalse(shows(str("lyrics_look_weight")))
        shoot("quick-search")
        search("zzzz")
        assertTrue(shows(str("settings_search_no_results")))
        // A page picked while searching leaves the search.
        tap(str(QuickPage.TEXT.labelKey))
        assertTrue(shows(str("lyrics_look_weight")))
    }

    @Test
    fun it_fits_a_small_window_and_a_light_theme() {
        panel("de", width = 560, height = 640, isDark = false, isFullScreen = false) { shoot("quick-narrow") }
        panel("de", isDark = false) { tap(str(QuickPage.TEXT.labelKey)); shoot("quick-light") }
    }

    @Test
    fun every_setting_has_its_own_key() = panel {
        // The lists are keyed by them, and two alike would crash the page.
        val knobs = ModeKnobs(player, isFullScreen = true, isSidebar = false)
        player.toggleFullScreenLyricsTranslation(true)
        player.toggleFullScreenRomanization(true)
        com.alananasss.kittytune.data.local.FluidScene.entries.forEach { scene ->
            player.updateFluidLook(player.fluidLook.copy(scene = scene))
            val keys = quickEntries(player, knobs, true, QuickActions("", "", "", true, {}, true, {}, {}, {}, {}, {})).map { it.key }
            assertEquals(keys.size, keys.toSet().size)
        }
    }
}

private fun SemanticsNode.flatten(): List<SemanticsNode> = listOf(this) + children.flatMap { it.flatten() }
