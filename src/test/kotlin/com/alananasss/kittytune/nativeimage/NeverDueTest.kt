package com.alananasss.kittytune.nativeimage

import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NeverDueTest {
    @Test
    fun `only delays beyond any run of the app are never due`() {
        assertTrue(NeverDue.isNever(Long.MAX_VALUE, TimeUnit.MILLISECONDS))
        assertTrue(NeverDue.isNever(Long.MAX_VALUE / 2, TimeUnit.NANOSECONDS))
        for (delay in listOf(-1L, 0L, 16L, TimeUnit.DAYS.toMillis(30))) {
            assertFalse(NeverDue.isNever(delay, TimeUnit.MILLISECONDS), "$delay ms")
        }
    }
}
