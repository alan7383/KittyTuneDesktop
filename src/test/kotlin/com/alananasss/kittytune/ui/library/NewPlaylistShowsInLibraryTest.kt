package com.alananasss.kittytune.ui.library

import androidx.compose.runtime.snapshots.Snapshot
import com.alananasss.kittytune.core.Application
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.DownloadManager
import com.alananasss.kittytune.data.TokenManager
import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LibraryFolder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test

/** A playlist created in the app is in the library at once, whatever else is writing to the database. */
class NewPlaylistShowsInLibraryTest {
    private val prefs = Prefs.snapshot()

    @After
    fun restorePreferences() = Prefs.restore(prefs)

    private suspend fun LibraryViewModel.shows(id: Long, withinMs: Long) = withTimeoutOrNull(withinMs) {
        while (displayedItems.none { it is LibraryItem.PlaylistItem && it.playlist.id == id }) {
            Snapshot.sendApplyNotifications()
            delay(20)
        }
        true
    } ?: false

    @Test
    fun quietDatabase() = check(writes = false)

    @Test
    fun whileTheDatabaseIsBeingWritten() = check(writes = true)

    private fun check(writes: Boolean) = runBlocking {
        AppDatabase.init()
        TokenManager.setGuestMode(true)
        val library = LibraryViewModel(Application())
        delay(1_000)
        val noise = launch {
            while (writes) {
                AppDatabase.downloadDao.setPlaylistDownloaded(-1L, false)
                delay(100)
            }
        }
        delay(300)
        val id = DownloadManager.createUserPlaylist("New playlist")
        try {
            assertTrue("the new playlist is not in the library", library.shows(id, withinMs = 2_000))
        } finally {
            noise.cancel()
            AppDatabase.downloadDao.deletePlaylist(id)
        }
    }

    @Test
    fun createdFromInsideAFolderItLandsThere() = runBlocking {
        AppDatabase.init()
        TokenManager.setGuestMode(true)
        val library = LibraryViewModel(Application())
        val folderId = AppDatabase.folderDao.insertFolder(LibraryFolder(name = "Mixes"))
        library.currentFolderId = folderId
        var id = 0L
        library.createPlaylist("In the folder", isPublic = false) { id = it }
        try {
            withTimeoutOrNull(2_000) { while (id == 0L) delay(20) }
            assertTrue("the new playlist is not in the folder", id != 0L && library.shows(id, withinMs = 2_000))
        } finally {
            AppDatabase.downloadDao.deletePlaylist(id)
            AppDatabase.folderDao.deleteFolderSafely(folderId)
        }
    }
}
