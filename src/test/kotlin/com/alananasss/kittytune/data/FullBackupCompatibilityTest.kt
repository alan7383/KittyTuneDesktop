package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.local.LibraryFolder
import com.alananasss.kittytune.data.local.LibraryItemMeta
import com.alananasss.kittytune.data.local.TrackTrimRow
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FullBackupCompatibilityTest {
    @Test
    fun oldBackupsKeepNewFieldsAbsent() {
        val data = Gson().fromJson(
            """{"version":1,"localTracks":[],"localPlaylists":[],"playlistRefs":[],"savedArtists":[],"history":[],"likedTracks":[],"achievements":{},"playerPrefs":{}}""",
            FullBackupData::class.java,
        )
        assertNull(data.folders)
        assertNull(data.trims)
        assertNull(data.lyricsOffsets)
        assertNull(data.likedPlaylistIds)
    }

    @Test
    fun customizationsSurviveSerialization() {
        val data = FullBackupData(
            localTracks = emptyList(),
            localPlaylists = emptyList(),
            playlistRefs = emptyList(),
            savedArtists = emptyList(),
            history = emptyList(),
            likedTracks = emptyList(),
            playerPrefs = emptyMap(),
            folders = listOf(LibraryFolder(71, "Parent"), LibraryFolder(72, "Child", 71)),
            itemMetas = listOf(LibraryItemMeta("playlist:3", 72)),
            trims = listOf(TrackTrimRow(3, "CUT", """[{"startMs":5,"endMs":10}]""", 123L)),
            lyricsOffsets = mapOf("3" to "100,0,,"),
            likedPlaylistIds = setOf(3L),
        )
        val restored = Gson().fromJson(Gson().toJson(data), FullBackupData::class.java)
        assertEquals(data.folders, restored.folders)
        assertEquals(data.itemMetas, restored.itemMetas)
        assertEquals(data.trims, restored.trims)
        assertEquals(data.lyricsOffsets, restored.lyricsOffsets)
        assertEquals(data.likedPlaylistIds, restored.likedPlaylistIds)
    }
}
