package com.alananasss.kittytune

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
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
import com.alananasss.kittytune.audio.AudioEngine
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.AudioFileCheck
import com.alananasss.kittytune.data.DownloadHealth
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.StreamResolver
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.library.PlaylistDetailScreen
import com.alananasss.kittytune.ui.main.TrackOptionsOverlays
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.RepeatMode
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Damaged downloads and issue #208 with real songs: downloaded from SoundCloud and YouTube, damaged on disk, played.
 *
 * As a guest, so nothing is written to an account. Skipped unless `KITTYTUNE_TEST_LIVE_SERVICES=1`.
 */
class LiveDownloadsEndToEndTest {
    private companion object {
        /** One for every test, like in the app: a second one would answer each player event as well. */
        val vm by lazy { PlayerViewModel(Application()) }
    }

    private suspend fun <T> ui(block: () -> T): T = withContext(Dispatchers.Main) { block() }

    private suspend fun until(what: String, seconds: Int = 60, condition: suspend () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (!condition()) {
            if (System.currentTimeMillis() > end) throw AssertionError("never: $what (" + ui {
                "index ${vm.currentQueueIndex}, ${vm.currentTrack?.title}, playing ${MusicManager.player.isPlaying}, wanted ${vm.playWhenReady}, " +
                    "at ${MusicManager.player.currentPosition}/${MusicManager.player.duration}, uri ${MusicManager.player.currentMediaItem?.uri?.take(90)}"
            } + ")")
            delay(100)
        }
        println("[live] ok: $what")
    }

    private fun youtube(query: String): List<Track> {
        StreamResolver.init()
        val service = org.schabi.newpipe.extractor.ServiceList.YouTube
        return org.schabi.newpipe.extractor.search.SearchInfo.getInfo(service, service.searchQHFactory.fromQuery(query, listOf("videos"), ""))
            .relatedItems.filterIsInstance<org.schabi.newpipe.extractor.stream.StreamInfoItem>()
            .filter { it.duration in 60..400 }
            .map {
                Track(it.url.hashCode().toLong(), it.name, null, it.duration * 1000L, User(0L, it.uploaderName ?: "YouTube", null),
                    permalinkUrl = it.url, source = "youtube")
            }
    }

    private suspend fun soundCloud(query: String, count: Int): List<Track> =
        RetrofitClient.create().searchTracks(query, limit = 40).collection
            .filter { (it.durationMs ?: 0L) in 60_000L..500_000L && it.policy != "BLOCK" && it.policy != "SNIP" }.take(count)

    private suspend fun download(track: Track): File {
        DownloadManager.downloadTrack(track)
        until("downloaded ${track.source} ${track.id} ${track.title}", 120) { DownloadManager.getLocalTrack(track.id)?.localAudioPath?.isNotEmpty() == true }
        return File(DownloadManager.getLocalTrack(track.id)!!.localAudioPath).also {
            assertTrue("it plays", AudioFileCheck.canPlay(it))
            println("[live] ${it.name}: ${it.length() / 1024} KB")
        }
    }

    private suspend fun playing(index: Int, track: Track) = ui {
        vm.currentQueueIndex == index && vm.currentTrack?.id == track.id && MusicManager.player.isPlaying && MusicManager.player.currentPosition > 500
    }

    private fun live(test: suspend () -> Unit) {
        assumeTrue("set KITTYTUNE_TEST_LIVE_SERVICES=1 to run", System.getenv("KITTYTUNE_TEST_LIVE_SERVICES") == "1")
        runBlocking {
            com.alananasss.kittytune.utils.Logger.isDebug = true
            AppDatabase.init()
            DownloadManager.init()
            val prefs = Prefs.snapshot()
            val language = Strings.appLanguage
            val closing = AppInstance.isShuttingDown
            val dir = Files.createTempDirectory("kt-live").toFile()
            try {
                Prefs.restore(emptyMap())
                Strings.appLanguage = "en"
                AppInstance.isShuttingDown = false
                TokenManager.setGuestMode(true)
                PlayerPreferences().saveDownloadLocation(dir.absolutePath)
                PlayerPreferences().setCrossfadeEnabled(false)
                ui { vm }
                ui {
                    val shared = MusicManager.player
                    val engine = shared.javaClass.getDeclaredMethod("createEngine").apply { isAccessible = true }.invoke(shared) as AudioEngine
                    shared.activeEngine.release()
                    shared.activeEngine = engine
                    shared.javaClass.getDeclaredMethod("bindEngine", AudioEngine::class.java).apply { isAccessible = true }.invoke(shared, engine)
                }
                val restoring = PlayerViewModel::class.java.getDeclaredField("isRestoringSession").apply { isAccessible = true }
                until("session restored") { ui { !restoring.getBoolean(vm) } }
                ui { vm.repeatMode = RepeatMode.NONE; MusicManager.setVolume(0f) }
                test()
            } finally {
                ui { MusicManager.stop() }
                AppDatabase.downloadDao.getAllTracksList().forEach { AppDatabase.downloadDao.deleteTrack(it.id) }
                Prefs.restore(prefs)
                Strings.appLanguage = language
                AppInstance.isShuttingDown = closing
                dir.deleteRecursively()
            }
        }
    }

    @Test
    fun pickedSongsOfAListCanBePausedResumedAndStopped() = live {
        val list = soundCloud("indie rock original song", 12)
        assertTrue("found ${list.size}", list.size >= 10)
        val id = DownloadManager.LIKES_BATCH_ID
        suspend fun saved() = list.map { it.id }.filter { DownloadManager.getLocalTrack(it)?.localAudioPath?.isNotEmpty() == true }.toSet()

        val picked = list.take(6)
        DownloadManager.downloadBatch(picked, id, "Liked tracks")
        DownloadManager.pauseBatch(id)
        until("the songs in flight finish and the pause holds", 120) { DownloadManager.batches.value[id]?.running?.isEmpty() == true }
        val whilePaused = saved()
        delay(2_000)
        assertEquals(whilePaused, saved())
        assertTrue("$whilePaused", whilePaused.size <= 4)
        DownloadManager.resumeBatch(id)
        until("the rest downloads after resuming", 180) { !DownloadManager.isPlaylistDownloading(id) }
        assertEquals("only the picked ones", picked.map { it.id }.toSet(), saved())

        DownloadManager.downloadBatch(list.drop(6), id, "Liked tracks")
        until("the next ones start") { DownloadManager.batches.value[id]?.running?.isNotEmpty() == true }
        DownloadManager.cancelBatch(id)
        assertFalse(DownloadManager.isPlaylistDownloading(id))
        until("nothing is left running", 20) { list.none { DownloadManager.isTrackDownloading(it.id) } && DownloadManager.downloadProgress.value.isEmpty() }
        val stopped = saved()
        delay(3_000)
        assertEquals("nothing more after stopping", stopped, saved())
        assertTrue("what was saved stays", stopped.containsAll(picked.map { it.id }))
    }

    @Test
    fun damagedDownloadsPlayAndDeletingOneKeepsTheQueue() = live {
        val (sc, scCut) = soundCloud("indie rock original song", 2)
        // The id comes from the address, so about half of them are negative, like those of the user's own files.
        val found = listOf("daft punk around the world", "queen bohemian rhapsody", "coldplay yellow").flatMap(::youtube)
        val yt = found.first { it.id < 0 }
        val ytCut = found.first { it.id > 0 }
        val files = listOf(sc, yt, scCut, ytCut).associateWith { download(it) }

        // Four ways a file goes bad: rubbish, emptied, and cut half way, once for each service.
        files.getValue(sc).writeBytes(ByteArray(60_000) { 9 })
        files.getValue(yt).writeBytes(ByteArray(0))
        listOf(scCut, ytCut).forEach { t -> java.io.RandomAccessFile(files.getValue(t), "rw").use { it.setLength(it.length() / 2) } }

        val queue = listOf(sc, yt, scCut, ytCut, sc)
        ui { vm.playPlaylist(queue, 0) }
        until("the rubbish SoundCloud download plays, streamed") { playing(0, sc) }
        assertFalse(ui { MusicManager.player.currentMediaItem?.uri == files.getValue(sc).absolutePath })
        until("and is downloaded again behind it", 120) {
            !DownloadHealth.isBroken(sc.id) && AudioFileCheck.canPlay(File(DownloadManager.getLocalTrack(sc.id)!!.localAudioPath))
        }
        ui { vm.playNext() }
        until("the emptied YouTube download plays, streamed") { playing(1, yt) }

        for ((index, track) in listOf(2 to scCut, 3 to ytCut)) {
            ui { vm.playNext() }
            until("the ${track.source} download cut half way starts") { playing(index, track) }
            val duration = track.durationMs!!
            ui { MusicManager.player.seekTo(duration / 2 - 6_000) }
            until("and plays past the cut (${duration / 2000} s)", 90) {
                ui { vm.currentQueueIndex == index && MusicManager.player.isPlaying && MusicManager.player.currentPosition > duration / 2 + 6_000 }
            }
        }

        // The song now playing for the second time is a good download again.
        ui { vm.playNext() }
        until("the repaired download plays from its file") {
            playing(4, sc) && ui { MusicManager.player.currentMediaItem?.uri } == DownloadManager.getLocalTrack(sc.id)?.localAudioPath
        }
        ui { vm.playPlaylist(listOf(sc, yt, sc, ytCut), 0) }
        until("the queue with the same song twice plays") { playing(0, sc) }
        DownloadManager.deleteTrack(sc.id)
        until("the download is deleted") { DownloadManager.getLocalTrack(sc.id) == null }
        delay(1_500)
        assertEquals(listOf(sc.id, yt.id, sc.id, ytCut.id), ui { vm.queueState.map { it.id } })
        assertTrue("the song goes on", playing(0, sc))
        ui { MusicManager.player.seekTo(MusicManager.player.duration - 2_500) }
        until("then comes the next song, not the same one") { playing(1, yt) }
        ui { vm.playNext() }
        until("and the deleted download streams when its turn comes") { playing(2, sc) }
    }

    @Test
    fun aYoutubeSongShowsInASoundCloudPlaylistAndCanBeRemovedFromIt() = live {
        val api = RetrofitClient.create()
        val playlist = api.searchPlaylistsMobile("my favourite songs", limit = 50).collection.first { (it.trackCount ?: 0) in 3..40 }
        val id = playlist.urn!!.substringAfterLast(':').toLong()
        val song = youtube("daft punk around the world").first()
        println("[live] playlist $id '${playlist.title}' (${playlist.trackCount}) + '${song.title}'")
        val row = LocalPlaylist(id, playlist.title ?: "p", "x", "", playlist.trackCount ?: 0, isUserCreated = true)
        DownloadManager.removeTrackFromPlaylist(id, song.id)
        until("a clean start") { !DownloadManager.isTrackInPlaylist(id, song.id) }
        AppDatabase.downloadDao.insertPlaylist(row)

        screen({ PlaylistDetailScreen(id.toString(), {}, {}, vm) }) { shown -> until("the playlist opens without the song", 40) { shown(playlist.title!!) }; assertFalse(shown(song.title!!)) }

        ui { vm.addToPlaylist(id, song, row.title) }
        until("the song is added") { DownloadManager.isTrackInPlaylist(id, song.id) }
        repeat(2) { visit ->
            screen({ PlaylistDetailScreen(id.toString(), {}, {}, vm) }) { shown -> until("visit ${visit + 1}: the YouTube song shows in it", 40) { shown(song.title!!) } }
        }

        // Downloading it looked like a fix, until the download went away.
        download(song)
        screen({ PlaylistDetailScreen(id.toString(), {}, {}, vm) }) { shown -> until("it shows once downloaded", 40) { shown(song.title!!) } }
        DownloadManager.deleteTrack(song.id)
        until("the download is deleted") { DownloadManager.getLocalTrack(song.id)?.localAudioPath.isNullOrEmpty() }
        screen({ PlaylistDetailScreen(id.toString(), {}, {}, vm) }) { shown -> until("it still shows without the download", 40) { shown(song.title!!) } }

        // "Already added, and no way to take it out": the add dialog now says so and does it.
        ui { vm.userPlaylists.clear(); vm.userPlaylists.add(row); vm.trackForMenu = song; vm.showAddToPlaylistSheet = true; vm.userPlaylists.clear(); vm.userPlaylists.add(row) }
        screen({ TrackOptionsOverlays(vm) }, tap = str("menu_remove")) { shown ->
            until("the dialog removes it") { !DownloadManager.isTrackInPlaylist(id, song.id) }
            until("and no longer offers to") { !shown(str("menu_remove")) }
        }
        screen({ PlaylistDetailScreen(id.toString(), {}, {}, vm) }) { shown -> until("the playlist opens", 40) { shown(playlist.title!!) }; delay(1_000); assertFalse(shown(song.title!!)) }
    }

    /** Draws [content] like the window does and lets [check] ask what is on screen, after pressing [tap] when given. */
    private suspend fun screen(content: @androidx.compose.runtime.Composable () -> Unit, tap: String? = null, check: suspend (suspend (String) -> Boolean) -> Unit) {
        val owner = object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
        val scene = ui {
            ImageComposeScene(1200, 3600, Density(1f)) /* the song goes at the end of the list */ {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.fillMaxSize()) { content() } }
                }
            }
        }
        var time = 0L
        fun nodes(): List<SemanticsNode> {
            fun SemanticsNode.flatten(): List<SemanticsNode> = listOf(this) + children.flatMap { it.flatten() }
            return scene.semanticsOwners.flatMap { it.rootSemanticsNode.flatten() }
        }
        fun find(label: String): SemanticsNode? {
            repeat(6) { time += 17_000_000L; scene.render(time).close() }
            return nodes().firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true }
        }
        try {
            if (tap != null) {
                until("'$tap' is offered") { ui { find(tap) != null } }
                ui {
                    val action = generateSequence(find(tap)) { it.parent }.mapNotNull { it.config.getOrNull(SemanticsActions.OnClick)?.action }.firstOrNull()
                    assertNotNull(action); action!!.invoke()
                }
            }
            check { label -> ui { find(label) != null } }
            ui {
                val shot = File("build/live-e2e").apply { mkdirs() }
                time += 17_000_000L
                scene.render(time).use { image -> File(shot, "${System.currentTimeMillis()}.png").writeBytes(image.encodeToData()!!.bytes) }
            }
        } finally { ui { scene.close(); owner.viewModelStore.clear() } }
    }
}
