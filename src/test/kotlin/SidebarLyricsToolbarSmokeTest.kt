import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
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
import com.alananasss.kittytune.core.DesktopBackDispatcher
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.sync.SyncPlayback
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.main.MainScreen
import com.alananasss.kittytune.ui.player.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SidebarLyricsToolbarSmokeTest {
    @Test
    fun opensAndDismissesManualSearchFromTheLyricsTab() = runBlocking<Unit>(Dispatchers.Main) {
        val prefs = Prefs.snapshot()
        val language = Strings.appLanguage
        val guest = TokenManager.isGuestMode()
        // A queue some other test (or the last run) left to sync would be loaded over this one's track.
        val wasSyncing = SyncPlayback.enabled
        SyncPlayback.enabled = false
        val store = ViewModelStore()
        try {
            Prefs.restore(emptyMap())
            PlayerPreferences().setAutoUpdateEnabled(false)
            PlayerPreferences().setRightPanelOpen(true)
            TokenManager.setGuestMode(true)
            Strings.appLanguage = "en"
            AppDatabase.init()
            val factory = viewModelFactory { initializer { PlayerViewModel(Application()) } }
            val player = ViewModelProvider.create(store, factory)[PlayerViewModel::class]
            player.currentTrack = Track(-90042L, "Toolbar fixture", null, 114_000, null, source = "local")
            player.duration = 114_000
            player.rawPlainLyrics = "The words in the sidebar"
            val scene = ImageComposeScene(width = 1200, height = 750, density = Density(1f)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Box(Modifier.fillMaxSize()) { MainScreen(player) }
                }
            }
            try {
                var time = 0L
                suspend fun advance() {
                    repeat(28) {
                        time += 17_000_000L
                        scene.render(time).close()
                        yield()
                    }
                }
                fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.flatten() }
                fun description(label: String) = nodes().firstOrNull { node ->
                    label in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() &&
                        node.boundsInRoot.center.x > 835f && node.boundsInRoot.center.y in 0f..160f
                }
                fun tap(node: SemanticsNode) {
                    val action = generateSequence(node) { it.parent }
                        .mapNotNull { it.config.getOrNull(SemanticsActions.OnClick)?.action }
                        .firstOrNull()
                    assertTrue(action?.invoke() == true)
                }
                fun searchFieldVisible() = nodes().any { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == str("lyrics_search_hint") } == true
                }

                advance()
                tap(assertNotNull(description(str("player_lyrics"))))
                advance()
                val search = assertNotNull(description(str("lyrics_manual_search")), "Expected the toolbar. Visible labels: " + nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription) })
                // The Lyrics tab above has the same label: the button is the one on the search button's row.
                val settings = assertNotNull(nodes().firstOrNull { node ->
                    str("pref_lyrics_title") in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() &&
                        kotlin.math.abs(node.boundsInRoot.center.y - search.boundsInRoot.center.y) < 2f
                })
                assertTrue(search.boundsInRoot.center.x < settings.boundsInRoot.center.x)
                tap(search)
                advance()
                assertTrue(player.isSearchingLyrics)
                assertFalse(player.showLyricsSheet)
                assertTrue(searchFieldVisible(), "The real main window should show the search form. On screen: " + nodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } })

                assertTrue(DesktopBackDispatcher.onBack())
                advance()
                assertFalse(player.isSearchingLyrics)
                assertFalse(searchFieldVisible())
                assertNotNull(description(str("lyrics_manual_search")))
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

    private fun SemanticsNode.flatten(): List<SemanticsNode> = listOf(this) + children.flatMap { it.flatten() }
}
