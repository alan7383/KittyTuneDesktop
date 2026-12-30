package com.alananasss.kittytune.ui.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryRequestsTest {
    @Test fun batchOnlyNumericPlaylistsOnceInEncounterOrder() {
        val p1 = "soundcloud:playlists:42"
        val p2 = "soundcloud:playlists:99"
        val page = listOf(
            p1,
            "soundcloud:users:42",
            "soundcloud:system-playlists:artist-stations:7",
            "soundcloud:system-playlists:track-stations:9",
            "soundcloud:system-playlists:your-playback:2025",
            p2,
            p1,
            "soundcloud:liked-tracks:42",
            "soundcloud:playlists:invalid",
        )
        assertEquals(listOf(p1, p2), historyPlaylistUrns(page))
    }

    @Test fun duplicatePagesCanAdvanceButCyclesStop() {
        val walk = HistoryPageCursors()
        assertTrue(walk.enter("a"))
        assertTrue(walk.enter("b"))
        assertFalse(walk.enter("a"))
        assertEquals(6, (1..100).count { walk.enter(it.toString()) })
    }
}
