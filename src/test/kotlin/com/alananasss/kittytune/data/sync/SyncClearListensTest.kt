package com.alananasss.kittytune.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncClearListensTest {
    @Test fun checkJournal() {
        val file = java.io.File.createTempFile("sync", ".jsonl")
        try {
            val journal = SyncJournal(file)
            fun event(seq: Long, kind: String = SyncKinds.LISTEN) = SyncEvent("a", seq, 123, kind, "{}")
            val favorite = event(2, SyncKinds.LIKE)
            val playlist = event(3, SyncKinds.PLAYLIST_LIKE)
            journal.append(listOf(event(1).copy(payload = "private"), favorite, playlist, event(4)))
            journal.clearListens("a")
            journal.clearListens("a")
            val reopened = SyncJournal(file)
            assertFalse(file.readText().contains("private"))
            assertEquals(listOf(favorite), reopened.ofKind(SyncKinds.LIKE))
            assertEquals(listOf(playlist), reopened.ofKind(SyncKinds.PLAYLIST_LIKE))
            assertTrue(reopened.ofKind(SyncKinds.LISTEN).isEmpty())
            assertEquals(listOf(1L, 2L, 3L, 4L), reopened.eventsToSend(emptyMap()).map { it.seq })
        } finally {
            file.delete()
        }
    }

    @Test fun remoteClearedListenIsNotReSentByScannerPath() {
        val file = java.io.File.createTempFile("sync-remote", ".jsonl")
        try {
            val journal = SyncJournal(file)
            journal.append(listOf(
                SyncEvent("peer", 1, 123, SyncKinds.LISTEN, "{}"),
                SyncEvent("peer", 2, 123, SyncKinds.LIKE, """{"trackId":9,"liked":true,"atMs":1}"""),
            ))
            journal.clearListens("local")
            val reopened = SyncJournal(file)
            assertEquals(listOf(2L), reopened.eventsToSend(emptyMap()).map { it.seq })
        } finally {
            file.delete()
        }
    }
}
