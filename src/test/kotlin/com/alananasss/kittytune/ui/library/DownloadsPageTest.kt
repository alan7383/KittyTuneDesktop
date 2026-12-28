package com.alananasss.kittytune.ui.library

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.PlaylistTrackCrossRef
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The whole downloads page over a real database: the filter is applied, shown, kept for the next visit and taken off. */
class DownloadsPageTest {
    private val base = 7_700_000_000L
    private val songs = listOf("Night Drive" to "Zed", "Aurora" to "Mila", "Bloom" to "Ada")
    private val lists = listOf(
        LocalPlaylist(base + 1, "Summer mix", "Mila", "", 1, isDownloaded = true, addedAt = 400),
        LocalPlaylist(base + 2, "First Album", "Ada", "", 1, isAlbum = true, isDownloaded = true, addedAt = 300),
        LocalPlaylist(base + 3, "Zed Radio", "SoundCloud", "", 1, isDownloaded = true, addedAt = 200,
            permalinkUrl = "https://soundcloud.com/discover/sets/artist-stations:5"),
    )

    private suspend fun <T> ui(block: () -> T): T = withContext(Dispatchers.Main) { block() }

    @Test
    fun filtersTheWholePage() = runBlocking {
        AppDatabase.init()
        com.alananasss.kittytune.data.DownloadManager.init()
        val dao = AppDatabase.downloadDao
        val file = File.createTempFile("kt-song", ".mp3").apply { writeBytes(ByteArray(64)) }
        try {
            songs.forEachIndexed { i, (title, artist) -> dao.insertTrack(LocalTrack(base + 10 + i, title, artist, "", 180_000, file.absolutePath, "", 1_000L - i)) }
            lists.forEachIndexed { i, list -> dao.insertPlaylist(list); dao.insertPlaylistTrackRef(PlaylistTrackCrossRef(list.id, base + 10 + i)) }
            DownloadsChoices.clear()
            val vm = ui { PlayerViewModel(Application()) }
            page(vm) { shows, press, shot ->
                until("everything") { shows("Night Drive") && shows("Summer mix") && shows("First Album") && shows("Zed Radio") }
                shot("all")
                press(str("downloads_filter_show"))
                until("the choices") { shows(str("downloads_filter_all")) }
                press(str("lib_albums"))
                until("albums only") { shows("First Album") && !shows("Night Drive") && !shows("Summer mix") && !shows("Zed Radio") }
                shot("albums")
                press(str("lib_stations"))
                until("stations only") { shows("Zed Radio") && !shows("First Album") }
            }
            assertEquals(DownloadsFilter.STATIONS, DownloadsChoices.filter())
            page(vm) { shows, press, shot ->
                until("still the stations on the next visit") { shows("Zed Radio") && shows(str("downloads_filtered_note")) }
                assertTrue(!shows("Night Drive"))
                shot("again")
                press(str("downloads_clear_filters"))
                until("everything again") { shows("Night Drive") && shows("Summer mix") }
            }
            assertEquals(DownloadsFilter.ALL, DownloadsChoices.filter())
        } finally {
            DownloadsChoices.clear()
            lists.forEach { dao.deletePlaylistRefs(it.id); dao.deletePlaylist(it.id) }
            songs.indices.forEach { dao.deleteTrack(base + 10 + it) }
            file.delete()
        }
    }

    private suspend fun until(what: String, condition: suspend () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!condition()) {
            if (System.currentTimeMillis() > end) throw AssertionError("never: $what")
            delay(50)
        }
    }

    private suspend fun page(vm: PlayerViewModel, check: suspend (suspend (String) -> Boolean, suspend (String) -> Unit, suspend (String) -> Unit) -> Unit) {
        val owner = object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
        val scene = ui {
            ImageComposeScene(1200, 1500, Density(1f)) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    SoundTuneTheme(themeMode = AppThemeMode.DARK, dynamicColor = false, keyColor = 0xFF6382FF.toInt(), colorStyle = "Expressive") {
                        Surface(Modifier.fillMaxSize()) { PlaylistDetailScreen("downloads", {}, {}, vm) }
                    }
                }
            }
        }
        var time = 0L
        fun SemanticsNode.flatten(): List<SemanticsNode> = listOf(this) + children.flatMap { it.flatten() }
        fun find(label: String): List<SemanticsNode> {
            repeat(6) { time += 17_000_000L; scene.render(time).close() }
            return scene.semanticsOwners.flatMap { it.rootSemanticsNode.flatten() }.filter { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true ||
                    n.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(label) == true
            }
        }
        try {
            check(
                { label -> ui { find(label).isNotEmpty() } },
                { label ->
                    ui {
                        val action = find(label).firstNotNullOf { n -> generateSequence(n) { it.parent }.firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.OnClick)?.action } }
                        action()
                    }
                },
                { name ->
                    System.getenv("KT_SHOTS")?.let { dir ->
                        ui {
                            repeat(60) { time += 17_000_000L; scene.render(time).close() }
                            scene.render(time).use { image -> File(dir, "downloads-page-$name.png").writeBytes(image.encodeToData()!!.bytes) }
                        }
                    }
                },
            )
        } finally { ui { scene.close(); owner.viewModelStore.clear() } }
    }
}
