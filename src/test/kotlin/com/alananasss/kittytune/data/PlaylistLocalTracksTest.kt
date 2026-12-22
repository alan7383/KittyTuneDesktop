package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.PlaylistTrackCrossRef
import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** A YouTube song added to a SoundCloud playlist shows in it (issue #208). */
class PlaylistLocalTracksTest {
    /** Negative numbers stand for the songs SoundCloud does not hold. */
    private fun merge(remote: List<Int>, local: List<Int>) =
        PlaylistTrackEdits.mergeLocalTracks(remote, { it.toLong() }, local, { it.toLong() }, { it < 0 }, { it })

    @Test fun addedLastItShowsLast() = assertEquals(listOf(1, 2, 3, -9), merge(listOf(1, 2, 3), listOf(-9)))
    @Test fun keepsItsPlace() = assertEquals(listOf(1, 2, -9, 3), merge(listOf(1, 2, 3), listOf(1, 2, -9, 3)))
    @Test fun severalKeepTheirOrder() = assertEquals(listOf(1, -8, -9, 2), merge(listOf(1, 2), listOf(1, -8, -9, 2)))
    @Test fun movedFirstItShowsFirst() = assertEquals(listOf(-9, 1, 2), merge(listOf(1, 2), listOf(-9, 1, 2)))
    @Test fun anEmptyPlaylistShowsIt() = assertEquals(listOf(-9), merge(emptyList(), listOf(-9)))
    @Test fun songsSoundCloudDroppedDoNotComeBack() = assertEquals(listOf(1, -9), merge(listOf(1), listOf(1, 5, -9)))
    @Test fun nothingToAddChangesNothing() { val r = listOf(1, 2); assertSame(r, merge(r, listOf(2, 1))) }

    @Test
    fun fromTheLibrary() = runBlocking {
        val dao = AppDatabase.apply { init() }.downloadDao
        val id = 988_208L
        dao.insertPlaylist(LocalPlaylist(id, "P", "Me", "", 2, isUserCreated = true))
        dao.insertTrack(LocalTrack(988_210L, "Video", "Channel", "", 1000L, "", "", source = "youtube", permalinkUrl = "https://youtu.be/abcdefghijk"))
        dao.insertPlaylistTrackRef(PlaylistTrackCrossRef(id, 988_210L))
        try {
            val shown = DownloadManager.withLocalTracks(id, listOf(Track(1L, "One", null, 1L, null)))
            assertEquals(listOf(1L, 988_210L), shown.map { it.id })
            assertEquals("youtube", shown.last().source)
            assertEquals("https://youtu.be/abcdefghijk", shown.last().permalinkUrl)
            assertEquals(setOf(id), DownloadManager.playlistsHolding(988_210L, listOf(id, 988_209L)))
        } finally {
            dao.deletePlaylist(id); dao.deletePlaylistRefs(id); dao.deleteTrack(988_210L)
        }
    }
}
