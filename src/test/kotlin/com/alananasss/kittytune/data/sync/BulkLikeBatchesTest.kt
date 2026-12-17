package com.alananasss.kittytune.data.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class BulkLikeBatchesTest {
    @Test fun splitsBulkLikesIntoBoundedBatchesWithoutDroppingTracks() {
        val seen = mutableListOf<List<Int>>()
        (1..950).toList().forEachLikeBatch { seen += it.toList() }
        assertEquals(listOf(400, 400, 150), seen.map { it.size })
        assertEquals((1..950).toList(), seen.flatten())
    }
}
