package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.PlaylistTrackCrossRef
import com.alananasss.kittytune.domain.Playlist
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** The count of one of the user's playlists is SoundCloud's, not how many of its tracks this device has met. */
class OwnPlaylistCountTest {
    private val prefs = Prefs.snapshot()
    private val dao = AppDatabase.apply { init() }.downloadDao
    private val trackIds = listOf(988_101L, 988_102L)

    private suspend fun row(id: Long, count: Int) {
        TokenManager.setGuestMode(false)
        dao.insertPlaylist(LocalPlaylist(id, "Old name", "Me", "", count, isUserCreated = true))
        // One track also on SoundCloud, one from another service that only lives here.
        dao.insertTrack(LocalTrack(trackIds[0], "A", "A", "", 1L, "", ""))
        dao.insertTrack(LocalTrack(trackIds[1], "B", "B", "", 1L, "", "", source = "youtube"))
        trackIds.forEach { dao.insertPlaylistTrackRef(PlaylistTrackCrossRef(id, it)) }
    }

    @After
    fun cleanUp() = runBlocking {
        listOf(988_001L, 988_002L, 988_003L).forEach { dao.deletePlaylist(it); dao.deletePlaylistRefs(it) }
        trackIds.forEach { dao.deleteTrack(it) }
        Prefs.restore(prefs)
    }

    @Test
    fun openingItCountsWhatSoundCloudHolds() = runBlocking {
        row(988_001L, 40)
        val remote = (1L..39L).toList() + trackIds[0]
        DownloadManager.reconcileOwnedPlaylistRefs(988_001L, remote, System.currentTimeMillis())
        assertEquals(41, dao.getPlaylist(988_001L)!!.trackCount)
    }

    @Test
    fun aRefreshTakesTheNameAndCountChangedElsewhere() = runBlocking {
        row(988_002L, 3)
        DownloadManager.refreshOwnPlaylist(Playlist(988_002L, "New name", null, null, 12, user = null))
        val updated = dao.getPlaylist(988_002L)!!
        assertEquals("New name", updated.title)
        assertEquals(13, updated.trackCount)
    }

    @Test
    fun aRefreshDoesNotUndoAnEditJustMadeHere() = runBlocking {
        row(988_003L, 3)
        PlaylistTrackEdits.withPlaylistLock(988_003L) {}
        DownloadManager.refreshOwnPlaylist(Playlist(988_003L, "Stale name", null, null, 12, user = null))
        assertEquals(3, dao.getPlaylist(988_003L)!!.trackCount)
        assertEquals("Old name", dao.getPlaylist(988_003L)!!.title)
    }
}
