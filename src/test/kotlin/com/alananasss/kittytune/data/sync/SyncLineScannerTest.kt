package com.alananasss.kittytune.data.sync

import com.alananasss.kittytune.domain.Track
import com.google.gson.Gson
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncLineScannerTest {
    @get:Rule val temp = TemporaryFolder()
    private val gson = Gson()
    private val scanner = SyncLineScanner()

    private fun scan(text: String) = text.toByteArray().let { scanner.scan(it + ByteArray(50) { 'x'.code.toByte() }, it.size) }

    private fun like(seq: Long, trackId: Long, liked: Boolean, atMs: Long, title: String? = null, source: String? = null) = SyncEvent(
        "phone", seq, 5, SyncKinds.LIKE,
        gson.toJson(LikePayload(trackId, liked, atMs, title?.let { Track(trackId, it, null, 1, null, source = source ?: "soundcloud") }, source = source)),
    )

    @Test
    fun `a line we wrote reads the same as decoding it`() {
        val title = "\"Quote\" \\ back } 中文 🐱 <b>&'\n\t"
        for (event in listOf(
            like(1, 42, true, 99, title),
            like(2, -659422467, false, 100),
            like(3, 7, true, 1),
            like(5, 88, true, 200, title, source = "vk"),
            like(6, 89, false, 201, source = "spotify"),
            SyncEvent("pc-1", 4, 0, SyncKinds.LISTEN, gson.toJson(mapOf("t" to title))),
        )) {
            assertTrue(scan(gson.toJson(event)), event.toString())
            assertEquals(listOf(event.deviceId, event.seq, event.kind), listOf(scanner.deviceId, scanner.seq, scanner.kind))
            val payload = gson.fromJson(event.payload, LikePayload::class.java)
            val expected = if (event.kind == SyncKinds.LIKE) LikeHeader(
                payload.trackId, payload.liked, payload.atMs, payload.track != null,
                source = payload.source ?: payload.track?.source,
            ) else null
            assertEquals(expected, scanner.like)
        }
    }

    @Test
    fun `anything else is left to the decoder`() {
        val good = gson.toJson(like(1, 42, true, 99, "x"))
        assertFalse(scan(good.dropLast(1)))
        assertFalse(scan(good.dropLast(9)))
        assertFalse(scan("$good "))
        assertFalse(scan(good + good))
        assertFalse(scan(good.replace("\"seq\":1", "\"seq\":0")))
        assertFalse(scan(good.replace("\"seq\":1", "\"seq\": 1")))
        assertFalse(scan(good.replace("phone", "ph\\u006fne")))
        assertFalse(scan(good.replace("phone", "")))
        assertFalse(scan("""{"seq":1,"deviceId":"phone","timestampMs":5,"kind":"like","payload":"{}"}"""))
        assertFalse(scan("")); assertFalse(scan("null"))
        assertTrue(scan(good.replace("\\\"liked\\\":true", "\\\"liked\\\": true")))
        assertNull(scanner.like)
    }

    @Test
    fun `the index answers for likes whatever wrote them`() {
        val file = temp.newFile()
        val odd = like(3, 12, true, 30, "Odd")
        file.writeText(
            gson.toJson(like(1, 10, true, 10, "Ten")) + "\n" + gson.toJson(like(2, 11, false, 20)) + "\n" +
                """{"seq":3,"payload":${gson.toJson(odd.payload)},"kind":"like","deviceId":"phone","timestampMs":5}""" + "\n",
        )
        val journal = SyncJournal(file)
        journal.append(listOf(like(4, 10, false, 40)))
        val expected = listOf(
            LikeHeader(10, true, 10, true, seq = 1, source = "soundcloud"),
            LikeHeader(11, false, 20, false, seq = 2, source = null),
            LikeHeader(12, true, 30, true, seq = 3, source = "soundcloud"),
            LikeHeader(10, false, 40, false, seq = 4, source = null),
        )
        assertEquals(expected, journal.likes().map { it.second })
        assertEquals(expected, SyncJournal(file).likes().map { it.second })
        assertEquals(listOf(1L, 3L), journal.likesWithTrack(setOf(10, 12)).map { it.seq })
    }
}
