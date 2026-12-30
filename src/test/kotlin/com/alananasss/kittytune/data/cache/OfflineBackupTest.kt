package com.alananasss.kittytune.data.cache

import com.alananasss.kittytune.domain.Track
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class OfflineBackupTest {
    private fun track(id: Long, title: String = "T$id", policy: String? = null) = Track(id, title, null, 1000L, null, policy = policy)

    @Test
    fun cachedSongsAreListedLastHeardFirstWhileTheirFileLasts() = runBlocking {
        val songs = (1L..3L).map { track(987_650_000L + it) }
        val files = songs.map { File(AudioCache.dir, AudioCache.nameOf(it) + ".mp3") }
        suspend fun listed() = OfflineBackup.tracks().map { it.id }.filter { id -> songs.any { it.id == id } }
        try {
            files.forEachIndexed { i, f -> f.writeText("audio"); f.setLastModified(1_000_000L * (i + 1)) }
            songs.take(2).forEach(OfflineBackup::remember)
            assertEquals(listOf(songs[1].id, songs[0].id), listed())
            assertEquals("listing is not playing", 1_000_000L, files[0].lastModified())
            files[1].delete()
            assertEquals(listOf(songs[0].id), listed())
        } finally {
            files.forEach { it.delete() }
        }
    }

    @Test
    fun olderFilesAreKnownFromTheLikesAndPreviewsAreLeftOut() {
        val old = track(11L)
        val preview = track(12L, policy = "SNIP")
        val held = listOf(old, preview).associate { AudioCache.nameOf(it) to File("x") }
        assertEquals(listOf(old), OfflineBackup.match(held, emptyMap(), listOf(old, preview, track(13L))))
        assertFalse(AudioCache.nameOf(old) == AudioCache.nameOf(preview))
    }
}
