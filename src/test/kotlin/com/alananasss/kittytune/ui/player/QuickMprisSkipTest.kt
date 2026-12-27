package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.audio.AudioEngine
import com.alananasss.kittytune.core.AppInstance
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.Prefs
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
import org.junit.Assert.assertTrue
import org.junit.Test

/** MPRIS skips sent faster than a track opens keep playing, and a paused player stays paused through them. */
class QuickMprisSkipTest {
    private val dir = Files.createTempDirectory("kt-skip").toFile()
    private val ids = listOf(-881_001L, -881_002L)

    private lateinit var player: PlayerViewModel

    private fun wav(file: File, seconds: Int) = file.apply {
        val rate = 8_000; val size = rate * 2 * seconds
        val b = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        b.putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(size)
        writeBytes(b.array())
    }

    private suspend fun <T> ui(block: () -> T) = withContext(Dispatchers.Main) { block() }

    private suspend fun until(what: String, condition: () -> Boolean) {
        try {
            withTimeout(30_000) { while (!ui(condition)) delay(50) }
        } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("never: $what")
        }
    }

    private fun loaded() = !player.isLoading && !MusicManager.isLoadingTrack

    /** Tests that end with MusicManager.releasePlayer() leave the shared player with an engine that stays silent. */
    private fun freshEngine() {
        val shared = MusicManager.player
        val engine = shared.javaClass.getDeclaredMethod("createEngine").apply { isAccessible = true }.invoke(shared) as AudioEngine
        shared.activeEngine.release()
        shared.activeEngine = engine
        shared.javaClass.getDeclaredMethod("bindEngine", AudioEngine::class.java).apply { isAccessible = true }.invoke(shared, engine)
    }

    /** The player is shared: a view model left behind by another test would answer its events too. */
    @Suppress("UNCHECKED_CAST")
    private fun listeners() = MusicManager.player.javaClass.getDeclaredField("listeners").apply { isAccessible = true }
        .get(MusicManager.player) as MutableCollection<Any>

    @Test
    fun skipsDuringALoadKeepWhatTheListenerWanted() = runBlocking {
        AppDatabase.init()
        val prefs = Prefs.snapshot()
        TokenManager.setGuestMode(true)
        val closing = AppInstance.isShuttingDown
        AppInstance.isShuttingDown = false
        val dao = AppDatabase.downloadDao
        val others = ui { listeners().toList().also { listeners().clear() } }
        player = ui { PlayerViewModel(Application()) }
        try {
            ui(::freshEngine)
            val restoring = PlayerViewModel::class.java.getDeclaredField("isRestoringSession").apply { isAccessible = true }
            until("the session is restored") { !restoring.getBoolean(player) }
            ids.forEach {
                val file = wav(File(dir, "$it.wav"), 60)
                dao.insertTrack(LocalTrack(it, "Track $it", "", "", 60_000L, file.absolutePath, "", source = "local"))
            }
            PlayerPreferences().setCrossfadeEnabled(false)
            ui {
                if (player.shuffleEnabled) player.toggleShuffle()
                while (player.repeatMode != RepeatMode.ONE) player.toggleRepeatMode()
                player.playPlaylist(ids.map { Track(it, "Track $it", null, 60_000L, null, source = "local") }, 0)
            }
            until("the first track plays") { loaded() && player.isPlaying }

            // One block on the main thread: the second command always lands before the first one's track opens.
            ui {
                player.mprisNext()
                assertFalse("the skip is still loading", player.isPlaying)
                player.mprisPrevious()
                assertTrue("still meant to play", player.playWhenReady && MusicManager.playWhenReadyRequested)
            }
            delay(300)
            ui { player.mprisPrevious() }
            until("the first track plays again") { loaded() && player.isPlaying && MusicManager.player.isPlaying }
            assertEquals(0, ui { player.currentQueueIndex })

            // Paused while the skip loads: the next one must not start playback.
            ui {
                player.mprisNext()
                player.pause()
                player.mprisPrevious()
            }
            until("the paused skip is loaded", ::loaded)
            delay(300)
            ui {
                assertEquals(0, player.currentQueueIndex)
                assertFalse(player.playWhenReady || player.isPlaying || MusicManager.player.isPlaying)
            }

            // Paused before any skip.
            ui {
                player.mprisNext()
                player.mprisPrevious()
                player.mprisNext()
            }
            until("the last paused skip is loaded", ::loaded)
            delay(300)
            ui {
                assertEquals(1, player.currentQueueIndex)
                assertFalse(player.playWhenReady || player.isPlaying || MusicManager.player.isPlaying)
            }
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
