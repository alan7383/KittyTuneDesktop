package com.alananasss.kittytune.ui.library

import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LibraryFolder
import com.alananasss.kittytune.data.local.LibraryItemMeta
import com.alananasss.kittytune.data.local.LocalArtist
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun upload(id: Long, title: String? = "Track $id", sharing: String? = null) =
    Track(id, title, null, 1000, User(7, "Author ${id % 3}", null), sharing = sharing)

class LibraryPresentationTest {
    @Test
    fun keepsDesktopAlbumMetadataPinsAndFolderCounts() = runBlocking {
        val folder = LibraryFolder(8L, "Mixes")
        val local = LibraryItem.PlaylistItem(Playlist(9L, "Jazz", null, null, 0, user = User(0L, "Local", null)), 3L)
        val online = local.copy(playlist = local.playlist.copy(isAlbum = true))
        val artist = LibraryItem.ArtistItem(LocalArtist(11L, "Artist", "", 0, 4L), 4L)
        val metas = mapOf(
            local.key to LibraryItemMeta(local.key, folderId = folder.id),
            artist.key to LibraryItemMeta(artist.key, isPinned = true),
        )

        val all = LibraryBuildRequest(listOf(online), listOf(local), listOf(artist),
            listOf(folder), metas, emptySet()).build()
        assertEquals(1, all.filterIsInstance<LibraryItem.FolderItem>().single().playlistCount)
        assertTrue(all.filterIsInstance<LibraryItem.PlaylistItem>().single().playlist.isRealAlbum)

        val root = LibraryDisplayRequest(all, metas, emptySet(), null, "", null,
            OwnershipFilter.ALL, LibrarySortOption.RECENTS, true, null, null).select()
        assertEquals(listOf(artist.key, "folder_8"), root.map { it.key })
        val albums = LibraryDisplayRequest(all, metas, emptySet(), folder.id, "", LibraryFilter.ALBUMS,
            OwnershipFilter.ALL, LibrarySortOption.RECENTS, true, null, null).select()
        assertEquals(listOf(local.key), albums.map { it.key })
    }

    @Test
    fun coverLookupBatchesIdsAndPreservesEmptyAndMissingPaths() = runBlocking {
        AppDatabase.init()
        val dao = AppDatabase.downloadDao
        val ids = listOf(-220_001L, -220_901L, -220_902L)
        try {
            dao.insertPlaylists(ids.zip(listOf("/tmp/cover.jpg", "", null)).map { (id, path) ->
                LocalPlaylist(id, "Cover fixture", "", "", 0, localCoverPath = path)
            })
            val missing = -221_000L
            val lookup = dao.getPlaylistCoverPaths((-220_902L..-220_001L).reversed() + ids + missing)
            assertEquals(mapOf(ids[0] to "/tmp/cover.jpg", ids[1] to "", ids[2] to null), lookup)
            assertTrue(dao.getPlaylistCoverPaths(emptyList()).isEmpty())
        } finally {
            ids.forEach { dao.deletePlaylist(it) }
        }
    }

    @Test
    fun uploadSelectionAndLateRestoreRespectEditsAndDeletions() = runBlocking {
        val state = LibraryUploadsState()
        state.update(upload(1, "Edited"))
        state.delete(2)
        assertTrue(state.restore(listOf(upload(1), upload(2), upload(3, "Private", "private"))))
        val public = LibraryUploadsRequest(state.tracks, "", UploadsPrivacyFilter.PUBLIC, UploadsSortOption.TITLE)
        assertEquals(listOf(upload(1, "Edited")), public.select())
    }

    @Test
    fun onlyWhatIsDownloadedIsListed() = runBlocking {
        fun item(id: Long, title: String, kept: Boolean, permalink: String? = null, album: Boolean = false) = LibraryItem.PlaylistItem(
            Playlist(id, title, null, null, 1, user = User(0L, "Someone", null), permalinkUrl = permalink, isAlbum = album), id, isDownloaded = kept)
        val station = "https://soundcloud.com/discover/sets/track-stations:"
        val folder = LibraryItem.FolderItem(LibraryFolder(8L, "Mixes"), 1, 0)
        val inFolder = item(3, "In a folder", true)
        val all = listOf(folder, item(1, "Kept", true), item(2, "Online", false), inFolder, item(4, "Kept station", true, station + 4),
            item(5, "Online station", false, station + 5), item(6, "Kept album", true, album = true))
        val metas = mapOf(inFolder.key to LibraryItemMeta(inFolder.key, folderId = 8L))
        suspend fun titles(filter: LibraryFilter?, folderId: Long?) = LibraryDisplayRequest(all, metas, emptySet(), folderId, "", filter,
            OwnershipFilter.ALL, LibrarySortOption.RECENTS, true, null, null, downloadedOnly = true).select().map { (it as LibraryItem.PlaylistItem).playlist.title }.toSet()
        assertEquals(setOf("Kept", "In a folder", "Kept station", "Kept album"), titles(null, null))
        assertEquals(setOf("Kept", "In a folder"), titles(LibraryFilter.PLAYLISTS, null))
        assertEquals(setOf("Kept album"), titles(LibraryFilter.ALBUMS, null))
        assertEquals(setOf("Kept station"), titles(LibraryFilter.STATIONS, null))
        assertEquals(setOf("In a folder"), titles(null, 8L))
    }
}
