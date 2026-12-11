package com.alananasss.kittytune.ui.library

import androidx.compose.runtime.snapshots.Snapshot
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.LocalPlaylistCopy
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalPlaylist
import com.alananasss.kittytune.data.local.LocalTrack
import com.alananasss.kittytune.data.local.PlaylistTrackCrossRef
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Liking someone's playlist neither copies it to this device nor makes it the user's own. */
class LikedPlaylistStaysOnlineTest {
    private val prefs = Prefs.snapshot()
    private val dao = AppDatabase.apply { init() }.downloadDao
    private val id = 987_001L

    private fun playlist(tracks: Int?) = Playlist(
        id, "Someone's list", null, null, tracks, user = User(55L, "Someone", null),
        permalinkUrl = "https://soundcloud.com/someone/sets/list",
    )

    private fun copy(own: Boolean = false, downloaded: Boolean = false, cover: String? = null, link: String? = null, rowId: Long = id) =
        LocalPlaylist(rowId, "Copy", "Someone", "", 0, own, cover, link, isDownloaded = downloaded)

    private fun created(all: List<LibraryItem>) = runBlocking {
        LibraryDisplayRequest(all, emptyMap(), setOf(id), null, "", null, OwnershipFilter.CREATED,
            LibrarySortOption.RECENTS, true, 7L, "Me").select()
    }

    @After
    fun cleanUp() = runBlocking {
        LikeRepository.setLikedPlaylists(emptySet())
        LikeRepository.clear()
        dao.deletePlaylist(id)
        dao.deletePlaylistRefs(id)
        dao.deleteTrack(987_100L)
        Prefs.restore(prefs)
    }

    @Test
    fun onlyWhatSoundCloudCannotGiveBackIsKept() {
        assertTrue(LocalPlaylistCopy.isNeedless(copy(), isGuest = false))
        assertFalse("a guest has no account to hold it", LocalPlaylistCopy.isNeedless(copy(), isGuest = true))
        val kept = listOf(copy(own = true), copy(downloaded = true), copy(cover = "c.jpg"), copy(rowId = -3),
            copy(link = "yt_radio:abc"), copy(link = "https://open.spotify.com/playlist/x"))
        kept.forEach { assertFalse(it.toString(), LocalPlaylistCopy.isNeedless(it, isGuest = false)) }
    }

    @Test
    fun aLikeShowsAtOnceWithoutACopy() = runBlocking {
        TokenManager.setGuestMode(false)
        val library = LibraryViewModel(Application())
        // Liked before its tracks were loaded, which is how a copy came to say "0 tracks".
        DownloadManager.importPlaylistToLibrary(playlist(tracks = null), emptyList())
        withTimeout(5_000) {
            while (library.displayedItems.none { it is LibraryItem.PlaylistItem && it.playlist.id == id }) {
                Snapshot.sendApplyNotifications()
                delay(20)
            }
        }
        val shown = library.displayedItems.filterIsInstance<LibraryItem.PlaylistItem>().single { it.playlist.id == id }
        assertNull("an unknown count is not 0", shown.playlist.trackCount)
        assertTrue(created(listOf(shown)).isEmpty())
        assertNull(dao.getPlaylist(id))

        // SoundCloud does not list it yet: still liked.
        LikeRepository.setLikedPlaylists(emptySet())
        assertTrue(LikeRepository.isPlaylistLiked(id))
        LikeRepository.togglePlaylistLike(id, false)
        assertTrue(LikeRepository.recentPlaylistLikes.isEmpty())
    }

    @Test
    fun aGuestKeepsTheLikeHere() = runBlocking {
        TokenManager.setGuestMode(true)
        DownloadManager.importPlaylistToLibrary(playlist(tracks = 333), emptyList())
        withTimeout(5_000) { while (dao.getPlaylist(id) == null) delay(20) }
        assertEquals(333, dao.getPlaylist(id)!!.trackCount)
        assertFalse(dao.getPlaylist(id)!!.isUserCreated)
    }

    @Test
    fun whatSoundCloudSaysWinsOverACopy() = runBlocking {
        val stale = LibraryItem.PlaylistItem(playlist(0).copy(user = User(0L, "Someone", null), artworkUrl = "cover.jpg"), 1L)
        val online = LibraryItem.PlaylistItem(playlist(333), 9L)
        suspend fun build(local: LibraryItem.PlaylistItem) =
            LibraryBuildRequest(listOf(online), listOf(local), emptyList(), emptyList(), emptyMap(), emptySet())
                .build().filterIsInstance<LibraryItem.PlaylistItem>().single()

        val shown = build(stale)
        assertEquals(333, shown.playlist.trackCount)
        assertEquals("cover.jpg", shown.playlist.artworkUrl)
        assertTrue("liked is not created", created(listOf(shown)).isEmpty())
        assertTrue("nor is a copy on its own", created(listOf(stale)).isEmpty())
        assertEquals(1, created(listOf(build(stale.copy(isOwn = true)))).size)
    }

    @Test
    fun oldCopiesGoUnlessTheyHoldSomething() = runBlocking {
        TokenManager.setGuestMode(false)
        dao.insertPlaylist(copy())
        DownloadManager.dropNeedlessPlaylistCopies(emptySet())
        assertNotNull("not on the account's list: left alone", dao.getPlaylist(id))

        dao.insertTrack(LocalTrack(987_100L, "T", "A", "", 1L, "file.mp3", ""))
        dao.insertPlaylistTrackRef(PlaylistTrackCrossRef(id, 987_100L))
        DownloadManager.dropNeedlessPlaylistCopies(setOf(id))
        assertNotNull("holds a downloaded track", dao.getPlaylist(id))
        assertNotNull(dao.getRef(id, 987_100L))

        dao.deletePlaylistRefs(id)
        DownloadManager.dropNeedlessPlaylistCopies(setOf(id))
        assertNull(dao.getPlaylist(id))
    }
}
