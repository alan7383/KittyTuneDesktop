package com.alananasss.kittytune.domain

import com.google.gson.Gson
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ListedPlaylistsJsonTest {
    private val gson = Gson()

    private fun track(id: Int, artwork: String? = null) =
        """{"id":$id,"kind":"track","title":"t$id"${artwork?.let { ""","artwork_url":"$it"""" } ?: ""}}"""

    private fun playlist(id: Int, tracks: String, more: String = "") =
        """{"id":$id,"title":"p$id","user":{"id":7,"username":"u"},"likes_count":$id,$more"tracks":$tracks}"""

    private val stubs = (10..500).joinToString(",") { """{"id":$it,"kind":"track","policy":"ALLOW"}""" }

    private val page = """{"collection":[
        ${playlist(1, "[${track(1)},${track(2, "https://i/cover-large.jpg")},$stubs]", "\"track_count\":493,")},
        ${playlist(2, "[${track(1, "https://i/other-large.jpg")}]", "\"artwork_url\":\"https://i/own-large.jpg\",")},
        ${playlist(3, "[]")},
        ${playlist(4, "null")},
        ${playlist(5, "[${track(1, "https://i/avatars-1-large.jpg")}]")}
    ],"next_href":"more"}"""

    @Test
    fun `a listed playlist shows the same row without keeping its tracks`() {
        val listed = gson.fromJson(page, InPlaylistCollection::class.java)
        val full = com.google.gson.JsonParser.parseString(page).asJsonObject["collection"].asJsonArray
            .map { gson.fromJson(it, Playlist::class.java) }

        assertEquals("more", listed.next_href)
        assertEquals(full.size, listed.collection.size)
        listed.collection.zip(full).forEach { (row, whole) ->
            assertNull(row.tracks)
            assertEquals(whole.fullResArtwork, row.fullResArtwork)
            assertEquals(whole.usableArtwork, row.usableArtwork)
            assertEquals(whole.trackCount ?: whole.tracks?.size?.takeIf { it > 0 }, row.trackCount)
            assertEquals(listOf(whole.id, whole.title, whole.user, whole.likesCount), listOf(row.id, row.title, row.user, row.likesCount))
        }
    }

    @Test
    fun `a playlist read on its own keeps every track, also after a listing`() {
        gson.fromJson(page, InPlaylistCollection::class.java)
        val whole = gson.fromJson(playlist(1, "[${track(1)},$stubs]"), Playlist::class.java)
        assertEquals(492, whole.tracks?.size)
        assertEquals(whole, gson.fromJson(gson.toJson(whole), Playlist::class.java))
    }

    @Test
    fun `a broken listing does not change how later playlists are read`() {
        runCatching { gson.fromJson("""{"collection":[{"id":1,"tracks":[{"id":"x"}]}]}""", InPlaylistCollection::class.java) }
        assertEquals(1, gson.fromJson(playlist(1, "[${track(1)}]"), Playlist::class.java).tracks?.size)
    }
}
