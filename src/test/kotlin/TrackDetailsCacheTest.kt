package com.alananasss.kittytune.ui.track

import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.User
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** A track's page comes back as it was left, and its lists open in the order that matters (round 2, item 11). */
class TrackDetailsCacheTest {

    private fun snapshot(takenAtMs: Long) = TrackDetailsCache.Snapshot(
        track = null, likers = emptyList(), reposters = emptyList(), playlists = emptyList(), related = emptyList(),
        likersNext = "next", repostersNext = null, playlistsNext = null, relatedNext = null,
        usersByFollowers = true, playlistsByLikes = true, takenAtMs = takenAtMs,
    )

    @Test
    fun `a page opened a few minutes ago comes back without asking again`() {
        TrackDetailsCache.put(901L, snapshot(takenAtMs = 1_000L))
        assertNotNull(TrackDetailsCache.get(901L, nowMs = 1_000L + 5 * 60_000L))
        assertEquals("next", TrackDetailsCache.get(901L, nowMs = 2_000L)?.likersNext)
    }

    @Test
    fun `after ten minutes it is asked for again, since likes keep arriving`() {
        TrackDetailsCache.put(902L, snapshot(takenAtMs = 1_000L))
        assertNull(TrackDetailsCache.get(902L, nowMs = 1_000L + TrackDetailsCache.TTL_MS))
    }

    @Test
    fun `a track never opened has nothing kept`() {
        assertNull(TrackDetailsCache.get(903L))
    }

    private fun user(id: Long, followers: Int) = User(id = id, username = "u$id", avatarUrl = null, followersCount = followers)

    private fun playlist(id: Long, likes: Int) = Playlist(
        id = id, title = "p$id", artworkUrl = null, calculatedArtworkUrl = null, trackCount = 5, user = null, likesCount = likes,
    )

    @Test
    fun `people open by followers, most first, and go back to the order they came in`() {
        val arrived = listOf(user(1, 10), user(2, 5_000), user(3, 300))
        assertEquals(listOf(2L, 3L, 1L), TrackDetailOrder.users(arrived, byFollowers = true).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), TrackDetailOrder.users(arrived, byFollowers = false).map { it.id })
    }

    @Test
    fun `playlists open by likes`() {
        val arrived = listOf(playlist(1, 2), playlist(2, 90), playlist(3, 30))
        assertEquals(listOf(2L, 3L, 1L), TrackDetailOrder.playlists(arrived, byLikes = true).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), TrackDetailOrder.playlists(arrived, byLikes = false).map { it.id })
    }

    @Test
    fun `upgradeLimitTo200 rewrites any limit query param or appends it`() {
        assertEquals(
            "https://api-v2.soundcloud.com/tracks/1/playlists?offset=50&limit=200",
            TrackDetailViewModel.upgradeLimitTo200("https://api-v2.soundcloud.com/tracks/1/playlists?offset=50&limit=50"),
        )
        assertEquals(
            "https://api-v2.soundcloud.com/tracks/1/playlists?limit=200&linked_partitioning=1",
            TrackDetailViewModel.upgradeLimitTo200("https://api-v2.soundcloud.com/tracks/1/playlists?limit=20&linked_partitioning=1"),
        )
        assertEquals(
            "https://api-v2.soundcloud.com/tracks/1/playlists?offset=10&limit=200",
            TrackDetailViewModel.upgradeLimitTo200("https://api-v2.soundcloud.com/tracks/1/playlists?offset=10"),
        )
        assertNull(TrackDetailViewModel.upgradeLimitTo200(null))
        assertNull(TrackDetailViewModel.upgradeLimitTo200("   "))
    }

    @Test
    fun `parseTrackTags handles quoted phrases and deduplicates case-insensitively`() {
        assertEquals(
            listOf("Hip-Hop/Rap", "Minecraft", "c418", "Ambient Piano"),
            parseTrackTags("\"Hip-Hop/Rap\" Minecraft c418 \"Ambient Piano\" minecraft"),
        )
        assertEquals(emptyList(), parseTrackTags(null))
    }

    @Test
    fun `formatTrackLicense formats standard SoundCloud license codes`() {
        assertEquals("All rights reserved", formatTrackLicense("all-rights-reserved"))
        assertEquals("CC BY-NC-SA", formatTrackLicense("cc-by-nc-sa"))
        assertNull(formatTrackLicense("  "))
    }

    @Test
    fun `snapshot keeps separate recent and popular playlist pagination cursors`() {
        val snap = TrackDetailsCache.Snapshot(
            track = null,
            likers = emptyList(),
            reposters = emptyList(),
            playlists = emptyList(),
            playlistsPopular = emptyList(),
            related = emptyList(),
            likersNext = null,
            repostersNext = null,
            playlistsNext = "recent-cursor",
            playlistsPopularNext = "popular-cursor",
            relatedNext = null,
            usersByFollowers = true,
            playlistsByLikes = true,
            takenAtMs = 5_000L,
        )
        TrackDetailsCache.put(904L, snap)
        val restored = TrackDetailsCache.get(904L, nowMs = 6_000L)
        assertNotNull(restored)
        assertEquals("recent-cursor", restored.playlistsNext)
        assertEquals("popular-cursor", restored.playlistsPopularNext)
    }
}
