package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.data.network.RelatedLikersGraphQl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadDaoDownloadedPlaylistsTest {
    @Test
    fun `getDownloadedPlaylists returns flagged and partially downloaded playlists once ordered by addedAt`() = runBlocking {
        AppDatabase.init()
        val dao = AppDatabase.downloadDao
        val base = 9_900_000_000_000L
        val plFlagged = base + 1
        val plPartial = base + 2
        val plRemoteOnly = base + 3
        val tDownloaded1 = base + 101
        val tDownloaded2 = base + 102
        val tRemoteOnly = base + 103

        try {
            dao.insertTrack(LocalTrack(tDownloaded1, "D1", "A", "", 1000L, "/tmp/d1.mp3", ""))
            dao.insertTrack(LocalTrack(tDownloaded2, "D2", "A", "", 1000L, "/tmp/d2.mp3", ""))
            dao.insertTrack(LocalTrack(tRemoteOnly, "R1", "A", "", 1000L, "", ""))

            dao.insertPlaylist(LocalPlaylist(plFlagged, "Flagged", "A", "", 0, addedAt = 100L, isDownloaded = true))
            dao.insertPlaylist(LocalPlaylist(plPartial, "Partial", "A", "", 2, addedAt = 300L, isDownloaded = false))
            dao.insertPlaylist(LocalPlaylist(plRemoteOnly, "RemoteOnly", "A", "", 1, addedAt = 500L, isDownloaded = false))

            // Two downloaded tracks in the same unflagged playlist must still return that playlist once.
            dao.insertPlaylistTrackRef(PlaylistTrackCrossRef(plPartial, tDownloaded1, addedAt = 10L))
            dao.insertPlaylistTrackRef(PlaylistTrackCrossRef(plPartial, tDownloaded2, addedAt = 20L))
            dao.insertPlaylistTrackRef(PlaylistTrackCrossRef(plRemoteOnly, tRemoteOnly, addedAt = 30L))

            val ids = dao.getDownloadedPlaylists().first()
                .map { it.id }
                .filter { it in setOf(plFlagged, plPartial, plRemoteOnly) }
            assertEquals(listOf(plPartial, plFlagged), ids)
        } finally {
            dao.deletePlaylistRefs(plFlagged)
            dao.deletePlaylistRefs(plPartial)
            dao.deletePlaylistRefs(plRemoteOnly)
            dao.deletePlaylist(plFlagged)
            dao.deletePlaylist(plPartial)
            dao.deletePlaylist(plRemoteOnly)
            dao.deleteTrack(tDownloaded1)
            dao.deleteTrack(tDownloaded2)
            dao.deleteTrack(tRemoteOnly)
        }
        Unit
    }

    @Test
    fun `related likers graphql query only requests fields used by client`() {
        val query = RelatedLikersGraphQl.request(listOf("soundcloud:tracks:42")).query
        assertTrue(query.contains("urn"))
        assertTrue(query.contains("username"))
        assertTrue(query.contains("avatarUrl"))
        assertTrue(query.contains("verified"))
        assertFalse(query.contains("firstName"))
        assertFalse(query.contains("followersCount"))
        assertFalse(query.contains("description"))
    }
}
