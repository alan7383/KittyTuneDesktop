package com.alananasss.kittytune.core

import com.alananasss.kittytune.domain.Track
import com.google.gson.Gson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

class SharedStringsTest {
    private val json = """{"id":1,"title":"A & <b>","policy":"ALLOW","genre":null,"description":true,
        "user":{"id":2,"username":"x","description":"${"long ".repeat(100)}"}}"""

    private fun read(gson: Gson) = gson.fromJson(json, Track::class.java)

    @Test
    fun `equal strings of two answers are one object`() {
        val first = read(SharedStrings.gson)
        val second = read(SharedStrings.gson)
        assertSame(first.policy, second.policy)
        assertSame(first.user?.description, second.user?.description)
        assertNotSame(read(Gson()).policy, read(Gson()).policy)
    }

    @Test
    fun `reads and writes exactly what Gson does`() {
        assertEquals(read(Gson()), read(SharedStrings.gson))
        assertEquals("true", read(SharedStrings.gson).description)
        assertNull(read(SharedStrings.gson).genre)
        assertEquals(Gson().toJson(read(Gson())), SharedStrings.gson.toJson(read(SharedStrings.gson)))
        val map = mapOf("a" to "b", "c" to "d")
        assertEquals(Gson().toJson(map), SharedStrings.gson.toJson(map))
    }

    @Test
    fun `any string comes back equal`() {
        for (i in 0 until 20_000) assertEquals("value $i", SharedStrings.share("value $i"))
        val huge = "h".repeat(10_000)
        assertSame(huge, SharedStrings.share(huge))
        assertEquals("", SharedStrings.share(""))
    }

    @Test
    fun `trimming a cache keeps the entries used last`() {
        val cache = BoundedCache<Int, String>(8)
        for (i in 1..6) cache[i] = "$i"
        cache[1]
        cache.trimTo(2)
        assertEquals(setOf(6, 1), cache.snapshot().keys)
    }

    @Test
    fun `streams share their format`() {
        val stream = """{"url":"u","preset":"p","format":{"protocol":"hls","mime_type":"audio/mpeg"}}"""
        val media = """{"transcodings":[$stream,$stream,{"url":"u","preset":"p","format":null}]}"""
        val read = SharedStrings.gson.fromJson(media, com.alananasss.kittytune.domain.Media::class.java)
        assertSame(read.transcodings!![0].format, read.transcodings!![1].format)
        assertEquals(Gson().fromJson(media, com.alananasss.kittytune.domain.Media::class.java), read)
        assertEquals(Gson().toJson(read), SharedStrings.gson.toJson(read))
    }
}
