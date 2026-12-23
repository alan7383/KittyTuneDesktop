import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.PlayerPreferences
import kotlinx.serialization.json.JsonPrimitive
import com.alananasss.kittytune.ui.profile.SettingsSubPage
import com.alananasss.kittytune.ui.profile.buildSettingsSearchCatalog
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeScreenCardsSettingsTest {

    @Test
    fun `preferences define home cards keys and methods`() {
        assertEquals("show_home_listening_stats", PlayerPreferences.KEY_SHOW_HOME_LISTENING_STATS)
        assertEquals("show_home_your_mix", PlayerPreferences.KEY_SHOW_HOME_YOUR_MIX)
        assertEquals("show_home_my_wave", PlayerPreferences.KEY_SHOW_HOME_MY_WAVE)
        assertEquals("show_home_charts", PlayerPreferences.KEY_SHOW_HOME_CHARTS)

        val prefs = PlayerPreferences()
        // Save previous states
        val prevStats = prefs.getShowHomeListeningStats()
        val prevMix = prefs.getShowHomeYourMix()
        val prevWave = prefs.getShowHomeMyWave()
        val prevCharts = prefs.getShowHomeCharts()

        try {
            assertFalse(prefs.getShowHomeMyWave())

            prefs.setShowHomeListeningStats(true)
            assertTrue(prefs.getShowHomeListeningStats())

            prefs.setShowHomeListeningStats(false)
            assertFalse(prefs.getShowHomeListeningStats())

            prefs.setShowHomeYourMix(true)
            assertTrue(prefs.getShowHomeYourMix())

            prefs.setShowHomeYourMix(false)
            assertFalse(prefs.getShowHomeYourMix())

            prefs.setShowHomeMyWave(false)
            assertFalse(prefs.getShowHomeMyWave())

            prefs.setShowHomeMyWave(true)
            assertTrue(prefs.getShowHomeMyWave())

            prefs.setShowHomeCharts(false)
            assertFalse(prefs.getShowHomeCharts())

            prefs.setShowHomeCharts(true)
            assertTrue(prefs.getShowHomeCharts())
        } finally {
            prefs.setShowHomeListeningStats(prevStats)
            prefs.setShowHomeYourMix(prevMix)
            prefs.setShowHomeMyWave(prevWave)
            prefs.setShowHomeCharts(prevCharts)
        }
    }

    @Test
    fun `my wave resets legacy enabled state once and allows explicit opt in afterwards`() {
        val snapshot = Prefs.snapshot()
        try {
            val prefs = PlayerPreferences()
            Prefs.restore(
                snapshot - "home_my_wave_force_disabled" + (PlayerPreferences.KEY_SHOW_HOME_MY_WAVE to JsonPrimitive(true))
            )

            assertFalse(prefs.getShowHomeMyWave())
            assertTrue(Prefs.getBoolean("home_my_wave_force_disabled", false))

            prefs.setShowHomeMyWave(true)
            assertTrue(prefs.getShowHomeMyWave())
        } finally {
            Prefs.restore(snapshot)
        }
    }

    @Test
    fun `home content conditionally renders the cards`() {
        val homeContentSource = File("src/main/kotlin/com/alananasss/kittytune/ui/main/HomeFeed.kt").readText()

        assertTrue(
            homeContentSource.contains("prefs.showHomeYourMixFlow()"),
            "HomeContent must observe showHomeYourMixFlow",
        )
        assertTrue(
            homeContentSource.contains("prefs.showHomeListeningStatsFlow()"),
            "HomeContent must observe showHomeListeningStatsFlow",
        )
        assertTrue(
            homeContentSource.contains("prefs.showHomeMyWaveFlow()"),
            "HomeContent must observe showHomeMyWaveFlow",
        )
        assertTrue(
            homeContentSource.contains("prefs.showHomeChartsFlow()"),
            "HomeContent must observe showHomeChartsFlow",
        )
        assertTrue(
            homeContentSource.contains("if (showHomeYourMix)"),
            "HomeContent must conditionally render StartMixingCard",
        )
        assertTrue(
            homeContentSource.contains("if (showHomeListeningStats)"),
            "HomeContent must conditionally render ListeningStatsCard",
        )
        assertTrue(
            homeContentSource.contains("if (showHomeMyWave)"),
            "HomeContent must conditionally render MyWaveCard",
        )
        val guardedChart = Regex("""if \(showHomeCharts\) \{\s*item\(key = "chart"\) \{\s*[\w.]*HomeChartSection\(""")
        assertTrue(guardedChart.containsMatchIn(homeContentSource), "The chart must only be composed and loaded when enabled")
    }

    @Test
    fun `the cards are switched in the home customizer only`() {
        val ui = File("src/main/kotlin/com/alananasss/kittytune/ui")
        val setters = listOf("setShowHomeListeningStats(", "setShowHomeYourMix(", "setShowHomeMyWave(", "setShowHomeCharts(")
        val customizer = File(ui, "main/HomeCustomizerScreen.kt").readText()
        val settingsPages = File(ui, "profile").listFiles()!!.filter { it.extension == "kt" }
        for (setter in setters) {
            assertTrue(setter in customizer, "HomeCustomizerScreen must call $setter")
            for (page in settingsPages) assertFalse(setter in page.readText(), "${page.name} duplicates $setter")
        }
    }

    @Test
    fun `settings search opens the customizer for the home cards`() {
        val cards = buildSettingsSearchCatalog("Windows").filter { it.place == SettingsSubPage.HOME_SCREEN.place }
            .associateBy { it.highlightKey }
        for (key in listOf("pref_home_listening_stats", "pref_home_your_mix", "pref_home_my_wave", "pref_home_charts")) {
            assertEquals("home_design", cards.getValue(key).route)
        }
    }

    @Test
    fun `all language string resources contain home cards translations`() {
        val languages = listOf("en", "fr", "de", "hu", "ru", "vi", "tr")
        for (lang in languages) {
            val file = File("src/main/resources/i18n/strings-$lang.xml")
            assertTrue(file.exists(), "strings-$lang.xml must exist")
            val content = file.readText()
            assertTrue(
                content.contains("pref_home_cards_group_title"),
                "strings-$lang.xml must contain pref_home_cards_group_title",
            )
            assertTrue(
                content.contains("pref_home_listening_stats_desc"),
                "strings-$lang.xml must contain pref_home_listening_stats_desc",
            )
            assertTrue(
                content.contains("pref_home_your_mix_desc"),
                "strings-$lang.xml must contain pref_home_your_mix_desc",
            )
            assertTrue(
                content.contains("pref_home_my_wave_desc"),
                "strings-$lang.xml must contain pref_home_my_wave_desc",
            )
            assertTrue(
                content.contains("pref_home_charts_desc"),
                "strings-$lang.xml must contain pref_home_charts_desc",
            )
        }
    }
}
