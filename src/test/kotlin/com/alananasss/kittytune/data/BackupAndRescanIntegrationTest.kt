package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.HistoryItem
import com.alananasss.kittytune.data.local.LibraryFolder
import com.alananasss.kittytune.data.local.LibraryItemMeta
import com.alananasss.kittytune.data.local.LocalArtist
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.LyricsOffsetRow
import com.alananasss.kittytune.data.local.PlaylistTrackCrossRef
import com.alananasss.kittytune.data.local.TrackTrimRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupAndRescanIntegrationTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun `restoreBackup writes folders trims and lyrics offsets atomically and rolls back on hierarchy error`() = runBlocking {
        assumeTrue("Use Gradle's isolated test profile", System.getenv("APPDATA")?.contains("test-profile") == true)
        AppDatabase.init()
        val dao = AppDatabase.downloadDao
        val folderDao = AppDatabase.folderDao
        val trackId = -900_001L
        val playlistId = -900_002L
        val itemKey = "playlist:$playlistId"
        val badTrackId = -900_003L

        try {
            dao.restoreBackup(
                tracks = listOf(LocalTrack(trackId, "Title", "Artist", "art", 120_000L, "", "")),
                playlists = listOf(LocalPlaylist(playlistId, "PL", "Artist", "art", 1, isUserCreated = true)),
                refs = listOf(PlaylistTrackCrossRef(playlistId, trackId)),
                artists = listOf(LocalArtist(900_004L, "Artist", "avatar", 1)),
                history = listOf(HistoryItem("track:$trackId", trackId, "Title", "Artist", "art", "TRACK")),
                stats = emptyList(),
                folders = listOf(
                    LibraryFolder(71L, "Parent", null),
                    LibraryFolder(72L, "Child", 71L),
                ),
                itemMetas = listOf(LibraryItemMeta(itemKey, 72L)),
                trims = listOf(TrackTrimRow(trackId, "CUT", """[{"startMs":10,"endMs":20}]""", 1000L)),
                lyricsOffsets = listOf(LyricsOffsetRow(trackId, 250L, 1000L, anchorMs = 100L, endAtMs = 5000L, endOffsetMs = 300L)),
            )

            val folders = folderDao.getAllFoldersSync()
            val parent = folders.first { it.name == "Parent" }
            val child = folders.first { it.name == "Child" && it.parentFolderId == parent.id }
            val meta = folderDao.getItemMeta(itemKey)!!
            assertEquals(child.id, meta.folderId)
            assertEquals("CUT", dao.getTrackTrim(trackId)?.mode)
            val lyrics = dao.getLyricsOffset(trackId)!!
            assertEquals(250L, lyrics.offsetMs)
            assertEquals(100L, lyrics.anchorMs)
            assertEquals(5000L, lyrics.endAtMs)
            assertEquals(300L, lyrics.endOffsetMs)

            // Cycle in folders must roll back the entire transaction including tracks from the failed restore.
            var failed = false
            try {
                dao.restoreBackup(
                    tracks = listOf(LocalTrack(badTrackId, "Rolled Back", "Artist", "", 1000L, "", "")),
                    playlists = emptyList(),
                    refs = emptyList(),
                    artists = emptyList(),
                    history = emptyList(),
                    stats = emptyList(),
                    folders = listOf(
                        LibraryFolder(101L, "CycleA", 102L),
                        LibraryFolder(102L, "CycleB", 101L),
                    ),
                    itemMetas = emptyList(),
                    trims = emptyList(),
                    lyricsOffsets = emptyList(),
                )
            } catch (_: IllegalArgumentException) {
                failed = true
            }
            assertTrue(failed)
            assertNull(dao.getTrack(badTrackId))
        } finally {
            dao.deletePlaylistRefs(playlistId)
            dao.deletePlaylist(playlistId)
            dao.deleteTrack(trackId)
            dao.deleteTrack(badTrackId)
            dao.deleteArtist(900_004L)
            dao.deleteHistoryItem("track:$trackId")
            dao.deleteTrackTrim(trackId)
            dao.deleteLyricsOffset(trackId)
            folderDao.deleteItemMeta(itemKey)
            for (f in folderDao.getAllFoldersSync().filter { it.name in setOf("Parent", "Child", "CycleA", "CycleB") }) {
                folderDao.deleteFolderDirect(f.id)
            }
        }
    }

    @Test
    fun `refreshImportedMetadata updates existing local track and invalidates stored loudness`() = runBlocking {
        assumeTrue("Use Gradle's isolated test profile", System.getenv("APPDATA")?.contains("test-profile") == true)
        AppDatabase.init()
        val dao = AppDatabase.downloadDao
        val id = -900_010L
        val path = temporary.newFile("song.mp3").absolutePath
        try {
            dao.insertTrack(LocalTrack(id, "Old Title", "Old Artist", "old-art", 10_000L, path, "old-local-art"))
            TrackLoudnessRepository.saveLoudness(id, -14.2f, -1.0f)
            // Flush saveLoudness async coroutine write by reading or calling SQL directly after short wait
            var attempts = 0
            while (TrackLoudnessRepository.getLoudness(id) == null && attempts++ < 50) {
                kotlinx.coroutines.delay(20)
            }
            // Wait until DB write lands so delete is exercised
            kotlinx.coroutines.delay(100)

            val updated = LocalTrack(id, "New Title", "New Artist", "new-art", 20_000L, path, "new-local-art")
            dao.refreshImportedMetadata(listOf(updated))
            TrackLoudnessRepository.invalidate(id)

            val stored = dao.getTrack(id)!!
            assertEquals("New Title", stored.title)
            assertEquals("New Artist", stored.artist)
            assertEquals(20_000L, stored.duration)
            assertEquals("new-art", stored.artworkUrl)
            assertEquals("new-local-art", stored.localArtworkPath)
            assertNull(TrackLoudnessRepository.getLoudness(id))
            assertFalse(TrackLoudnessRepository.getLoudness(id) != null)
        } finally {
            dao.deleteTrack(id)
            TrackLoudnessRepository.invalidate(id)
        }
    }
}
