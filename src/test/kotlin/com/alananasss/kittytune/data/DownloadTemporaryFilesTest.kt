package com.alananasss.kittytune.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadTemporaryFilesTest {
    @Test
    fun onlyExactTrackOwnsItsTemporaryFiles() {
        for (id in listOf(123L, -123L, 0L, Long.MAX_VALUE)) {
            for (name in listOf("temp_${id}.m4a", "temp_${id}.flac", "temp_art_${id}.jpg", "tagged_${id}.mp3", "temp_drm_${id}.mp4")) {
                assertTrue(DownloadTemporaryFiles.belongsTo(name, id))
            }
            for (name in listOf("temp_9${id}.m4a", "temp_art_${id}4.jpg", "tagged_${id}4.mp3", "art_${id}.jpg", "backup_${id}.json")) {
                assertFalse(DownloadTemporaryFiles.belongsTo(name, id))
            }
        }
    }
}
