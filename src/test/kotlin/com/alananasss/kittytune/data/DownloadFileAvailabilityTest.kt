package com.alananasss.kittytune.data

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadFileAvailabilityTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun missingMovedDirectoryAndEmptyFilesAreNotAvailable() {
        val f = folder.newFile()
        assertFalse(downloadFileUsable(f.path))
        f.writeBytes(byteArrayOf(1))
        assertTrue(downloadFileUsable(f.path))
        assertTrue(f.renameTo(f.resolveSibling("moved")))
        assertFalse(downloadFileUsable(f.path))
        assertFalse(downloadFileUsable(folder.root.path))
        assertFalse(downloadFileUsable(null))
    }
}
