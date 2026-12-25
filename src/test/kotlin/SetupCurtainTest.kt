import androidx.compose.ui.ImageComposeScene
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.alananasss.kittytune.AppRouter
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.*
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.theme.KittyTuneTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeFalse
import org.junit.Test
import kotlin.test.*

class SetupCurtainTest {
    /** The whole way: a first launch, every page, then the home page behind the curtain. */
    @Test fun `finishing the setup covers it, builds the home page unseen and opens on it`() = runBlocking<Unit>(Dispatchers.Main) {
        assumeFalse(TokenManager.hasAccessToken())
        val saved = Prefs.snapshot()
        val language = Strings.appLanguage
        val guest = TokenManager.isGuestMode()
        val store = ViewModelStore()
        try {
            Prefs.restore(emptyMap())
            val prefs = PlayerPreferences()
            prefs.setAutoUpdateEnabled(false)
            prefs.setAppLanguage(AppLanguage.FRENCH)
            prefs.setThemeMode(AppThemeMode.DARK)
            prefs.setKeyColor(0xFF1565C0.toInt())
            TokenManager.setGuestMode(true)
            AppDatabase.init()
            val player = ViewModelProvider.create(store, viewModelFactory { initializer { PlayerViewModel(Application()) } })[PlayerViewModel::class]
            val scene = ImageComposeScene(1280, 900, coroutineContext = Dispatchers.Main.immediate) { KittyTuneTheme { AppRouter(player) } }
            try {
                SceneDriver(scene).run {
                    settle()
                    assertNull(tagged("setupCurtain"))
                    var pages = 0
                    while (tagged("setupProtected") == null && pages++ < 12) click("setupNext")
                    click("setupNext")
                    settle(120)
                    prefs.setMiniPlayerEnabled(true)
                    press("setupNext")
                    settle(2)
                    assertNotNull(tagged("setupCurtain"))
                    assertNotNull(tagged("setupFrame"), "The setup stays until it is covered")
                    var frame = 0
                    var gone = -1
                    while (tagged("setupCurtain") != null && frame < 400) {
                        if (frame % 8 == 0) save("curtain-%02d".format(frame / 8)) else settle(1)
                        if (gone < 0 && tagged("setupFrame") == null) gone = frame
                        frame++
                    }
                    println("CURTAIN: setup gone at frame $gone, over at frame $frame")
                    assertTrue(gone in 30..70, "Covered first: $gone")
                    assertTrue(frame < 200, "Over in about two seconds: $frame")
                    assertNull(tagged("setupFrame"))
                    assertTrue(prefs.getHasCompletedSetup())
                    assertTrue(player.isMiniPlayerVisible, "What was chosen in the setup is already in use")
                    settle(30)
                    save("curtain-home")
                }
            } finally { scene.close() }
        } finally {
            store.clear()
            TokenManager.setGuestMode(guest)
            Prefs.restore(saved)
            Strings.appLanguage = language
        }
    }
}
