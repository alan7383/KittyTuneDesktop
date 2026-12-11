package com.alananasss.kittytune.ui.profile

import com.alananasss.kittytune.domain.*
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class ReleaseShelfMemoryTest {
    private fun song(id: Long, albumId: String? = null) = Track(
        id = id, title = "Song $id", artworkUrl = "https://a/$id-large.jpg", durationMs = 1000,
        user = User(7, "Artist", null), media = Media(listOf(Transcoding("u", "p", Format("hls", "audio")))),
        description = "long", waveformUrl = "w", createdAt = "2026-01-%02dT00:00:00Z".format(id), policy = "ALLOW",
        publisherMetadata = TrackPublisherMetadata(artist = "Artist", albumId = albumId, id = "$id", urn = "soundcloud:tracks:$id"),
    )

    private val album = Playlist(
        id = 50, title = "Album", artworkUrl = null, calculatedArtworkUrl = null, trackCount = 1, user = User(7, "Artist", null),
        tracks = listOf(song(1)), isAlbum = true, createdAt = "2026-02-01T00:00:00Z", description = "long",
    )

    @Test
    fun `the shelf shows and orders exactly the same releases`() {
        val full = ArtistRelease.latestOf((1L..20L).map { song(it) } + song(21, albumId = "50"), listOf(album))
        val kept = full.forShelf()
        fun List<ArtistRelease>.shown() = map { listOf(it.key, it.title, it.artist, it.artworkUrl, it.day) }
        assertEquals(full.shown(), kept.shown())
        // The shelf merges every artist again: the album must still claim its own tracks.
        val merged = ArtistRelease.latestOf(
            kept.filterIsInstance<ArtistRelease.Song>().map { it.track } + song(1),
            kept.filterIsInstance<ArtistRelease.Record>().map { it.playlist },
        )
        assertEquals(full.shown(), merged.shown())
    }

    @Test
    fun `only the newest songs keep their streams and the artist is shared`() {
        val songs = ArtistRelease.latestOf((1L..20L).map { song(it) }, emptyList()).forShelf().map { (it as ArtistRelease.Song).track }
        assertNotNull(songs.first().media)
        assertEquals(5, songs.count { it.media != null })
        assertNull(songs.last().description)
        assertEquals("ALLOW", songs.last().policy)
        assertSame(songs.first().user, songs.last().user)
        assertSame(songs.first().publisherMetadata, songs.last().publisherMetadata)
    }
}
