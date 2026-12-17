package com.alananasss.kittytune.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveGenerationTest {
    @Test fun newerGenerationSupersedesPreviousTickets() {
        val gen = SaveGeneration()
        val first = gen.request()
        val second = gen.request()
        assertFalse(gen.isCurrent(first))
        assertTrue(gen.isCurrent(second))
    }
}
