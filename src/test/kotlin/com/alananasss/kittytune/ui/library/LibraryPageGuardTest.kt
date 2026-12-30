package com.alananasss.kittytune.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LibraryPageGuardTest {
    @Test fun repeatedOrBlankCursorAbortsBeforeReplacingCache() {
        val guard = LibraryPageGuard()
        guard.visit("https://api.example/likes?offset=1")
        guard.visit("https://api.example/likes?offset=2")
        assertThrows(IllegalStateException::class.java) {
            guard.visit("https://api.example/likes?offset=1")
        }
        assertThrows(IllegalStateException::class.java) {
            guard.visit("")
        }
        assertEquals(2, guard.count)
    }
}
