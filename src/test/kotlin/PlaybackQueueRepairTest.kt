package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.data.local.RadioEligibility
import com.alananasss.kittytune.data.local.QueueOrderSnapshot
import com.alananasss.kittytune.domain.Track
import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class PlaybackQueueRepairTest {
    private fun song(id:Long) = Track(id, "Track $id", null, 120_000L, null)

    @Test fun shuffledQueueSurvivesRestartWithCanonicalOrderAndDuplicateOccurrences() {
        val tracks = listOf(song(1), song(2), song(1), song(4), song(5))
        val active = listOf(4, 2, 1, 0, 3).map(tracks::get)
        val snapshot = QueueOrderSnapshot(tracks, QueueOrderSnapshot.permutation(tracks, active))
        val json = snapshot.encode(Gson())
        assertTrue(json.startsWith("["))
        val decoded = QueueOrderSnapshot.decode(json.reader(), Gson())
        assertEquals(tracks.map { it.id }, decoded.canonical.map { it.id })
        assertEquals(active.map { it.id }, decoded.playback(true).map { it.id })
        assertSame(decoded.canonical[2], decoded.playback(true)[1])
        assertEquals(0, decoded.playbackIndex(4, true))
        assertEquals(3, decoded.playbackIndex(0, true))
        assertEquals(4, decoded.playbackIndex(4, false))
    }
    @Test fun oldOrInvalidQueueOrderFallsBackToCanonical() {
        val gson = Gson()
        val q = listOf(song(22),song(23))
        val old = QueueOrderSnapshot.decode(gson.toJson(q).reader(),gson)
        assertNull(old.order)
        assertEquals(q.map{it.id},old.playback(true).map{it.id})
        val bad = gson.toJsonTree(q).asJsonArray
        bad[0].asJsonObject.add("_kittytunePlayOrder",gson.toJsonTree(listOf(0,0)))
        val decoded = QueueOrderSnapshot.decode(bad.toString().reader(),gson)
        assertNull(decoded.order)
        assertEquals(2,decoded.canonical.size)
    }
    @Test fun blockedHistoryTrackDoesNotDonateItsOffset() {
        val q = (1L..5L).map(::song)
        assertEquals(1 to 0L, historyPlaybackTarget(q,2,90000L){it.id > 1 && it.id != 3L})
        assertEquals(1 to 90000L, historyPlaybackTarget(q,2,90000L){it.id != 1L})
        assertNull(historyPlaybackTarget(q,2,90000L){false})
    }
    @Test fun localTracksCannotSeedSoundCloudAndAutoplayPreferenceAppliesToYouTube() {
        assertEquals(RadioEligibility.Kind.NONE,RadioEligibility.radioKind(song(-42).copy(source="local")))
        assertFalse(RadioEligibility.mayAutoplay(false,RadioEligibility.Kind.YOUTUBE))
        assertTrue(RadioEligibility.mayAutoplay(true,RadioEligibility.Kind.YOUTUBE))
        assertFalse(RadioEligibility.mayAutoplay(true,RadioEligibility.Kind.NONE))
    }
    @Test fun remoteCollectionGetsAnActualShuffleNotAnArbitraryStartingIndex() {
        val q=(1L..12L).map(::song)
        val ranks = remoteShuffleIndices(q.size, 953L)
        val shuffled = ranks.map(q::get)
        assertEquals(q, shuffled.indices.sortedBy { ranks[it] }.map(shuffled::get))
        assertEquals(q.toSet(),shuffled.toSet())
        assertNotEquals(q,shuffled)
    }
    @Test fun staleRadioCannotFinishOrReleaseTheNextRequestsOwnership() {
        val gate=QueueRadioOwner()
        val a=gate.begin()
        gate.invalidate()
        val b=gate.begin()
        assertFalse(gate.owns(a))
        gate.finish(a)
        assertTrue(gate.owns(b))
        gate.finish(b)
        assertFalse(gate.busy)
    }
}
