import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.PlayerBarStyle
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.WindowsTitleBarStyle
import com.alananasss.kittytune.data.sync.SyncPlayback
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.main.MainScreen
import com.alananasss.kittytune.ui.main.TitleBarControlButton
import com.alananasss.kittytune.ui.main.WINDOWS_TITLE_BAR_HEIGHT
import com.alananasss.kittytune.ui.main.WindowsTitleBarStrip
import com.alananasss.kittytune.ui.player.PlaybackContext
import com.alananasss.kittytune.ui.player.PlayerViewModel
import dev.nucleusframework.window.WindowControlType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WindowsTitleBarLayoutTest {

    @Test
    fun switchingWindowsTitleBarStylesKeepsHeightAndFullRightPanelCoverOn1080pWorkArea() = runBlocking<Unit>(Dispatchers.Main) {
        val prefs = Prefs.snapshot()
        val language = Strings.appLanguage
        val guest = TokenManager.isGuestMode()
        // A queue some other test (or the last run) left to sync would be loaded over this one's track.
        val wasSyncing = SyncPlayback.enabled
        SyncPlayback.enabled = false
        val store = ViewModelStore()
        try {
            Prefs.restore(emptyMap())
            val playerPrefs = PlayerPreferences()
            playerPrefs.setAutoUpdateEnabled(false)
            playerPrefs.setRightPanelOpen(true)
            playerPrefs.setPlayerBarStyle(PlayerBarStyle.DEFAULT)
            TokenManager.setGuestMode(true)
            Strings.appLanguage = "en"
            AppDatabase.init()

            val factory = viewModelFactory { initializer { PlayerViewModel(Application()) } }
            val player = ViewModelProvider.create(store, factory)[PlayerViewModel::class]
            val trackTitle = "TitleBar Cover Fixture"
            player.currentTrack = Track(
                id = 0L,
                title = trackTitle,
                artworkUrl = null,
                durationMs = 114_000,
                user = null,
                source = "local",
            )
            player.currentContext = PlaybackContext(displayText = "Test Playlist", navigationId = "likes")

            var activeStyle by mutableStateOf(WindowsTitleBarStyle.NATIVE_THEMED)
            var currentBarHeightPx = -1
            var currentContentHeightPx = -1

            // 1920x1080 Windows 11 maximized working area height at 100% scale is 1032 dp.
            val scene = ImageComposeScene(width = 1280, height = 1032, density = Density(1f)) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Column(Modifier.fillMaxSize()) {
                        WindowsTitleBarStrip(
                            title = "KittyTune",
                            appIcon = null,
                            style = activeStyle,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                currentBarHeightPx = coords.size.height
                            },
                        ) { isClusterHovered, labelColor, nativeHoverBg ->
                            Row {
                                listOf(
                                    WindowControlType.Minimize,
                                    WindowControlType.Maximize,
                                    WindowControlType.Close,
                                ).forEach { control ->
                                    TitleBarControlButton(
                                        style = activeStyle,
                                        type = control,
                                        focused = true,
                                        clusterHovered = isClusterHovered(),
                                        nativeIconTint = labelColor(),
                                        nativeHoverBg = nativeHoverBg(),
                                        onClick = {},
                                    )
                                }
                            }
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    currentContentHeightPx = coords.size.height
                                }
                        ) {
                            MainScreen(player)
                        }
                    }
                }
            }

            try {
                var time = 0L
                suspend fun settle() {
                    repeat(20) {
                        time += 17_000_000L
                        scene.render(time).close()
                        yield()
                    }
                }

                fun findTrackInfoTitleNode(): SemanticsNode? =
                    scene.semanticsOwners
                        .flatMap { it.rootSemanticsNode.flatten() }
                        .firstOrNull { node ->
                            val hasTitle = node.config.getOrNull(SemanticsProperties.Text)
                                ?.any { it.text == trackTitle } == true
                            hasTitle &&
                                node.boundsInRoot.center.x > 900f &&
                                node.boundsInRoot.top in 120f..700f
                        }

                for (style in WindowsTitleBarStyle.entries) {
                    activeStyle = style
                    settle()

                    assertEquals(
                        WINDOWS_TITLE_BAR_HEIGHT.value.toInt(),
                        currentBarHeightPx,
                        "Title bar style $style must stay ${WINDOWS_TITLE_BAR_HEIGHT.value.toInt()} dp tall so it does not shrink panel content",
                    )
                    assertEquals(
                        1032 - WINDOWS_TITLE_BAR_HEIGHT.value.toInt(),
                        currentContentHeightPx,
                        "Main content height must remain unchanged across title bar style $style",
                    )

                    val titleNode = assertNotNull(
                        findTrackInfoTitleNode(),
                        "Expected TrackInfoHeader title in right panel for style $style. On screen: " +
                            scene.semanticsOwners.flatMap { it.rootSemanticsNode.flatten() }
                                .flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { "${it.text} at ${node.boundsInRoot}" } },
                    )
                    // Full cover mode renders the ~308 dp square artwork above the title (title.top > 400 dp),
                    // whereas compact thumbnail mode places the title beside a 96 dp cover (title.top ~ 180 dp).
                    assertTrue(
                        titleNode.boundsInRoot.top > 400f,
                        "Expected full-size right-panel cover above title for style $style at 1032 dp height, but title.top was ${titleNode.boundsInRoot.top}",
                    )
                }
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
