package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.LocalTrack
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Damaged, missing and locked download files. */
class DownloadedFilesTest {
    private val prefs = Prefs.snapshot()
    private val dir = Files.createTempDirectory("kt-downloads").toFile()

    @After fun cleanUp() { dir.deleteRecursively(); Prefs.restore(prefs) }

    private fun saved(id: Long, file: File, source: String? = null) =
        LocalTrack(id, "T", "A", "", 1000L, file.absolutePath, "", source = source)

    @Test
    fun aDamagedDownloadIsLeftAsideUntilItIsDownloadedAgain() {
        val file = File(dir, "a.mp3").apply { writeText("not audio") }
        val track = saved(771_001L, file)
        assertEquals(file.absolutePath, DownloadHealth.playablePath(track))
        DownloadHealth.markBroken(track.id)
        assertNull(DownloadHealth.playablePath(track))
        assertEquals("one's own file is all there is", file.absolutePath, DownloadHealth.playablePath(track.copy(source = "local")))
        DownloadHealth.onDownloaded(track.id)
        assertEquals(file.absolutePath, DownloadHealth.playablePath(track))
        assertTrue(DownloadHealth.claimRepair(track.id))
        assertFalse(DownloadHealth.claimRepair(track.id))
    }

    @Test
    fun missingAndEmptyFilesAreNotPlayed() {
        assertNull(DownloadHealth.playablePath(saved(771_002L, File(dir, "gone.mp3"))))
        assertNull(DownloadHealth.playablePath(saved(771_003L, File(dir, "empty.mp3").apply { createNewFile() })))
    }

    @Test
    fun aFileThatIsNotAudioIsRefused() {
        assertFalse(AudioFileCheck.canPlay(File(dir, "x.m4a").apply { writeBytes(ByteArray(50_000) { 7 }) }))
        assertTrue(AudioFileCheck.canPlay(File(dir, "x.wav").apply { writeBytes(wav(1)) }))
    }

    @Test
    fun onlyATruncatedDownloadCountsAsEndingTooEarly() {
        assertTrue(AudioFileCheck.endedTooEarly(60_000, 200_000, 200_000))
        assertTrue(AudioFileCheck.endedTooEarly(60_000, 200_000, null))
        assertFalse("the file's length was only a guess", AudioFileCheck.endedTooEarly(198_000, 300_000, 200_000))
        assertFalse("one's own file", AudioFileCheck.endedTooEarly(60_000, 200_000, -1))
        assertFalse(AudioFileCheck.endedTooEarly(196_000, 200_000, 200_000))
        assertFalse(AudioFileCheck.endedTooEarly(60_000, 0, 200_000))
    }

    @Test
    fun aFileInUseIsReplacedBesideAndDeletedLater() = runBlocking {
        fun source(text: String) = File(dir, "source").apply { writeText(text) }
        val first = DownloadFiles.store(source("old"), dir, 5L, "A", "T", "mp3")
        val used = RandomAccessFile(first, "r")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val second = DownloadFiles.store(source("new"), dir, 5L, "A", "T", "mp3")
            assertEquals("new", second.readText())
            if (System.getProperty("os.name").startsWith("Windows")) assertNotEquals(first, second)
            if (second != first) {
                PendingFileDeletes(scope, isUsed = { false }).delete(first)
                assertTrue(first.exists())
                used.close()
                withTimeout(15_000) { while (first.exists()) delay(100) }
            }
        } finally { used.close(); scope.cancel() }
    }

    private fun wav(seconds: Int): ByteArray {
        val rate = 8_000; val size = rate * 2 * seconds
        val b = java.nio.ByteBuffer.allocate(44 + size).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        b.putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(size)
        return b.array()
    }
}
