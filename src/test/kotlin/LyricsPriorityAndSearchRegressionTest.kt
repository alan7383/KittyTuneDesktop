import com.alananasss.kittytune.core.DesktopBackDispatcher
import com.alananasss.kittytune.data.LyricsMatcher
import com.alananasss.kittytune.data.lyrics.clients.KuGouClient
import com.alananasss.kittytune.data.lyrics.providers.DefaultLyricsProviderOrder
import com.alananasss.kittytune.data.lyrics.providers.PreferredLyricsProvider
import com.alananasss.kittytune.data.network.LrcLibResponse
import com.alananasss.kittytune.ui.player.LyricsSearchTrack
import com.alananasss.kittytune.ui.player.ManualLyricsSearch
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsPriorityAndSearchRegressionTest {

    private fun lrcLibHit(
        id: Long,
        trackName: String,
        artistName: String,
        durationSec: Double = 180.0,
    ) = LrcLibResponse(
        id = id,
        name = trackName,
        trackName = trackName,
        artistName = artistName,
        albumName = null,
        duration = durationSec,
        plainLyrics = "Some lyrics line",
        syncedLyrics = "[00:10.00]Some lyrics line\n[00:15.00]Next line",
        lyricsfile = null,
        hasWordSync = false,
    )

    @Test
    fun `KuGou filter rejects wrong songs even when duration matches`() {
        val target = LyricsMatcher.Target(title = "Dancing With Your Eyes Closed", artist = "Jane Remover", durationMs = 230_000L)
        val wrongDurationMatch = KuGouClient.SongHit(
            duration = 230,
            hash = "wronghash",
            songname = "Completely Unrelated Song",
            singername = "Random Singer",
        )
        val rightMatch = KuGouClient.SongHit(
            duration = 231,
            hash = "righthash",
            songname = "Dancing With Your Eyes Closed",
            singername = "Jane Remover",
        )

        val filtered = KuGouClient.filterAcceptableSongHits(
            listOf(wrongDurationMatch, rightMatch),
            durationSeconds = 230,
            target = target,
        )

        assertEquals(listOf("righthash"), filtered.map { it.hash })
    }

    @Test
    fun `KuGou candidate picker drops mismatched titles and picks highest matching candidate`() {
        val target = LyricsMatcher.Target(title = "One More Time", artist = "Daft Punk", durationMs = 320_000L)
        val wrong = KuGouClient.Candidate(id = 1L, accesskey = "a1", song = "Harder Better", singer = "Daft Punk", duration = 320_000L)
        val partial = KuGouClient.Candidate(id = 2L, accesskey = "a2", song = "One More Time (Cover)", singer = "Cover Band", duration = 320_000L)
        val exact = KuGouClient.Candidate(id = 3L, accesskey = "a3", song = "One More Time", singer = "Daft Punk", duration = 320_000L)

        val picked = KuGouClient.pickBestCandidate(listOf(wrong, partial, exact), durationSeconds = 320, target = target)
        assertNotNull(picked)
        assertEquals(3L, picked.first.id)

        val onlyWrong = KuGouClient.pickBestCandidate(listOf(wrong), durationSeconds = 320, target = target)
        assertNull(onlyWrong, "unrelated KuGou lyrics candidate must be rejected")
    }

    @Test
    fun `user provider priority breaks ties for Musixmatch and LrcLib ahead of KuGou`() {
        val customOrder = listOf(
            PreferredLyricsProvider.MUSIXMATCH,
            PreferredLyricsProvider.LRCLIB,
            PreferredLyricsProvider.KUGOU,
        )
        val mxBonus = LyricsMatcher.priorityBonus(0, customOrder.size)
        val lrcBonus = LyricsMatcher.priorityBonus(1, customOrder.size)
        val kugouBonus = LyricsMatcher.priorityBonus(2, customOrder.size)

        assertTrue(mxBonus > lrcBonus && lrcBonus > kugouBonus)

        val mxRank = LyricsMatcher.rank(LyricsMatcher.SYNC_TIER_LINE, 0.90f, 1.0f, mxBonus)
        val lrcRank = LyricsMatcher.rank(LyricsMatcher.SYNC_TIER_LINE, 0.90f, 1.0f, lrcBonus)
        val kugouRank = LyricsMatcher.rank(LyricsMatcher.SYNC_TIER_LINE, 0.90f, 1.0f, kugouBonus)

        assertTrue(mxRank > lrcRank, "Musixmatch #1 must outrank LrcLib #2 on equal match")
        assertTrue(lrcRank > kugouRank, "LrcLib #2 must outrank KuGou #3 on equal match")

        // Still never lets a weak match beat a genuinely stronger match across brackets:
        val weakFirstChoice = LyricsMatcher.rank(LyricsMatcher.SYNC_TIER_LINE, 0.65f, 0.65f, mxBonus)
        val exactSecondChoice = LyricsMatcher.rank(LyricsMatcher.SYNC_TIER_LINE, 0.95f, 1.0f, lrcBonus)
        assertTrue(exactSecondChoice > weakFirstChoice)
        assertEquals(DefaultLyricsProviderOrder.first(), PreferredLyricsProvider.MUSIXMATCH)
    }

    @Test
    fun `manual LrcLib search recovers via cleaned query, structured split, and SoundCloud uploader stripping`() = runBlocking {
        val track = LyricsSearchTrack(
            id = "42",
            title = "Get Lucky (Official Audio)",
            artist = "RandomBootlegUploader",
            album = null,
            durationMs = 248_000L,
        )
        val expected = lrcLibHit(id = 777L, trackName = "Get Lucky", artistName = "Daft Punk", durationSec = 248.0)

        // Case 1: query includes SoundCloud uploader handle so strict full-text q fails, while cleaned title hits
        val fromUploader = ManualLyricsSearch.searchLrcLibWithFallbacks(
            query = "Get Lucky (Official Audio) RandomBootlegUploader",
            track = track,
            searchByQuery = { q -> if (q.equals("Get Lucky", ignoreCase = true)) listOf(expected) else emptyList() },
            searchStructured = { _, _ -> emptyList() },
        )
        assertEquals(listOf(777L), fromUploader.map { it.id })

        // Case 2: user enters "Artist - Title", LrcLib structured search answers cleanly
        val structuredHit = lrcLibHit(id = 888L, trackName = "One More Time", artistName = "Daft Punk", durationSec = 320.0)
        val fromDash = ManualLyricsSearch.searchLrcLibWithFallbacks(
            query = "Daft Punk - One More Time",
            track = LyricsSearchTrack("1", "Other", "Other", null, 320_000L),
            searchByQuery = { emptyList() },
            searchStructured = { t, a ->
                if (t == "One More Time" && a == "Daft Punk") listOf(structuredHit) else emptyList()
            },
        )
        assertEquals(listOf(888L), fromDash.map { it.id })
    }

    @Test
    fun `overlay back closes search without firing page-level navigation fallback`() {
        val navKey = Any()
        val searchKey = Any()
        var navCalls = 0
        var searchCalls = 0
        try {
            DesktopBackDispatcher.register(navKey, enabled = true, isNavigationFallback = true) { navCalls++ }
            // With no overlay open, onOverlayBack leaves page navigation untouched
            assertFalse(DesktopBackDispatcher.onOverlayBack())
            assertEquals(0, navCalls)

            // With an overlay (e.g. search dialog / LyricsScreen search) open, onOverlayBack dismisses it
            DesktopBackDispatcher.register(searchKey, enabled = true, isNavigationFallback = false) { searchCalls++ }
            assertTrue(DesktopBackDispatcher.onOverlayBack())
            assertEquals(1, searchCalls)
            assertEquals(0, navCalls)

            // Escape (onBack) still invokes fallback when no overlay is active
            DesktopBackDispatcher.unregister(searchKey)
            assertTrue(DesktopBackDispatcher.onBack())
            assertEquals(1, navCalls)
        } finally {
            DesktopBackDispatcher.unregister(searchKey)
            DesktopBackDispatcher.unregister(navKey)
        }
    }
}
