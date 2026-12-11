package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The likes table is now the library's persistence (RAM, issue #33): these cover the guarantees
 * the old single-JSON-string-in-prefs save used to give — round-trip, newest-first order, and a
 * replace that leaves no rows of a previous save behind.
 */
class LikeDaoTest {

    private fun track(id: Long, likedAt: Long?): Track = Track(
        id = id,
        title = "Track $id",
        artworkUrl = "https://example.com/artwork/$id.jpg",
        durationMs = 180_000L,
        user = User(id = 1L, username = "Artist", avatarUrl = null),
        source = "soundcloud",
        likedAt = likedAt,
    )

    @Before
    fun setUp() {
        AppDatabase.init()
    }

    @Test
    fun testReplaceAllRoundTripAndOrdering() = runBlocking {
        val dao = AppDatabase.likeDao

        dao.replaceAll(listOf(track(1, 300L), track(2, 500L), track(3, 100L)))

        val loaded = dao.loadAll()
        assertEquals(listOf(2L, 1L, 3L), loaded.map { it.id })
        assertEquals(500L, loaded[0].likedAt)
        assertEquals(300L, loaded[1].likedAt)
        assertEquals(100L, loaded[2].likedAt)
    }

    @Test
    fun testReplaceAllReplacesRatherThanAppends() = runBlocking {
        val dao = AppDatabase.likeDao

        dao.replaceAll(listOf(track(1, 10L), track(2, 20L), track(3, 30L)))
        dao.replaceAll(listOf(track(9, 50L)))

        assertEquals(listOf(9L), dao.loadAll().map { it.id })
    }

    @Test
    fun testEmptyLibraryRoundTrip() = runBlocking {
        val dao = AppDatabase.likeDao

        dao.replaceAll(emptyList())

        assertTrue(dao.loadAll().isEmpty())
    }

    @Test
    fun testNullLikedAtSurvivesRoundTrip() = runBlocking {
        val dao = AppDatabase.likeDao

        dao.replaceAll(listOf(track(7, null)))

        val loaded = dao.loadAll()
        assertEquals(1, loaded.size)
        assertNull(loaded[0].likedAt)
    }

    @Test
    fun testClearEmptiesTable() = runBlocking {
        val dao = AppDatabase.likeDao

        dao.replaceAll(listOf(track(1, 1L), track(2, 2L)))
        dao.clear()

        assertTrue(dao.loadAll().isEmpty())
    }

    private suspend fun rows(): Map<Long, String> = AppDatabase.query(
        "SELECT trackId, trackJson FROM liked_tracks", mapper = { it.getLong(1) to it.getString(2) },
    ).toMap()

    @Test
    fun savingAgainWritesOnlyWhatChanged() = runBlocking {
        val dao = AppDatabase.likeDao
        dao.replaceAll(listOf(track(1, 10L), track(2, 20L), track(3, 30L)))
        // Marks the rows, so that a rewrite is visible.
        AppDatabase.exec("UPDATE liked_tracks SET trackJson = REPLACE(trackJson, 'Artist', 'Untouched')")
        dao.replaceAll(listOf(track(1, 10L).copy(playbackCount = 99), track(2, 20L).copy(title = "Renamed"), track(4, 40L)))
        val rows = rows()
        assertEquals(setOf(1L, 2L, 4L), rows.keys)
        assertTrue("a play count alone must not rewrite the row", rows.getValue(1).contains("Untouched"))
        assertTrue(rows.getValue(2).contains("Renamed"))
        assertEquals(listOf(4L, 2L, 1L), dao.loadAll().map { it.id })
    }

    @Test
    fun anUnreadableRowIsStillReplaced() = runBlocking {
        val dao = AppDatabase.likeDao
        dao.replaceAll(listOf(track(1, 10L), track(2, 20L)))
        AppDatabase.exec("UPDATE liked_tracks SET trackJson = '{broken' WHERE trackId = 1")
        val readable = dao.loadAll()
        assertEquals(listOf(2L), readable.map { it.id })
        dao.replaceAll(readable)
        assertEquals(setOf(2L), rows().keys)
    }
}
