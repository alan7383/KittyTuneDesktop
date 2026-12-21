package com.alananasss.kittytune.data

import com.alananasss.kittytune.data.local.AppDatabase
import com.alananasss.kittytune.data.local.LocalTrack
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.UUID

class OfflineDownloadIdsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun restartedCollectorExcludesMissingFileButIncludesUsableFile() = runBlocking {
        assumeTrue(System.getenv("APPDATA")?.contains("test-profile") == true)
        AppDatabase.init()
        val dao = AppDatabase.downloadDao
        val id = UUID.randomUUID().mostSignificantBits
        val file = folder.newFile().also { it.writeBytes(byteArrayOf(1)) }
        val row = LocalTrack(id, "synthetic", "", "", 1, file.path, "")
        try {
            dao.insertTrack(row)
            assertTrue(id in dao.getDownloadedTrackIds().first())
            assertTrue(file.delete())
            assertFalse(id in dao.getDownloadedTrackIds().first())
        } finally {
            dao.deleteTrack(id)
        }
        Unit
    }
}
