package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.local.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID

class RepeatBackupRestoreTest {
    @Test fun repeatedRestorePreservesFolderAndListenMultiplicity() = runBlocking {
        assumeTrue(System.getenv("APPDATA")?.contains("test-profile") == true)
        AppDatabase.init()
        val db = AppDatabase
        val dao = db.downloadDao
        val label = "repeat-test-" + UUID.randomUUID()
        val key = "test:$label"
        val roots = listOf(LibraryFolder(21, label, createdAt = 333), LibraryFolder(22, label, 21, createdAt = 334))
        val row = ListeningStatsEvent(trackId = 92, trackTitle = label, artistName = label, artworkUrl = "",
            eventType = "PLAY_COMPLETE", listenDurationMs = 60000, timestamp = 100)
        val rows = listOf(row.copy(id = 1), row.copy(id = 2), row.copy(id = 3, syncEventId = key))
        try {
            repeat(2) {
                val changed = dao.restoreBackup(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
                    rows, roots, listOf(LibraryItemMeta(key, 22)), emptyList(), emptyList())
                assertEquals(it == 0, changed)
                assertEquals(2, db.scalarInt("SELECT COUNT(*) FROM library_folders WHERE name=?", label))
                assertEquals(3, db.scalarInt("SELECT COUNT(*) FROM listening_stats WHERE trackTitle=?", label))
                assertEquals(1, db.scalarInt("SELECT COUNT(*) FROM library_item_meta m JOIN library_folders c ON c.id=m.folderId JOIN library_folders p ON c.parentFolderId=p.id WHERE m.itemKey=? AND p.name=?", key, label))
            }
        } finally {
            db.exec("DELETE FROM library_item_meta WHERE itemKey=?", key)
            db.exec("DELETE FROM library_folders WHERE name=?", label)
            db.exec("DELETE FROM listening_stats WHERE trackTitle=?", label)
        }
        Unit
    }
}
