package com.alananasss.kittytune.ui.profile

import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.User
import org.junit.Test
import kotlin.test.assertEquals

class ExternalArtistRoutingTest {

    @Test
    fun `artistRouteId preserves canonical provider prefix instead of synthetic hash`() {
        val spotify = User(id = 999_111_222_333L, username = "Daft Punk", avatarUrl = null, urn = "spotify:artist:4tZwfgrHOc3mvqYlEYSvVi", permalink = "4tZwfgrHOc3mvqYlEYSvVi")
        assertEquals("spotify_artist:4tZwfgrHOc3mvqYlEYSvVi", spotify.artistRouteId("spotify"))

        val deezer = User(id = 12345L, username = "Daft Punk", avatarUrl = null, urn = "deezer:artist:27", permalink = "27")
        assertEquals("deezer_artist:27", deezer.artistRouteId("deezer"))

        val tidal = User(id = 54321L, username = "Daft Punk", avatarUrl = null, urn = "tidal:artist:1566", permalink = "1566")
        assertEquals("tidal_artist:1566", tidal.artistRouteId("tidal"))

        val qobuz = User(id = 77777L, username = "Daft Punk", avatarUrl = null, urn = "qobuz:artist:36819", permalink = "36819")
        assertEquals("qobuz_artist:36819", qobuz.artistRouteId("qobuz"))

        val sc = User(id = 42L, username = "SoundCloud Artist", avatarUrl = null)
        assertEquals("42", sc.artistRouteId("soundcloud"))
    }

    @Test
    fun `externalCollectionDestination keeps provider URNs across catalogs`() {
        val spAlbum = Playlist(id = 1L, title = "RAM", artworkUrl = null, calculatedArtworkUrl = null, trackCount = null, user = null, urn = "spotify:album:4m2880jivSbbyEGAKfITCa")
        val dzAlbum = Playlist(id = 2L, title = "RAM", artworkUrl = null, calculatedArtworkUrl = null, trackCount = null, user = null, urn = "deezer:album:6575789")
        val tdAlbum = Playlist(id = 3L, title = "RAM", artworkUrl = null, calculatedArtworkUrl = null, trackCount = null, user = null, urn = "tidal:album:20172546")
        val qbAlbum = Playlist(id = 4L, title = "RAM", artworkUrl = null, calculatedArtworkUrl = null, trackCount = null, user = null, urn = "qobuz:album:0886443919266")
        val scAlbum = Playlist(id = 5L, title = "Local", artworkUrl = null, calculatedArtworkUrl = null, trackCount = null, user = null)

        assertEquals("spotify:album:4m2880jivSbbyEGAKfITCa", externalCollectionDestination(spAlbum))
        assertEquals("deezer:album:6575789", externalCollectionDestination(dzAlbum))
        assertEquals("tidal:album:20172546", externalCollectionDestination(tdAlbum))
        assertEquals("qobuz:album:0886443919266", externalCollectionDestination(qbAlbum))
        assertEquals("5", externalCollectionDestination(scAlbum))
    }
}
