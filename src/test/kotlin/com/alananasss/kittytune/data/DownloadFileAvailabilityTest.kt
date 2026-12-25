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

    @Test fun onlyFilesOfTheListsOwnFolderBelongToIt() {
        fun file(folder: String) = java.io.File(java.io.File("downloads", folder), "song.mp3").path
        assertTrue(isPlaylistDownloadFile(file("My mix_42"), 42))
        assertTrue(isPlaylistDownloadFile(file("My mix_-7"), -7))
        assertFalse(isPlaylistDownloadFile(file("My mix_142"), 42))
        assertFalse(isPlaylistDownloadFile(file(""), 42))
        assertFalse(isPlaylistDownloadFile("", 42))
        assertFalse(isPlaylistDownloadFile(null, 42))
    }
}
