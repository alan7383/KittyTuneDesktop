import com.alananasss.kittytune.audio.HlsStreamAdapter
import com.alananasss.kittytune.audio.automix.BeatAnalyzer
import com.alananasss.kittytune.audio.automix.LyricsIntroGuard
import com.alananasss.kittytune.data.LyricsSync
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.WindowsTitleBarStyle
import com.alananasss.kittytune.data.theme.WindowsFullScreen
import com.alananasss.kittytune.ui.library.playlistSearchHintKey
import com.alananasss.kittytune.ui.main.NowPlayingTab
import com.alananasss.kittytune.ui.main.hasTaoPointerButtonListenerField
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.LyricWord
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.xml.parsers.DocumentBuilderFactory

class Lot1UxFixesRegressionTest {

    @After
    fun tearDown() {
        WindowsFullScreen.resetForTesting()
    }

    @Test
    fun `fullscreen taskbar mark yields on focus loss so other taskbar apps can surface (#10)`() {
        WindowsFullScreen.resetForTesting()
        val markHistory = mutableListOf<Boolean>()
        var nonTopmostCalls = 0
        WindowsFullScreen.shellFullscreenMarker = { _, fullscreen -> markHistory += fullscreen }
        WindowsFullScreen.nonTopmostEnforcer = { nonTopmostCalls++ }

        val fakeHwnd = WinDef.HWND(Pointer.createConstant(0x1234L))

        // Simulate entering fullscreen by reflecting into isFullScreen via applyFocusStateForHandle after state setup.
        val field = WindowsFullScreen::class.java.getDeclaredField("isFullScreen").apply { isAccessible = true }
        field.setBoolean(WindowsFullScreen, true)

        WindowsFullScreen.applyFocusStateForHandle(fakeHwnd, focused = true)
        assertTrue(WindowsFullScreen.taskbarMarkedFullscreen)
        assertEquals(listOf(true), markHistory)

        // Switching to another app on the Windows taskbar removes focus -> shell fullscreen mark must release.
        WindowsFullScreen.applyFocusStateForHandle(fakeHwnd, focused = false)
        assertFalse(WindowsFullScreen.taskbarMarkedFullscreen)
        assertEquals(listOf(true, false), markHistory)
        assertTrue("Non-topmost must be enforced so taskbar apps rise above fullscreen", nonTopmostCalls >= 2)

        // Returning focus to KittyTune re-engages fullscreen taskbar hiding.
        WindowsFullScreen.applyFocusStateForHandle(fakeHwnd, focused = true)
        assertTrue(WindowsFullScreen.taskbarMarkedFullscreen)
        assertEquals(listOf(true, false, true), markHistory)
    }

    @Test
    fun `hls adapter prefetches two segments ahead with transient retries to prevent 20s stalls (#17)`() {
        assertTrue("Should prefetch at least 2 fragments ahead", HlsStreamAdapter.PREFETCH_AHEAD >= 2)
        assertTrue("Should retry transient segment failures before dropping playback", HlsStreamAdapter.TRANSIENT_SEGMENT_RETRIES >= 2)
    }

    @Test
    fun `smart intro skip never jumps over opening lyric lines (#22)`() {
        val lines = listOf(
            LyricLine(text = "[Intro]", startTime = 0L, endTime = 1_500L),
            LyricLine(text = "♪", startTime = 1_500L, endTime = 3_000L, isInstrumental = true),
            LyricLine(
                text = "First sung line",
                startTime = 3_200L,
                endTime = 6_000L,
                words = listOf(LyricWord("First", 3_100L, 3_600L), LyricWord("sung", 3_600L, 4_200L)),
            ),
            LyricLine(text = "Second sung line", startTime = 6_200L, endTime = 9_000L),
        )

        val firstVocal = LyricsIntroGuard.firstVocalTimestampMs(lines, LyricsSync.NONE)
        assertEquals(3_100L, firstVocal)

        // Even if acoustic beat analysis thought the intro lasted 12s, vocals start at 3.1s -> must start at 0!
        val safeStart = LyricsIntroGuard.resolveSafeIntroStartMs(
            rawMixInMs = 12_000L,
            anchorMs = 200L,
            periodMs = 500.0, // 120 BPM -> bar = 2000ms, 8-beat phrase = 4000ms
            phraseBeats = 8,
            firstVocalMs = firstVocal,
        )
        assertEquals(0L, safeStart)
    }

    @Test
    fun `smart intro skip trims genuine long instrumental intro by flooring strictly before vocals (#22)`() {
        val lines = listOf(
            LyricLine(text = "Vocals enter after long intro", startTime = 14_000L, endTime = 18_000L),
        )
        val firstVocal = LyricsIntroGuard.firstVocalTimestampMs(lines, LyricsSync.NONE)
        assertEquals(14_000L, firstVocal)

        // Ceiling = 14_000 - 1_500 = 12_500ms; 120 BPM (500ms/beat), 8-beat phrase = 4000ms -> floor = 12_000ms (never 16_000ms!).
        val safeStart = LyricsIntroGuard.resolveSafeIntroStartMs(
            rawMixInMs = 15_000L,
            anchorMs = 0L,
            periodMs = 500.0,
            phraseBeats = 8,
            firstVocalMs = firstVocal,
        )
        assertEquals(12_000L, safeStart)
        assertTrue(safeStart <= 14_000L - LyricsIntroGuard.VOCAL_PREROLL_MS)
    }

    @Test
    fun `beat analyzer detectMixIn recognizes quiet vocal opening instead of skipping it (#22)`() {
        // 40 blocks * 250ms = 10s. Quiet vocal verse starts immediately at 0.32 RMS; loud chorus at 1.0 RMS after 5s.
        val env = FloatArray(40) { idx -> if (idx < 20) 0.32f else 1.0f }
        val mixIn = BeatAnalyzer.detectMixIn(env, firstBeatOffsetMs = 0L, periodMs = 500f)
        assertNull("Soft vocal opening at 0.32 of chorus loudness should not be skipped as silence", mixIn)
    }

    @Test
    fun `liked tracks uses dedicated search placeholder and all locales define new lot 1 strings (#47, #56)`() {
        assertEquals("search_liked_tracks_hint", playlistSearchHintKey("likes"))
        assertEquals("search_playlist_hint", playlistSearchHintKey("123456"))
        assertEquals("downloads_search_hint", playlistSearchHintKey("downloads"))

        val locales = listOf("en", "ru", "fr", "de", "hu", "pt-BR", "tr", "vi")
        val requiredKeys = listOf(
            "search_liked_tracks_hint",
            "window_minimize",
            "window_maximize",
            "window_restore",
            "btn_exit_fullscreen",
            "pref_title_bar_style_sub",
            "title_bar_style_native_themed",
            "title_bar_style_native_themed_sub",
            "title_bar_style_native_system",
            "title_bar_style_native_system_sub",
            "title_bar_style_custom_material",
            "title_bar_style_custom_material_sub",
            "title_bar_style_custom_dots",
            "title_bar_style_custom_dots_sub",
        )
        for (locale in locales) {
            val stream = javaClass.getResourceAsStream("/i18n/strings-$locale.xml")
            assertTrue("Missing locale file strings-$locale.xml", stream != null)
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stream!!)
            val nodes = doc.getElementsByTagName("string")
            val found = HashSet<String>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i)
                val name = el.attributes?.getNamedItem("name")?.nodeValue
                if (name != null && el.textContent.isNotBlank()) found += name
            }
            for (key in requiredKeys) {
                assertTrue("Locale $locale missing string '$key'", key in found)
            }
        }
    }

    @Test
    fun `right panel includes Devices tab but disables it by default until user opts in (#78)`() {
        val keys = NowPlayingTab.entries.map { it.prefKey }
        assertTrue("Devices tab should be available as an opt-in right panel tab", "devices" in keys)
        assertEquals(listOf("track", "queue", "lyrics", "effects", "devices"), keys)

        assertTrue(
            "Devices tab must be hidden by default on fresh install",
            PlayerPreferences.PANEL_TAB_DEVICES in PlayerPreferences.resolveHiddenPanelTabs(null, devicesDefaultMigrated = false),
        )
        assertTrue(
            "Devices tab must be hidden on first migration from legacy prefs",
            PlayerPreferences.PANEL_TAB_DEVICES in PlayerPreferences.resolveHiddenPanelTabs("effects", devicesDefaultMigrated = false),
        )
        assertFalse(
            "Explicitly enabling Devices tab must keep it visible after migration",
            PlayerPreferences.PANEL_TAB_DEVICES in PlayerPreferences.resolveHiddenPanelTabs("effects", devicesDefaultMigrated = true),
        )
    }

    @Test
    fun `windows title bar defaults to original native themed bar and migrates legacy setting (#56)`() {
        assertEquals(WindowsTitleBarStyle.NATIVE_THEMED, WindowsTitleBarStyle.resolve(savedRaw = null, legacyThemedTitleBar = true))
        assertEquals(WindowsTitleBarStyle.NATIVE_SYSTEM, WindowsTitleBarStyle.resolve(savedRaw = null, legacyThemedTitleBar = false))
        assertEquals(WindowsTitleBarStyle.NATIVE_THEMED, WindowsTitleBarStyle.resolve(savedRaw = "INVALID_VALUE", legacyThemedTitleBar = true))

        assertEquals(WindowsTitleBarStyle.CUSTOM_MATERIAL, WindowsTitleBarStyle.resolve("CUSTOM_MATERIAL", legacyThemedTitleBar = false))
        assertEquals(WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS, WindowsTitleBarStyle.resolve("CUSTOM_TRAFFIC_LIGHTS", legacyThemedTitleBar = true))

        assertFalse(WindowsTitleBarStyle.NATIVE_THEMED.usesCustomChrome)
        assertFalse(WindowsTitleBarStyle.NATIVE_SYSTEM.usesCustomChrome)
        assertTrue(WindowsTitleBarStyle.CUSTOM_MATERIAL.usesCustomChrome)
        assertTrue(WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS.usesCustomChrome)
    }

    @Test
    fun `tao pointerButtonListener field is accessible so windows drags clear stuck primary button without SendMessage (#56)`() {
        assertTrue(
            "TaoWindow.pointerButtonListener must be resolvable so Windows title bar drags can mirror Linux's non-blocking button release",
            hasTaoPointerButtonListenerField(),
        )
    }
}
