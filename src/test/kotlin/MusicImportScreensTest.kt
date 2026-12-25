import androidx.compose.runtime.*
import androidx.compose.ui.ImageComposeScene
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.local.AppLanguage
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.musicimport.MusicApi
import com.alananasss.kittytune.data.musicimport.MusicImportGraphQL.ExternalPlaylist
import com.alananasss.kittytune.ui.musicimport.*
import com.alananasss.kittytune.ui.setup.SEEN
import com.alananasss.kittytune.ui.setup.contrast
import com.alananasss.kittytune.ui.theme.KittyTuneTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.*

class MusicImportScreensTest {
    private val sizes = listOf(1280 to 900, 1280 to 720, 760 to 620, 560 to 760)
    private val playlists = listOf("Road trip", "Soirées d’hiver", "Focus", "Rap FR 2024", "Un titre de playlist vraiment très long pour voir", "Lo-fi", "Sport", "Classiques").mapIndexed { i, name -> ExternalPlaylist("p$i", name, null, true, 12 + i * 31) }

    private fun withLook(test: suspend (PlayerPreferences) -> Unit): Unit = runBlocking(Dispatchers.Main) {
        val saved = Prefs.flow.value
        val language = Strings.appLanguage
        try {
            val prefs = PlayerPreferences()
            prefs.setAppLanguage(AppLanguage.FRENCH)
            prefs.setThemeMode(AppThemeMode.DARK)
            prefs.setKeyColor(0xFF1565C0.toInt())
            prefs.setColorStyle("TonalSpot")
            test(prefs)
        } finally { Prefs.restore(saved); Strings.appLanguage = language }
    }

    private fun show(width: Int, height: Int, content: @Composable () -> Unit, test: SceneDriver.() -> Unit) {
        val scene = ImageComposeScene(width, height, coroutineContext = Dispatchers.Main.immediate) { KittyTuneTheme(content = content) }
        try { SceneDriver(scene).apply { settle(110) }.test() } finally { scene.close() }
    }

    @Test fun `every service opens from its own tile`() = withLook {
        for ((width, height) in sizes) {
            val opened = mutableListOf<String>()
            show(width, height, { ServicesStage(true, MusicApi.entries, { it == MusicApi.DEEZER }, true, {}, {}, { opened += "VK" }) { opened += it.name } }) {
                save("import-services-$width-$height")
                if (width == 1280) { hover("import-SPOTIFY"); save("import-services-hover-$height") }
                MusicApi.entries.forEach { click("import-${it.name}") }
                click("importVk")
            }
            assertEquals(MusicApi.entries.map { it.name } + "VK", opened)
        }
    }

    @Test fun `without an account there is the login and VK`() = withLook {
        for ((width, height) in sizes) {
            var login = 0
            var vk = 0
            show(width, height, { ServicesStage(false, MusicApi.entries, { false }, false, null, { login++ }, { vk++ }) { fail() } }) {
                save("import-guest-$width-$height")
                assertNull(tagged("importBack"), "In the main window the way back is the window's")
                click("importLogin")
                click("importVk")
            }
            assertEquals(1 to 1, login to vk)
        }
    }

    @Test fun `playlists and likes are picked and sent off`() = withLook { prefs ->
        for ((width, height) in sizes) {
            var started = 0
            var taken by mutableStateOf(setOf<String>())
            var likes by mutableStateOf(false)
            show(width, height, {
                SelectionStage(MusicApi.SPOTIFY, Offer(playlists, 412, taken, likes), {}, {}, {}, { taken = if (it in taken) taken - it else taken + it }, { likes = !likes },
                    { taken = if (taken.size == playlists.size) emptySet() else playlists.map { it.id }.toSet() }) { started++ }
            }) {
                click("importStart")
                assertEquals(0, started, "Nothing picked, nothing to send")
                click("importLikes")
                click("import-p1")
                assertEquals(setOf("p1") to true, taken to likes)
                settle(40)
                save("import-selection-$width-$height")
                click("importAll")
                assertEquals(playlists.size, taken.size)
                click("importStart")
            }
            assertEquals(1, started)
        }
        prefs.setThemeMode(AppThemeMode.LIGHT)
        show(1280, 720, { SelectionStage(MusicApi.APPLE_MUSIC, Offer(playlists, 8, setOf("p0", "p2", "p3"), false, error = "boom", retryAfter = 30), {}, {}, {}, {}, {}, {}, {}) }) { save("import-selection-light") }
    }

    @Test fun `a shelf that is filling, empty or out of reach says so`() = withLook {
        var retried = 0
        for ((name, offer) in listOf("loading" to Offer(emptyList(), 0, emptySet(), false, loading = true), "empty" to Offer(emptyList(), 0, emptySet(), false), "error" to Offer(emptyList(), 0, emptySet(), false, error = "HTTP 502"))) {
            show(1280, 720, { SelectionStage(MusicApi.TIDAL, offer, {}, {}, { retried++ }, {}, {}, {}, {}) }) {
                save("import-shelf-$name")
                assertEquals(name == "error", tagged("importRetry") != null)
                if (name == "error") click("importRetry")
            }
        }
        assertEquals(1, retried)
    }

    @Test fun `the wait, the crossing and the arrival`() = withLook { prefs ->
        for ((width, height) in sizes) {
            show(width, height, { SignInStage(MusicApi.SPOTIFY, {}) {} }) { save("import-signin-$width-$height") }
            var phase by mutableStateOf(TransferPhase.STARTING)
            var progress by mutableStateOf(0)
            var done = 0
            show(width, height, { TransferStage(phase, MusicApi.DEEZER, progress, null, {}) { done++ } }) {
                phase = TransferPhase.SYNCING
                progress = 64
                settle(160)
                save("import-transfer-$width-$height")
                phase = TransferPhase.DONE
                settle(70)
                save("import-done-$width-$height")
                settle(60)
                click("importDone")
            }
            assertEquals(1, done)
        }
        show(1280, 720, { TransferStage(TransferPhase.ERROR, MusicApi.BOOMPLAY, 0, "authentication_required", {}) {} }) { save("import-broken") }
        prefs.setThemeMode(AppThemeMode.LIGHT)
        show(1280, 720, { TransferStage(TransferPhase.SYNCING, MusicApi.TIDAL, 38, null, {}) {} }) { settle(160); save("import-transfer-light") }
        show(1280, 720, { ServicesStage(true, MusicApi.entries, { it == MusicApi.SPOTIFY }, false, {}, {}, {}) {} }) { save("import-services-light") }
    }

    @Test fun `the VK window renders`() = withLook {
        show(620, 360, { VkImportCard({}) }) { save("import-vk") }
    }

    @Test fun `words read on every service's colour`() =
        MusicApi.entries.forEach { assertTrue(contrast(it.visual().color, inkOn(it.visual().color)) >= SEEN, it.name) }
}
