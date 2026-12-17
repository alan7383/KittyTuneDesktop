package com.alananasss.kittytune.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncSendOrderTest {
    @Test fun reusesOrder() {
        val f = java.io.File.createTempFile("sync", ".jsonl")
        try {
            val j = SyncJournal(f)
            val b = (1L..5).map { SyncEvent("b", it, 0, SyncKinds.LISTEN, "{}") }
            val a = (1L..5).map { SyncEvent("a", it, 0, SyncKinds.LISTEN, "{}") }
            j.append(b + a)
            val r = j.eventsToSend(mapOf("a" to 1, "b" to 2), limit = 3)
            assertEquals(listOf("a#2", "a#3", "a#4"), r.map { it.id })
            val more = j.eventsToSend(mapOf("a" to 5), limit = 2)
            assertEquals(listOf("b#1", "b#2"), more.map { it.id })
            j.append(listOf(SyncEvent("a", 6, 0, SyncKinds.LISTEN, "{}")))
            val tail = j.eventsToSend(mapOf("a" to 5, "b" to 5), limit = 5)
            assertEquals(listOf("a#6"), tail.map { it.id })
        } finally {
            f.delete()
        }
    }
}
