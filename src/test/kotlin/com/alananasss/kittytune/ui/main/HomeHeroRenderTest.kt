package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.local.HomeBuiltInSection
import com.alananasss.kittytune.data.local.HomeFeedDensity
import com.alananasss.kittytune.data.local.HomeHeroAccent
import com.alananasss.kittytune.data.local.HomeHeroConfig
import com.alananasss.kittytune.data.local.HomeHeroShape
import com.alananasss.kittytune.data.local.HomeHeroShortcutStyle
import com.alananasss.kittytune.data.local.HomeHeroStyle
import com.alananasss.kittytune.data.local.HomeLayoutConfig
import com.alananasss.kittytune.data.local.HomeLayoutResolver
import com.alananasss.kittytune.data.local.HomeNewSectionsPlacement
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.canonicalHomeSectionKey
import com.alananasss.kittytune.data.sections.HomeSdui
import com.alananasss.kittytune.ui.home.HomeLayout
import com.google.gson.JsonParser
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.TrendingUp
import com.alananasss.kittytune.ui.theme.ExpressiveFlexFonts
import com.alananasss.kittytune.ui.theme.getDynamicTypography
import kotlinx.serialization.json.JsonPrimitive
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class HomeHeroRenderTest {

    private fun sampleData() = HomeHeroData(
        username = "alan",
        avatarUrl = null,
        bannerUrl = null,
        verified = true,
        shortcuts = sampleHeroShortcuts("Liked Tracks"),
        shortcutColumns = 2,
        likedCount = 428,
        currentTrackTitle = "Across the Sea (distorted)",
        currentTrackArtwork = null,
        isPlaying = true,
        nowDate = LocalDate.of(2026, 12, 19),
        nowTime = LocalTime.of(0, 32),
    )

    private fun expressiveDarkScheme() = darkColorScheme(
        primary = Color(0xFFD0BCFF),
        onPrimary = Color(0xFF381E72),
        primaryContainer = Color(0xFF4F378B),
        onPrimaryContainer = Color(0xFFEADDFF),
        secondary = Color(0xFFCCC2DC),
        onSecondary = Color(0xFF332D41),
        secondaryContainer = Color(0xFF4A4458),
        onSecondaryContainer = Color(0xFFE8DEF8),
        tertiary = Color(0xFFEFB8C8),
        onTertiary = Color(0xFF492532),
        tertiaryContainer = Color(0xFF633B48),
        onTertiaryContainer = Color(0xFFFFD8E4),
        surface = Color(0xFF141218),
        onSurface = Color(0xFFE6E0E9),
        onSurfaceVariant = Color(0xFFCAC4D0),
        surfaceContainerLowest = Color(0xFF0F0D13),
        surfaceContainerLow = Color(0xFF1D1B20),
        surfaceContainer = Color(0xFF211F26),
        surfaceContainerHigh = Color(0xFF2B2930),
        surfaceContainerHighest = Color(0xFF36343B),
    )

    @Test
    fun `home hero config round trips and sanitizes custom greeting`() {
        val snapshot = Prefs.snapshot()
        try {
            val prefs = PlayerPreferences()
            val custom = HomeHeroConfig(
                style = HomeHeroStyle.BENTO,
                avatarShape = HomeHeroShape.CLOVER_4,
                accent = HomeHeroAccent.TERTIARY,
                shortcutStyle = HomeHeroShortcutStyle.PILLS,
                showAvatar = true,
                showDate = true,
                showClock = true,
                showGreeting = true,
                showWeekStrip = false,
                showOrnament = false,
                customGreeting = "  Yo\nmidnight session   ",
            )
            prefs.setHomeHeroConfig(custom)
            val loaded = prefs.getHomeHeroConfig()
            assertEquals(HomeHeroStyle.BENTO, loaded.style)
            assertEquals(HomeHeroShape.CLOVER_4, loaded.avatarShape)
            assertEquals(HomeHeroAccent.TERTIARY, loaded.accent)
            assertEquals(HomeHeroShortcutStyle.PILLS, loaded.shortcutStyle)
            assertTrue(loaded.showClock)
            assertFalse(loaded.showWeekStrip)
            assertFalse(loaded.showOrnament)
            assertEquals("Yo midnight session", loaded.customGreeting)
        } finally {
            Prefs.restore(snapshot)
        }
    }

    @Test
    fun `unknown enum names fall back safely to defaults`() {
        val snapshot = Prefs.snapshot()
        try {
            Prefs.restore(
                snapshot + mapOf(
                    PlayerPreferences.KEY_HOME_HERO_STYLE to JsonPrimitive("FUTURE_STYLE"),
                    PlayerPreferences.KEY_HOME_HERO_AVATAR_SHAPE to JsonPrimitive("HEXAGON_99"),
                    PlayerPreferences.KEY_HOME_HERO_ACCENT to JsonPrimitive("NEON"),
                    PlayerPreferences.KEY_HOME_HERO_SHORTCUT_STYLE to JsonPrimitive("UNKNOWN"),
                ),
            )
            val loaded = PlayerPreferences().getHomeHeroConfig()
            assertEquals(HomeHeroConfig.DEFAULT.style, loaded.style)
            assertEquals(HomeHeroConfig.DEFAULT.avatarShape, loaded.avatarShape)
            assertEquals(HomeHeroConfig.DEFAULT.accent, loaded.accent)
            assertEquals(HomeHeroConfig.DEFAULT.shortcutStyle, loaded.shortcutStyle)
        } finally {
            Prefs.restore(snapshot)
        }
    }

    @Test
    fun `resolveFirstDayOfWeek respects region and Monday-first locales`() {
        assertEquals(java.time.DayOfWeek.MONDAY, resolveFirstDayOfWeek(java.util.Locale.forLanguageTag("en"), java.util.Locale.FRANCE))
        assertEquals(java.time.DayOfWeek.SUNDAY, resolveFirstDayOfWeek(java.util.Locale.forLanguageTag("en"), java.util.Locale.US))
        assertEquals(java.time.DayOfWeek.MONDAY, resolveFirstDayOfWeek(java.util.Locale.forLanguageTag("fr"), java.util.Locale.US))
        assertEquals(java.time.DayOfWeek.SUNDAY, resolveFirstDayOfWeek(java.util.Locale.forLanguageTag("pt-BR"), java.util.Locale.FRANCE))
        assertEquals(HomeHeroStyle.SHAPES, HomeHeroConfig.DEFAULT.style)
    }

    @Test
    fun `resolveGreetingLine handles custom text punctuation and auto hours`() {
        assertEquals("Good morning,", resolveGreetingLine("", 8, "Good morning", "Good afternoon", "Good evening", true))
        assertEquals("Good afternoon,", resolveGreetingLine("", 15, "Good morning", "Good afternoon", "Good evening", true))
        assertEquals("Good evening", resolveGreetingLine("", 22, "Good morning", "Good afternoon", "Good evening", false))
        assertEquals("Welcome back,", resolveGreetingLine("Welcome back", 22, "m", "a", "e", true))
        assertEquals("Hey!", resolveGreetingLine("Hey!", 22, "m", "a", "e", true))
    }

    private fun monochromeDarkScheme() = darkColorScheme(
        primary = Color(0xFFE2E2E2),
        onPrimary = Color(0xFF1A1A1A),
        primaryContainer = Color(0xFF3A3A3A),
        onPrimaryContainer = Color(0xFFF2F2F2),
        secondary = Color(0xFFC6C6C6),
        onSecondary = Color(0xFF202020),
        secondaryContainer = Color(0xFF303030),
        onSecondaryContainer = Color(0xFFEAEAEA),
        tertiary = Color(0xFFB8B8B8),
        onTertiary = Color(0xFF1E1E1E),
        tertiaryContainer = Color(0xFF333333),
        onTertiaryContainer = Color(0xFFE8E8E8),
        surface = Color(0xFF121212),
        onSurface = Color(0xFFEBEBEB),
        onSurfaceVariant = Color(0xFFB5B5B5),
        surfaceContainerLowest = Color(0xFF0C0C0C),
        surfaceContainerLow = Color(0xFF171717),
        surfaceContainer = Color(0xFF1C1C1C),
        surfaceContainerHigh = Color(0xFF252525),
        surfaceContainerHighest = Color(0xFF2F2F2F),
    )

    @Test
    fun `expressive flex fonts do not collide with dynamic typography W900`() {
        val scheme = expressiveDarkScheme()
        val dynamic = getDynamicTypography(
            useCustomFont = true,
            wght = 400,
            wdth = 100f,
            slnt = 0f,
            rond = 100f,
            grad = 0f,
            opsz = 14f,
        )
        fun sampleRowHash(content: @androidx.compose.runtime.Composable () -> Unit): Long {
            val scene = ImageComposeScene(width = 360, height = 100, density = Density(1f)) {
                MaterialTheme(colorScheme = scheme, typography = dynamic) {
                    Column(Modifier.fillMaxSize().background(Color.Black)) {
                        // Warm up the exact W900 rounded FileFont first, mirroring KittyTuneTheme.
                        Text("W", fontWeight = FontWeight.Black, fontSize = 14.sp, color = Color.White)
                        content()
                    }
                }
            }
            return try {
                scene.render(0L).close()
                scene.render(16_000_000L).use { img ->
                    Bitmap.makeFromImage(img).use { bmp ->
                        var h = 1125899906842597L
                        for (y in 20 until bmp.height step 2) {
                            for (x in 0 until bmp.width step 2) {
                                h = 31L * h + bmp.getColor(x, y).toLong()
                            }
                        }
                        h
                    }
                }
            } finally {
                scene.close()
            }
        }
        val base = sampleRowHash { Text("ALAN", fontWeight = FontWeight.Black, fontSize = 48.sp, color = Color.White) }
        val editorial = sampleRowHash { Text("ALAN", fontFamily = ExpressiveFlexFonts.editorialItalic, fontWeight = ExpressiveFlexFonts.EDITORIAL_WEIGHT, fontSize = 48.sp, color = Color.White) }
        val rounded = sampleRowHash { Text("ALAN", fontFamily = ExpressiveFlexFonts.roundedDisplay, fontWeight = ExpressiveFlexFonts.ROUNDED_WEIGHT, fontSize = 48.sp, color = Color.White) }
        val condensed = sampleRowHash { Text("19", fontFamily = ExpressiveFlexFonts.condensedDigits, fontWeight = ExpressiveFlexFonts.CONDENSED_WEIGHT, fontSize = 48.sp, color = Color.White) }
        val baseDigits = sampleRowHash { Text("19", fontWeight = FontWeight.Black, fontSize = 48.sp, color = Color.White) }
        assertNotEquals("editorialItalic collided with dynamic W900 font", base, editorial)
        assertNotEquals("editorialItalic collided with roundedDisplay", rounded, editorial)
        assertNotEquals("condensedDigits collided with dynamic W900 font", baseDigits, condensed)
    }

    @Test
    fun `all six hero styles render distinctly and customizer renders cleanly`() {
        val prevLang = Strings.appLanguage
        Strings.appLanguage = "en"
        val dumpDir = (System.getenv("KITTYTUNE_DUMP_HERO_DIR") ?: System.getProperty("kittytune.dumpHeroPreviewDir"))
            ?.takeIf { it.isNotBlank() }?.let(::File)
        dumpDir?.mkdirs()
        val scheme = expressiveDarkScheme()
        val data = sampleData()
        val hashes = mutableSetOf<Long>()
        try {
            for (style in HomeHeroStyle.entries) {
                val cfg = HomeHeroConfig(
                    style = style,
                    avatarShape = if (style == HomeHeroStyle.BENTO) HomeHeroShape.COOKIE_12 else HomeHeroShape.COOKIE_9,
                    accent = when (style) {
                        HomeHeroStyle.BENTO -> HomeHeroAccent.TERTIARY
                        HomeHeroStyle.EDITORIAL -> HomeHeroAccent.SECONDARY
                        else -> HomeHeroAccent.PRIMARY
                    },
                    shortcutStyle = if (style == HomeHeroStyle.COMPACT) HomeHeroShortcutStyle.PILLS else HomeHeroShortcutStyle.GROUPED,
                    showClock = style == HomeHeroStyle.BENTO,
                )
                val height = when (style) {
                    HomeHeroStyle.COMPACT -> 140
                    else -> 270
                }
                val hash = renderAndHash(1180, height, scheme, dumpDir?.resolve("hero_${style.name.lowercase()}_wide.png")) {
                    Box(Modifier.fillMaxSize().background(scheme.surface)) {
                        HomeHeroBannerContent(data = data, config = cfg, isPreview = true)
                    }
                }
                assertNotEquals("Style $style should draw non-flat content", 0L, hash)
                assertTrue("Style $style rendered identically to another style", hashes.add(hash))
            }

            // Monochrome Shapes with the discoverable customize strip underneath
            val mono = monochromeDarkScheme()
            renderAndHash(1180, 320, mono, dumpDir?.resolve("hero_shapes_mono.png")) {
                Box(Modifier.fillMaxSize().background(mono.surface)) {
                    HomeHeroBannerContent(
                        data = data,
                        config = HomeHeroConfig(style = HomeHeroStyle.SHAPES, showClock = true),
                        onCustomize = {},
                        isPreview = false,
                    )
                }
            }

            // Expressive dark Shapes with the customize strip underneath
            renderAndHash(1180, 320, scheme, dumpDir?.resolve("hero_shapes_customize.png")) {
                Box(Modifier.fillMaxSize().background(scheme.surface)) {
                    HomeHeroBannerContent(
                        data = data,
                        config = HomeHeroConfig(style = HomeHeroStyle.SHAPES, showClock = true),
                        onCustomize = {},
                        isPreview = false,
                    )
                }
            }

            // Classic with the customize strip underneath
            renderAndHash(1180, 320, scheme, dumpDir?.resolve("hero_classic_customize.png")) {
                Box(Modifier.fillMaxSize().background(scheme.surface)) {
                    HomeHeroBannerContent(
                        data = data,
                        config = HomeHeroConfig(style = HomeHeroStyle.CLASSIC),
                        onCustomize = {},
                        isPreview = false,
                    )
                }
            }

            // The card that ends the feed and opens the customizer
            val cardHash = renderAndHash(1000, 120, scheme, dumpDir?.resolve("home_customize_card.png")) {
                Box(Modifier.fillMaxSize().background(scheme.background).padding(16.dp)) {
                    HomeCustomizeCard(onClick = {})
                }
            }
            assertNotEquals(0L, cardHash)

            // Dedicated Home Customizer screen across all 3 tabs
            val sampleItems = listOf(
                HomeCustomizerSectionItem(HomeBuiltInSection.CONTINUE.key, "Jump back in", "Recently played tracks, albums, and playlists", Icons.Rounded.History, false, true, false, true, true),
                HomeCustomizerSectionItem(HomeBuiltInSection.LISTENING_STATS.key, "Listening stats", "Your recent listening summary", Icons.Rounded.BarChart, false, true, true, true, true),
                HomeCustomizerSectionItem(HomeBuiltInSection.CHARTS.key, "Charts", "Top tracks in your region", Icons.Rounded.Leaderboard, false, true, true, true, true),
                HomeCustomizerSectionItem("sc:hot-for-you", "Hot for you", "Today's pick", Icons.Rounded.LocalFireDepartment, true, false, true, true, true),
                HomeCustomizerSectionItem("sc:trending-by-genre", "Trending by genre", null, Icons.Rounded.TrendingUp, true, false, false, true, true),
                HomeCustomizerSectionItem("sc:home-reposts", "Reposts by people you follow", null, Icons.Rounded.Repeat, true, false, false, true, true),
                HomeCustomizerSectionItem(HomeBuiltInSection.YOUR_MIX.key, "Your mix", "Instant mix card", Icons.Rounded.AutoAwesome, false, true, true, true, false),
            )
            for (tab in HomeCustomizerTab.entries) {
                val h = renderAndHash(1160, 820, scheme, dumpDir?.resolve("home_customizer_${tab.name.lowercase()}.png")) {
                    HomeCustomizerContent(
                        heroConfig = HomeHeroConfig.DEFAULT,
                        layoutConfig = HomeLayoutConfig(order = sampleItems.take(6).map { it.key }),
                        toggles = HomeBuiltInToggles(),
                        previewData = data,
                        items = sampleItems,
                        isRefreshing = false,
                        initialTab = tab,
                        onHeroConfigChange = {},
                        onLayoutConfigChange = {},
                        onToggleBuiltIn = { _, _ -> },
                        onRefreshFeed = {},
                        onResetAll = {},
                    )
                }
                assertNotEquals("Customizer tab $tab should render non-flat content", 0L, h)
            }
        } finally {
            Strings.appLanguage = prevLang
        }
    }

    @Test
    fun `canonicalHomeSectionKey and HomeLayoutResolver handle dynamic SoundCloud sections`() {
        assertEquals("sc:home-reposts", canonicalHomeSectionKey("soundcloud:sections:home-reposts", null, "Reposts"))
        assertEquals("sc:home-reposts", canonicalHomeSectionKey(null, "reposts_from_friends", "Reposts"))
        assertEquals("sc:all-you-no-algorithm", canonicalHomeSectionKey("soundcloud:sections:home-all-you-no-algorithm:948294472", null, "All you"))
        assertEquals("urn:soundcloud:sections:brand-new-2027", canonicalHomeSectionKey("soundcloud:sections:brand-new-2027:42", null, "Brand New"))
        assertEquals("app:discovery", canonicalHomeSectionKey(null, "discovery", "Discovery"))

        val defaults = listOf("builtin:continue", "builtin:charts", "sc:hot-for-you", "urn:new", "sc:buzzing")
        val cfgDefaultSpot = HomeLayoutConfig(
            order = listOf("sc:buzzing", "builtin:charts", "sc:hot-for-you", "builtin:continue"),
            newSectionsPlacement = HomeNewSectionsPlacement.DEFAULT_SPOT,
        )
        assertEquals(
            listOf("sc:buzzing", "builtin:charts", "sc:hot-for-you", "urn:new", "builtin:continue"),
            HomeLayoutResolver.resolveOrder(defaults, { it }, { it.startsWith("sc:") || it.startsWith("urn:") }, cfgDefaultSpot),
        )
        assertEquals(
            listOf("urn:new", "sc:buzzing", "builtin:charts", "sc:hot-for-you", "builtin:continue"),
            HomeLayoutResolver.resolveOrder(defaults, { it }, { it.startsWith("sc:") || it.startsWith("urn:") }, cfgDefaultSpot.copy(newSectionsPlacement = HomeNewSectionsPlacement.TOP_OF_FEED)),
        )
        assertEquals(
            listOf("sc:buzzing", "builtin:charts", "sc:hot-for-you", "builtin:continue", "urn:new"),
            HomeLayoutResolver.resolveOrder(defaults, { it }, { it.startsWith("sc:") || it.startsWith("urn:") }, cfgDefaultSpot.copy(newSectionsPlacement = HomeNewSectionsPlacement.BOTTOM)),
        )

        val moved = HomeLayoutResolver.moveVisibleKey(
            visibleKeys = listOf("a", "b", "c"),
            existingOrder = listOf("a", "absent", "b", "c"),
            fromIndex = 2,
            toIndex = 0,
        )
        assertEquals(listOf("c", "a", "b", "absent"), moved)
    }

    @Test
    fun `home layout config round trips and reset restores defaults`() {
        val snapshot = Prefs.snapshot()
        try {
            val prefs = PlayerPreferences()
            prefs.setHomeHeroConfig(HomeHeroConfig(style = HomeHeroStyle.EDITORIAL))
            prefs.setHomeLayoutConfig(
                HomeLayoutConfig(
                    order = listOf("builtin:charts", "sc:home-reposts"),
                    hidden = setOf("sc:buzzing"),
                    knownLabels = mapOf("sc:buzzing" to "Artists to watch"),
                    showSubtitles = false,
                    showSectionBadges = false,
                    density = HomeFeedDensity.COMPACT,
                    newSectionsPlacement = HomeNewSectionsPlacement.TOP_OF_FEED,
                    showSoundCloudShelves = false,
                ),
            )
            prefs.setShowHomeMyWave(true)
            prefs.setShowHomeCharts(true)

            val loaded = prefs.getHomeLayoutConfig()
            assertEquals(listOf("builtin:charts", "sc:home-reposts"), loaded.order)
            assertEquals(setOf("sc:buzzing"), loaded.hidden)
            assertEquals("Artists to watch", loaded.knownLabels["sc:buzzing"])
            assertFalse(loaded.showSubtitles)
            assertFalse(loaded.showSectionBadges)
            assertEquals(HomeFeedDensity.COMPACT, loaded.density)
            assertEquals(HomeNewSectionsPlacement.TOP_OF_FEED, loaded.newSectionsPlacement)
            assertFalse(loaded.showSoundCloudShelves)

            prefs.resetHomeCustomization()
            assertEquals(HomeHeroConfig.DEFAULT, prefs.getHomeHeroConfig())
            assertEquals(HomeLayoutConfig.DEFAULT, prefs.getHomeLayoutConfig())
            assertFalse(prefs.getShowHomeMyWave())
            assertFalse(prefs.getShowHomeCharts())
            assertTrue(prefs.getShowHomeListeningStats())
            assertFalse(prefs.getShowHomeYourMix())
        } finally {
            Prefs.restore(snapshot)
        }
    }

    @Test
    fun `charts resets legacy enabled state once and allows explicit opt in afterwards`() {
        val snapshot = Prefs.snapshot()
        try {
            val prefs = PlayerPreferences()
            Prefs.restore(
                snapshot - "home_charts_force_disabled" + (PlayerPreferences.KEY_SHOW_HOME_CHARTS to JsonPrimitive(true)),
            )

            assertFalse(prefs.getShowHomeCharts())
            assertTrue(Prefs.getBoolean("home_charts_force_disabled", false))

            prefs.setShowHomeCharts(true)
            assertTrue(prefs.getShowHomeCharts())
        } finally {
            Prefs.restore(snapshot)
        }
    }

    @Test
    fun `HomeSdui parses ListPreviewSection into LIST_PREVIEW layout`() {
        val json = JsonParser.parseString(
            """
            {
              "sections": [
                {
                  "__typename": "ListPreviewSection",
                  "urn": "soundcloud:sections:home-all-you-no-algorithm",
                  "title": "All you, no algorithm",
                  "main": {
                    "__typename": "Playlist",
                    "urn": "soundcloud:playlists:1001",
                    "playlistTitle": "Left on Liked",
                    "trackCount": 12
                  },
                  "results": [
                    {
                      "__typename": "Track",
                      "urn": "soundcloud:tracks:2002",
                      "trackTitle": "Midnight"
                    }
                  ]
                }
              ]
            }
            """.trimIndent(),
        ).asJsonObject
        val parsed = HomeSdui.parsePage(json)
        assertEquals(1, parsed.size)
        assertEquals(HomeLayout.LIST_PREVIEW, parsed.first().layout)
        assertEquals(2, parsed.first().content.size)
    }

    private fun renderAndHash(
        width: Int,
        height: Int,
        scheme: androidx.compose.material3.ColorScheme,
        outFile: File?,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ): Long {
        val dynamic = getDynamicTypography(
            useCustomFont = true,
            wght = 400,
            wdth = 100f,
            slnt = 0f,
            rond = 100f,
            grad = 0f,
            opsz = 14f,
        )
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            MaterialTheme(colorScheme = scheme, typography = dynamic, content = content)
        }
        try {
            scene.render(0L).close()
            scene.render(16_000_000L).close()
            return scene.render(32_000_000L).use { image ->
                if (outFile != null) {
                    image.encodeToData(EncodedImageFormat.PNG)?.bytes?.let { outFile.writeBytes(it) }
                }
                Bitmap.makeFromImage(image).use { bmp ->
                    val bg = bmp.getColor(0, 0)
                    var nonBg = 0L
                    var hash = 1125899906842597L
                    var y = 0
                    while (y < bmp.height) {
                        var x = 0
                        while (x < bmp.width) {
                            val c = bmp.getColor(x, y)
                            if (c != bg) nonBg++
                            hash = 31L * hash + c.toLong()
                            x += 4
                        }
                        y += 4
                    }
                    if (nonBg < 50L) 0L else hash
                }
            }
        } finally {
            scene.close()
        }
    }
}
