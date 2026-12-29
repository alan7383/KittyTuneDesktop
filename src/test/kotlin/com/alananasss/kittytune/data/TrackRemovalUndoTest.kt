package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.PlaylistTrackCrossRef
import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

/** A real removal from a playlist of this device, undone. */
class TrackRemovalUndoTest {
    private val playlist = -990_077L
    private val ids = listOf(-990_101L, -990_102L, -990_103L)

    private suspend fun order() = AppDatabase.downloadDao.getTracksForPlaylistSync(playlist).map { it.id }
    private suspend fun count() = AppDatabase.downloadDao.getPlaylist(playlist)?.trackCount

    @Test
    fun theTrackIsBackInItsPlace() = runBlocking {
        AppDatabase.init()
        val dao = AppDatabase.downloadDao
        try {
            dao.insertPlaylist(LocalPlaylist(playlist, "Undo", "Me", "", 3, isUserCreated = true))
            ids.forEachIndexed { i, id ->
                dao.insertTrack(LocalTrack(id = id, title = "T$i", artist = "A", artworkUrl = "", duration = 1000L, localAudioPath = "", localArtworkPath = ""))
                dao.insertPlaylistTrackRef(PlaylistTrackCrossRef(playlist, id, 1_000L + i))
            }
            assertEquals(ids, order())

            val removal = DownloadManager.removeTrackFromPlaylist(playlist, ids[1])
            withTimeout(10_000) { removal.job.join() }
            assertEquals(listOf(ids[0], ids[2]), order())
            assertEquals(2, count())

            val back = async(start = CoroutineStart.UNDISPATCHED) { DownloadManager.trackPutBack.first { it.playlistId == playlist } }
            DownloadManager.undoTrackRemoval(removal, Track(ids[1], "T1", null, 1000L, null))
            assertEquals(ids, withTimeout(10_000) { back.await() }.order)
            withTimeout(10_000) { while (PlaylistTrackEdits.pendingAdds(playlist).isNotEmpty()) delay(5) }
            assertEquals(ids, order())
            assertEquals(3, count())

            // Undone before the removal had time to end.
            DownloadManager.undoTrackRemoval(DownloadManager.removeTrackFromPlaylist(playlist, ids[0]), Track(ids[0], "T0", null, 1000L, null))
            withTimeout(10_000) { while (PlaylistTrackEdits.pendingAdds(playlist).isNotEmpty()) delay(5) }
            assertEquals(ids, order())
            assertEquals(3, count())
        } finally {
            dao.deletePlaylistRefs(playlist)
            dao.deletePlaylist(playlist)
            ids.forEach { dao.deleteTrack(it) }
        }
    }
}
