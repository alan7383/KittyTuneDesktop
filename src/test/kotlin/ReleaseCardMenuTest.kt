import androidx.compose.foundation.layout.Column
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.home.NewReleasePlaylistCard
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.profile.ArtistRelease
import com.alananasss.kittytune.ui.profile.ArtistReleaseStrip
import com.alananasss.kittytune.ui.profile.NewReleaseCard
import com.alananasss.kittytune.ui.profile.showArtistReleaseOptions
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A right-click on a "new release" card opens its menu and leaves what is playing alone. */
class ReleaseCardMenuTest {
    @Test fun rightClickOpensTheMenuOfEveryReleaseCard() {
        val artist = User(7L, "Artist", null)
        fun record(id: Long, title: String) = Playlist(id = id, title = title, artworkUrl = null, calculatedArtworkUrl = null, trackCount = 5, user = artist, tracks = null)
        val song = ArtistRelease.Song(Track(1L, "Strip song", null, 180_000L, artist))
        val album = ArtistRelease.Record(record(2L, "Strip album"))
        val opened = mutableListOf<String>()
        val store = ViewModelStore()
        val player = ViewModelProvider.create(store, viewModelFactory { initializer { PlayerViewModel(Application()) } })[PlayerViewModel::class]
        val scene = ImageComposeScene(900, 900) {
            SoundTuneTheme(themeMode = AppThemeMode.DARK, dynamicColor = false, keyColor = 0xFF829ADF.toInt(), colorStyle = "Expressive") {
                Column {
                    ArtistReleaseStrip(listOf(song, album), onOpen = { opened += it.title }, onOptions = player::showArtistReleaseOptions)
                    NewReleaseCard(ArtistRelease.Song(Track(3L, "Profile song", null, 180_000L, artist)), player, null, onNavigate = { opened += it })
                    NewReleasePlaylistCard(record(4L, "Explore playlist"), onClick = { opened += "Explore playlist" }, onOptions = { player.showPlaylistOptions(record(4L, "Explore playlist")) })
                }
            }
        }
        try {
            val driver = SceneDriver(scene).apply { settle() }
            fun at(title: String) = checkNotNull(driver.find { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == title } == true }) { "$title is not on screen" }.positionInRoot + Offset(4f, 4f)
            for ((title, isSong) in listOf("Strip song" to true, "Strip album" to false, "Profile song" to true, "Explore playlist" to false)) {
                player.showMenuSheet = false; player.showPlaylistMenuSheet = false
                scene.sendPointerEvent(PointerEventType.Move, at(title))
                scene.sendPointerEvent(PointerEventType.Press, at(title), button = PointerButton.Secondary)
                scene.sendPointerEvent(PointerEventType.Release, at(title), button = PointerButton.Secondary)
                driver.settle(8)
                assertEquals(title, isSong, player.showMenuSheet)
                assertEquals(title, !isSong, player.showPlaylistMenuSheet)
                assertEquals(title, if (isSong) player.trackForMenu?.title else player.playlistForMenu?.title)
            }
            assertTrue("a right-click opens nothing else: $opened", opened.isEmpty())
            assertTrue("a right-click plays nothing: ${player.queue.map { it.title }}", player.queue.none { it.title in setOf("Strip song", "Profile song") })
            player.showPlaylistMenuSheet = false
            driver.click(at("Strip song"))
            assertEquals(listOf("Strip song"), opened)
            assertFalse(player.showPlaylistMenuSheet)
        } finally { scene.close(); store.clear() }
    }
}
