package com.alananasss.kittytune.ui

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileDiskCacheTest {
    @get:Rule val temp = TemporaryFolder()

    private fun cache(max: Long = 1_000_000) = FileDiskCache(temp.root, max, background = { it() })

    private fun FileDiskCache.put(key: String, bytes: Int, headers: String = "h") {
        val editor = assertNotNull(openEditor(key))
        editor.metadata.toFile().writeText(headers)
        editor.data.toFile().writeBytes(ByteArray(bytes))
        editor.commit()
    }

    private fun FileDiskCache.has(key: String) = openSnapshot(key)?.also { it.close() } != null

    @Test
    fun `an image written once is found again, by another session too`() {
        cache().put("https://a/cover.jpg", 500)
        val again = cache()
        again.openSnapshot("https://a/cover.jpg")!!.use {
            assertEquals(500, it.data.toFile().length())
            assertEquals("h", it.metadata.toFile().readText())
        }
        assertEquals(501, again.size)
        assertNull(again.openSnapshot("https://a/other.jpg"))
    }

    @Test
    fun `the covers Coil's own cache wrote are still valid`() {
        val coil = coil3.disk.DiskCache.Builder().directory(okio.Path.Companion.run { temp.root.toOkioPath() })
            .maxSizeBytes(1_000_000).build()
        val editor = coil.openEditor("https://a/old.jpg")!!
        editor.metadata.toFile().writeText("h"); editor.data.toFile().writeText("image"); editor.commit()
        coil.shutdown()
        cache().openSnapshot("https://a/old.jpg")!!.use { assertEquals("image", it.data.toFile().readText()) }
    }

    @Test
    fun `an entry is not edited while read, nor read while written`() {
        val cache = cache().apply { put("k", 10) }
        val reading = cache.openSnapshot("k")!!
        assertNull(cache.openEditor("k"))
        assertFalse(cache.remove("k"))
        reading.close(); reading.close()
        val writing = cache.openEditor("k")!!
        assertNull(cache.openSnapshot("k"))
        assertNull(cache.openEditor("k"))
        writing.abort()
        assertTrue(cache.has("k"), "an aborted edit must leave the previous version")
        assertTrue(temp.root.listFiles()!!.none { it.name.endsWith(".tmp") })
    }

    @Test
    fun `new headers alone keep the image`() {
        val cache = cache().apply { put("k", 10, "old") }
        val editor = cache.openSnapshot("k")!!.closeAndOpenEditor()!!
        editor.metadata.toFile().writeText("new")
        editor.commitAndOpenSnapshot()!!.use {
            assertEquals("new", it.metadata.toFile().readText())
            assertEquals(10, it.data.toFile().length())
        }
    }

    @Test
    fun `past the limit the oldest entries go and the user's own files stay`() {
        val own = listOf("playlist_cover_12.jpg", "art_5.jpg").map { File(temp.root, it).apply { writeBytes(ByteArray(5_000)) } }
        val cache = cache(max = 1_000)
        val names = (1..9).map { "k$it" }
        names.forEachIndexed { i, key ->
            cache.put(key, 99)
            temp.root.listFiles()!!.filter { it.lastModified() > 1_000_000_000_000 && it !in own }
                .forEach { it.setLastModified(1_000_000L * (i + 1)) }
        }
        cache.put("new", 300)
        assertTrue(cache.size <= 1_000)
        assertFalse(cache.has("k1"))
        assertTrue(cache.has("k9")); assertTrue(cache.has("new"))
        cache.clear()
        assertFalse(cache.has("new"))
        assertEquals(0, cache.size)
        assertTrue(own.all { it.length() == 5_000L }, "covers chosen by the user are not the cache's to delete")
    }
}
