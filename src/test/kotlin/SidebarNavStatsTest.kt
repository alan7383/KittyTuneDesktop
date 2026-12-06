import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppLanguage
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.library.SIDEBAR_MIN_WIDTH
import com.alananasss.kittytune.ui.main.SidebarDestinations
import com.alananasss.kittytune.ui.main.SidebarMorph
import com.alananasss.kittytune.ui.profile.SettingsSubPage
import com.alananasss.kittytune.ui.profile.buildSettingsSearchCatalog
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.theme.getDynamicTypography
import com.alananasss.kittytune.ui.theme.withUiScale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Test

class SidebarNavStatsTest {

    private val languages = AppLanguage.entries.filter { it != AppLanguage.SYSTEM }.map { it.code }

    @Test
    fun `sidebar stats destination uses short nav_stats key across all languages`() {
        val destination = requireNotNull(SidebarDestinations.ALL[PlayerPreferences.SIDEBAR_NAV_STATS])
        assertEquals("nav_stats", destination.labelKey)

        val previousLang = Strings.appLanguage
        try {
            for (lang in languages) {
                Strings.appLanguage = lang
                val label = str(destination.labelKey)
                assertFalse(label.isBlank(), "nav_stats must not be blank in $lang")
                assertNotEquals("nav_stats", label, "nav_stats must be localized in $lang")
                assertTrue(
                    label.length <= 14,
                    "Sidebar stats label '$label' in $lang should be concise (<= 14 chars)",
                )
            }
        } finally {
            Strings.appLanguage = previousLang
        }
    }

    @Test
    fun `nav_stats fits in minimum sidebar width without ellipsis in every language`() {
        val previousLang = Strings.appLanguage
        val minSidebarWidth = SIDEBAR_MIN_WIDTH.dp
        val maxLabelWidth = minSidebarWidth - 6.dp - SidebarMorph.ICON_INSET - SidebarMorph.ICON_SIZE - 8.dp - SidebarMorph.LABEL_GAP

        try {
            for (lang in languages) {
                Strings.appLanguage = lang
                val label = str("nav_stats")
                var layoutResult: TextLayoutResult? = null
                val scene = ImageComposeScene(width = 320, height = 80, density = Density(1f)) {
                    CompositionLocalProvider(LocalDensity provides LocalDensity.current.withUiScale(1f)) {
                        SoundTuneTheme(
                            themeMode = AppThemeMode.DARK,
                            dynamicColor = false,
                            pureBlack = false,
                            keyColor = 0xFF5B8CFF.toInt(),
                            colorStyle = "Expressive",
                            typography = getDynamicTypography(true, 400, 100f, 0f, 0f, 0f, 14f),
                        ) {
                            Box(Modifier.width(maxLabelWidth)) {
                                androidx.compose.material3.Text(
                                    text = label,
                                    style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    softWrap = false,
                                    maxLines = 1,
                                    onTextLayout = { layoutResult = it },
                                )
                            }
                        }
                    }
                }
                try {
                    scene.render(0L).close()
                    val measured = requireNotNull(layoutResult)
                    assertFalse(
                        measured.hasVisualOverflow,
                        "Sidebar stats label '$label' in $lang overflowed minimum sidebar width ($maxLabelWidth)",
                    )
                } finally {
                    scene.close()
                }
            }
        } finally {
            Strings.appLanguage = previousLang
        }
    }

    @Test
    fun `settings search indexes both nav_stats and listening_stats_title for sidebar stats`() {
        val sidebarEntry = buildSettingsSearchCatalog("Windows")
            .firstOrNull { it.place == SettingsSubPage.LEFT_PANEL.place && it.highlightKey == "sidebar_${PlayerPreferences.SIDEBAR_NAV_STATS}" }
        requireNotNull(sidebarEntry)
        assertEquals("nav_stats", sidebarEntry.titleKey)
        assertTrue("listening_stats_title" in sidebarEntry.aliasKeys)
    }
}
