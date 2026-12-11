package com.alananasss.kittytune.ui.library

import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.StationLibraryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryHeadTest {
    private fun entry(id: Long, tracks: Int = 5, title: String = "P$id", day: Long = id) = StationLibraryItem(
        "2026-01-%02dT00:00:00Z".format(day), "playlist-like", null, Playlist(id, title, null, null, tracks, user = null),
    )

    private val library = (28L downTo 1L).map { entry(it) }

    @Test
    fun onlyAChangeAmongTheNewestIsSeen() {
        val head = libraryHeadOf(library)
        // The check only asks for the newest entries, and must find the same number in them.
        assertEquals(head, libraryHeadOf(library.take(LIBRARY_HEAD_SIZE)))
        assertNotEquals("added", head, libraryHeadOf(listOf(entry(99, day = 29)) + library))
        assertNotEquals("removed", head, libraryHeadOf(library.drop(1)))
        assertNotEquals("filled", head, libraryHeadOf(listOf(entry(28, tracks = 6)) + library.drop(1)))
        assertNotEquals("renamed", head, libraryHeadOf(listOf(entry(28, title = "New")) + library.drop(1)))
    }

    @Test
    fun theNewestAreTrustedOnlyWhenTheListIsInThatOrder() {
        assertTrue(isNewestFirst(library))
        assertTrue(isNewestFirst(emptyList()))
        assertFalse(isNewestFirst(library.reversed()))
        assertFalse(isNewestFirst(library + entry(50, day = 31)))
        assertFalse(isNewestFirst(library + entry(50).copy(createdAt = null)))
    }
}
