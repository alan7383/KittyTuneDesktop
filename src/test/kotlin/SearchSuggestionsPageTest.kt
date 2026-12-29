import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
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
import com.alananasss.kittytune.core.DesktopBackDispatcher
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.search.RecentVisits
import com.alananasss.kittytune.data.sync.SyncPlayback
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.main.MainScreen
import com.alananasss.kittytune.ui.player.PlayerViewModel
import java.io.File
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test

/** The real window: what is typed in its search field brings up what one follows, and the keys open it. */
class SearchSuggestionsPageTest {
    private fun SemanticsNode.flatten(): List<SemanticsNode> = listOf(this) + children.flatMap { it.flatten() }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @Test
    fun typingThenTheArrowsAndEnterOpenAnArtist() = runBlocking(Dispatchers.Main) {
        val saved = Prefs.snapshot()
        val wasGuest = TokenManager.isGuestMode()
        val language = Strings.appLanguage
        val wasSyncing = SyncPlayback.enabled
        SyncPlayback.enabled = false
        val store = ViewModelStore()
        val artist = User(990_042L, "Zorblax Trio", null)
        try {
            Prefs.restore(emptyMap())
            PlayerPreferences().setAutoUpdateEnabled(false)
            TokenManager.setGuestMode(true)
            Strings.appLanguage = "en"
            AppDatabase.init()
            DownloadManager.saveArtist(artist)
            val player = ViewModelProvider.create(store, viewModelFactory { initializer { PlayerViewModel(Application()) } })[PlayerViewModel::class]
            val scene = ImageComposeScene(width = 1200, height = 750, density = Density(1f)) {
                MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.fillMaxSize()) { MainScreen(player) } }
            }
            try {
                var time = 0L
                suspend fun advance(frames: Int = 28) = repeat(frames) { time += 17_000_000L; scene.render(time).close(); delay(8) }
                fun nodes() = scene.semanticsOwners.flatMap { it.rootSemanticsNode.flatten() }
                fun card() = nodes().firstOrNull { n ->
                    n.config.getOrNull(SemanticsActions.OnClick) != null && n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } == listOf("Zorblax Trio", str("search_kind_artist"))
                }
                advance()
                val field = nodes().first { it.config.getOrNull(SemanticsActions.SetText) != null }
                field.config[SemanticsActions.RequestFocus].action!!()
                advance(5)
                field.config[SemanticsActions.SetText].action!!(AnnotatedString("zorb"))
                advance(60)
                System.getenv("KT_SHOTS")?.let { File(it, "suggest-page.png").writeBytes(scene.render(time).encodeToData(EncodedImageFormat.PNG)!!.bytes) }
                assertNotNull(card(), "On screen: " + nodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } })
                fun press(key: Key) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)); scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp)) }
                press(Key.DirectionDown)
                advance(5)
                press(Key.Enter)
                advance()
                assertTrue(RecentVisits.visits.value.any { it.title == "Zorblax Trio" }, "Enter should open what the arrows are on")
            } finally {
                scene.close()
            }
        } finally {
            store.clear()
            MusicManager.releasePlayer()
            RecentVisits.visits.value.filter { it.title == artist.username }.forEach(RecentVisits::forget)
            AppDatabase.downloadDao.deleteArtist(artist.id)
            Prefs.restore(saved)
            TokenManager.setGuestMode(wasGuest)
            Strings.appLanguage = language
            SyncPlayback.enabled = wasSyncing
        }
    }
}
