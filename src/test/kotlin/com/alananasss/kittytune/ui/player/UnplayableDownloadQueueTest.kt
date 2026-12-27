package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.audio.AudioEngine
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.domain.Track
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The queue goes on past a song that cannot be played, and does not lose the ones whose download is deleted. */
class UnplayableDownloadQueueTest {
    private val dir = Files.createTempDirectory("kt-queue").toFile()
    private val ids = listOf(-880_001L, -880_002L, -880_003L, 880_004L)

    private fun track(id: Long) = Track(id, "Track $id", null, 20_000L, null, source = if (id < 0) "local" else "youtube")

    private fun wav(file: File, seconds: Int) = file.apply {
        val rate = 8_000; val size = rate * 2 * seconds
        val b = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        b.putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(size)
        writeBytes(b.array())
    }

    private lateinit var player: PlayerViewModel

    private suspend fun state() = withContext(Dispatchers.Main) {
        "index ${player.currentQueueIndex}, playing ${MusicManager.player.isPlaying}, wanted ${player.playWhenReady}/" +
            "${MusicManager.playWhenReadyRequested}, loading ${player.isLoading}, at ${MusicManager.player.currentPosition}, " +
            "closing ${AppInstance.isShuttingDown}, repeat ${player.repeatMode}, continuous ${PlayerPreferences().getContinuousPlaybackEnabled()}, queue ${player.queueState.map { it.id }}, item ${MusicManager.player.currentMediaItem?.uri}"
    }

    private suspend fun until(what: String, condition: suspend () -> Boolean) {
        try { withTimeout(30_000) { while (!condition()) delay(50) } } catch (_: Exception) { throw AssertionError("never: $what (${state()})") }
    }

    /** Tests that end with MusicManager.releasePlayer() leave the shared player with an engine that stays silent. */
    private fun freshEngine() {
        val shared = MusicManager.player
        val engine = shared.javaClass.getDeclaredMethod("createEngine").apply { isAccessible = true }.invoke(shared) as AudioEngine
        shared.activeEngine.release()
        shared.activeEngine = engine
        shared.javaClass.getDeclaredMethod("bindEngine", AudioEngine::class.java).apply { isAccessible = true }.invoke(shared, engine)
    }

    /** The player is shared: a view model left behind by another test would answer the failure too, and stop everything. */
    @Suppress("UNCHECKED_CAST")
    private fun listeners() = MusicManager.player.javaClass.getDeclaredField("listeners").apply { isAccessible = true }
        .get(MusicManager.player) as MutableCollection<Any>

    @Test
    fun skipsWhatCannotPlayAndKeepsSongsWhoseDownloadIsDeleted() = runBlocking {
        AppDatabase.init()
        val prefs = Prefs.snapshot()
        TokenManager.setGuestMode(true)
        // Left on by the tests that close the main window, and nothing goes on playing in an app that is closing.
        val closing = AppInstance.isShuttingDown
        AppInstance.isShuttingDown = false
        val dao = AppDatabase.downloadDao
        val others = withContext(Dispatchers.Main) { listeners().toList().also { listeners().clear() } }
        player = withContext(Dispatchers.Main) { PlayerViewModel(Application()) }
        suspend fun <T> ui(block: () -> T) = withContext(Dispatchers.Main) { block() }
        val files = ids.associateWith { File(dir, "$it.wav") }
        try {
            ui(::freshEngine)
            val restoring = PlayerViewModel::class.java.getDeclaredField("isRestoringSession").apply { isAccessible = true }
            until("the session is restored") { ui { !restoring.getBoolean(player) } }
            wav(files.getValue(ids[0]), 20)
            files.getValue(ids[1]).writeBytes(ByteArray(40_000) { 9 })
            wav(files.getValue(ids[2]), 20)
            wav(files.getValue(ids[3]), 20)
            ids.forEach {
                dao.insertTrack(LocalTrack(it, "Track $it", "", "", 20_000L, files.getValue(it).absolutePath, "", source = track(it).source))
            }
            // The test profile is shared: another test may have left these set, and they change what follows a song.
            PlayerPreferences().setContinuousPlaybackEnabled(true)
            PlayerPreferences().setCrossfadeEnabled(false)
            ui {
                if (player.shuffleEnabled) player.toggleShuffle()
                while (player.repeatMode != RepeatMode.NONE) player.toggleRepeatMode()
            }
            // The song after the damaged one is the download, queued twice.
            val queue = listOf(ids[1], ids[3], ids[0], ids[3], ids[2]).map(::track)
            ui { player.playPlaylist(queue, 0) }
            until("the damaged song is skipped") { ui { player.currentQueueIndex == 1 && MusicManager.player.isPlaying } }

            DownloadManager.deleteTrack(ids[3])
            until("the download is gone") { dao.getTrack(ids[3]) == null }
            delay(500)
            assertEquals("the queue keeps both copies", queue.map { it.id }, ui { player.queueState.map { it.id } })
            assertEquals(1, ui { player.currentQueueIndex })
            until("the file open while it played goes") {
                if (files.getValue(ids[3]).exists()) ui { player.playNext(manual = false, isCrossfade = false) }
                delay(6_000)
                !files.getValue(ids[3]).exists()
            }

            // A song that really no longer exists leaves the queue, every copy of it.
            ui { MusicManager.notifyTrackDeleted(ids[3]) }
            until("both copies leave") { ui { player.queueState.none { it.id == ids[3] } } }
            assertEquals(listOf(ids[1], ids[0], ids[2]), ui { player.queueState.map { it.id } })
            assertFalse(ui { player.queueState.isEmpty() })
        } finally {
            ui { MusicManager.stop() }
            ids.forEach { dao.deleteTrack(it) }
            Prefs.restore(prefs)
            ui { listeners().addAll(others) }
            AppInstance.isShuttingDown = closing
            dir.deleteRecursively()
        }
    }
}
