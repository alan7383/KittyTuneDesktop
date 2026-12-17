package com.alananasss.kittytune.ui.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistRefreshTest {
    @Test fun partialRefreshRefusesToReplaceLibraryLikes() {
        assertTrue(playlistRefreshComplete(likesComplete = true, libraryComplete = true))
        assertFalse(playlistRefreshComplete(likesComplete = false, libraryComplete = true))
        assertFalse(playlistRefreshComplete(likesComplete = true, libraryComplete = false))
    }
}
