package com.alananasss.kittytune.data.sync

import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.google.gson.Gson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncPlaybackTest {
    private val track = Track(
        id = 42L, title = "Test", artworkUrl = "", durationMs = 180_000L,
        user = User(id = 1L, username = "Artist", avatarUrl = ""),
    )

    @Test fun legacyExchangeWithoutPlaybackStillDecodes() {
        val json = """{"deviceId":"phone","deviceName":"Phone","marks":{},"events":[]}"""
        assertNull(Gson().fromJson(json, SyncExchange::class.java).playback)
    }

    @Test fun snapshotRoundTripsAndProjectsPosition() {
        val snapshot = PlaybackSnapshot("phone", 1_000L, listOf(track), 0, 25_000L,
            isPlaying = true, shuffleEnabled = false, repeatMode = "NONE")
        val exchange = SyncExchange("phone", "Phone", emptyMap(), emptyList(), playback = snapshot)
        val decoded = Gson().fromJson(Gson().toJson(exchange), SyncExchange::class.java).playback!!
        assertEquals(42L, decoded.queue.single().id)
        assertEquals(30_000L, decoded.projectedPosition(6_000L))
        assertEquals(180_000L, decoded.projectedPosition(999_000L))
        assertEquals(25_000L, decoded.copy(isPlaying = false).projectedPosition(6_000L))
    }

    /**
     * The phone jumped back, when opened, to the track it was playing the last time it had been opened. The
     * PC's copy of the register dated from that opening (nothing is exchanged while a live link is up). The PC
     * loaded that copy, and loading it went through playPlaylist's claimLocal: the PC then published it again
     * as its own, with a fresh time, and the phone took it as the newest state on its next opening.
     */
    @Test fun loadingAPeerRegisterDoesNotRepublishItAsOurs() {
        val stale = PlaybackSnapshot("phone-stale-copy", System.currentTimeMillis() + 86_400_000L, listOf(track), 0,
            5_000L, isPlaying = false, shuffleEnabled = false, repeatMode = "NONE")
        SyncPlayback.accept(stale)
        assertEquals("phone-stale-copy", SyncPlayback.current()?.deviceId)

        SyncPlayback.adopt { SyncPlayback.claimLocal() }
        assertNull(SyncPlayback.publish(listOf(track), 0, 5_000L, isPlaying = false, shuffleEnabled = false, repeatMode = "NONE"))
        assertEquals(stale.updatedAtMs, SyncPlayback.current()?.updatedAtMs)
        assertEquals("phone-stale-copy", SyncPlayback.current()?.deviceId)

        // What every load did before: the claim made the copy ours, newer than anything the phone wrote since.
        SyncPlayback.claimLocal()
        val republished = assertNotNull(SyncPlayback.publish(listOf(track), 0, 5_000L, isPlaying = false,
            shuffleEnabled = false, repeatMode = "NONE"))
        assertEquals(SyncLog.deviceId, republished.deviceId)
        assertTrue(republished.updatedAtMs > stale.updatedAtMs)
    }

    @Test fun pausedUnchangedSnapshotDoesNotRepublishFreshTimestamp() {
        assertTrue(
            shouldKeepExistingSnapshot(
                changed = false, seeked = false, isPlaying = false,
                hasPeers = true, nowMs = 1_000_000L, lastTransferAtMs = 0L,
            )
        )
        assertFalse(
            shouldKeepExistingSnapshot(
                changed = false, seeked = false, isPlaying = true,
                hasPeers = true, nowMs = 60_000L, lastTransferAtMs = 0L,
            )
        )
        assertFalse(
            shouldKeepExistingSnapshot(
                changed = true, seeked = false, isPlaying = false,
                hasPeers = true, nowMs = 1_000_000L, lastTransferAtMs = 999_000L,
            )
        )

        SyncPlayback.claimLocal()
        val initial = assertNotNull(
            SyncPlayback.publish(
                listOf(track), 0, 5_000L, isPlaying = false, shuffleEnabled = false, repeatMode = "NONE",
            )
        )
        Thread.sleep(5)
        val after = SyncPlayback.publish(
            listOf(track), 0, 5_000L, isPlaying = false, shuffleEnabled = false, repeatMode = "NONE",
        )
        assertEquals(initial.updatedAtMs, after?.updatedAtMs)
        assertEquals(initial, after)
    }
}
