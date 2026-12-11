package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.MusicManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Adding several tracks in a row to one playlist, and correcting an add from its notice. */
class QuickAddToPlaylistTest {
    private fun track(id: Long) = Track(id, "Track $id", null, 1000L, null)

    private suspend fun until(condition: suspend () -> Boolean) = withTimeout(5_000) { while (!condition()) delay(20) }

    @Test
    fun asksOnceThenReusesThePlaylistAndMovesOnChange() = runBlocking {
        AppDatabase.init()
        val prefs = Prefs.snapshot()
        TokenManager.setGuestMode(true)
        val dao = AppDatabase.downloadDao
        val first = DownloadManager.createUserPlaylist("First")
        delay(5) // local ids are timestamps
        val second = DownloadManager.createUserPlaylist("Second")
        val player = withContext(Dispatchers.Main) { PlayerViewModel(Application()) }
        suspend fun holds(playlist: Long, id: Long) = dao.getRef(playlist, id) != null
        suspend fun ui(block: () -> Unit) = withContext(Dispatchers.Main) { block() }
        try {
            ui { player.startAddToPlaylist(track(901)) }
            assertTrue("nothing to reuse yet: it asks", player.showAddToPlaylistSheet)
            ui { player.addToPlaylist(first, track(901), "First") }
            until { holds(first, 901) && player.playlistAddNotice?.track?.id == 901L }

            ui { player.startAddToPlaylist(track(902)) }
            assertFalse("the second track does not ask", player.showAddToPlaylistSheet)
            until { holds(first, 902) && player.playlistAddNotice?.track?.id == 902L }
            assertFalse(player.playlistAddNotice!!.alreadyThere)

            ui { player.changePlaylistOfNotice() }
            assertTrue(player.showAddToPlaylistSheet)
            ui { player.addToPlaylist(second, track(902), "Second") }
            until { holds(second, 902) && !holds(first, 902) }
            assertTrue("only the corrected track moves", holds(first, 901))

            // 901 is sent where it already is, then corrected: it must stay in the playlist that had it.
            ui { player.addToPlaylist(first, track(901), "First") }
            until { player.playlistAddNotice?.let { it.track.id == 901L && it.alreadyThere } == true }
            ui { player.changePlaylistOfNotice() }
            ui { player.addToPlaylist(second, track(901), "Second") }
            until { holds(second, 901) }
            delay(300)
            assertTrue("a track that was there before stays", holds(first, 901))

            // Tracks of a sheet that was closed must not go in instead of the next one.
            ui { player.prepareBulkAdd(listOf(track(903), track(904))); player.showAddToPlaylistSheet = false }
            assertEquals(null, player.tracksToAddInBulk)
        } finally {
            listOf(first, second).forEach { dao.deletePlaylist(it); dao.deletePlaylistRefs(it) }
            (901L..902L).forEach { dao.deleteTrack(it) }
            Prefs.restore(prefs)
            withContext(Dispatchers.Main) { MusicManager.releasePlayer() }
        }
    }
}
