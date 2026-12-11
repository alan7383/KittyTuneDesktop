package com.alananasss.kittytune.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.domain.Playlist
import com.alananasss.kittytune.domain.TopResult
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.TrackPublisherMetadata
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.home.SearchTopResultHeroCard
import org.jetbrains.skia.Bitmap
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchArtistsLayoutTest {

    @Test
    fun heroAvatarSizeScalesUpAndFillsHeroCard() {
        assertEquals(96.dp, searchTopMatchAvatarSize(260.dp))
        assertEquals(124.dp, searchTopMatchAvatarSize(320.dp))
        assertEquals(148.dp, searchTopMatchAvatarSize(420.dp))
    }

    @Test
    fun artistGridColumnsAdaptCleanlyToWindowWidth() {
        assertEquals(2, searchArtistGridColumns(360.dp))
        assertEquals(2, searchArtistGridColumns(420.dp))
        assertTrue(searchArtistGridColumns(820.dp) >= 4)
        assertEquals(6, searchArtistGridColumns(1400.dp))
    }

    @Test
    fun expressiveHeroCardRendersAllEntityKindsWithoutCrashing() {
        val previousLanguage = Strings.appLanguage
        try {
            Strings.appLanguage = "en"
            val artist = User(
                id = 42L,
                username = "Daft Punk",
                avatarUrl = null,
                followersCount = 250_000,
                trackCount = 48,
                verified = true,
            )
            val track = Track(
                id = 100L,
                title = "Get Lucky",
                artworkUrl = null,
                durationMs = 248_000L,
                user = artist,
                playbackCount = 12_500_000,
                publisherMetadata = TrackPublisherMetadata(artist = "Daft Punk", albumTitle = "Random Access Memories"),
            )
            val album = Playlist(
                id = 200L,
                title = "Random Access Memories",
                artworkUrl = null,
                calculatedArtworkUrl = null,
                trackCount = 13,
                user = artist,
                isAlbum = true,
                releaseDate = "2013-05-17",
            )
            val playlist = Playlist(
                id = 300L,
                title = "This Is Daft Punk",
                artworkUrl = null,
                calculatedArtworkUrl = null,
                trackCount = 45,
                user = User(id = 1L, username = "Spotify", avatarUrl = null, verified = true),
                isAlbum = false,
                likesCount = 1_400_000,
            )

            val candidates = listOf(
                TopResult.Artist(artist, 2000.0),
                TopResult.TrackMatch(track, 1900.0),
                TopResult.Album(album, 1850.0, artistName = "Daft Punk"),
                TopResult.PlaylistMatch(playlist, 1800.0),
            )

            val scheme = darkColorScheme()
            candidates.forEach { topResult ->
                val scene = ImageComposeScene(width = 440, height = 320, density = Density(1f)) {
                    MaterialTheme(colorScheme = scheme) {
                        Box(Modifier.width(420.dp).background(scheme.surface)) {
                            SearchTopResultHeroCard(
                                result = topResult,
                                onPrimaryClick = {},
                                onPlayClick = {},
                                onSecondaryAction = {},
                                isCurrentlyPlaying = topResult is TopResult.TrackMatch,
                                showTopResultBadge = true,
                            )
                        }
                    }
                }
                try {
                    scene.render(16_666_667L).close()
                    val nonSurfacePixels = scene.render(33_333_334L).use { image ->
                        Bitmap.makeFromImage(image).use { bmp ->
                            val bg = bmp.getColor(435, 315)
                            var count = 0
                            for (y in 20 until 240 step 4) {
                                for (x in 20 until 400 step 4) {
                                    if (bmp.getColor(x, y) != bg) count++
                                }
                            }
                            count
                        }
                    }
                    assertTrue(
                        nonSurfacePixels > 500,
                        "Expected expressive hero card for ${topResult.kind} to render visibly (pixels=$nonSurfacePixels)"
                    )
                } finally {
                    scene.close()
                }
            }
        } finally {
            Strings.appLanguage = previousLanguage
        }
    }

    @Test
    fun searchArtistCardFillsCellWidthWithLargeCircularAvatar() {
        val previousLanguage = Strings.appLanguage
        try {
            Strings.appLanguage = "en"
            val user = User(
                id = 77L,
                username = "Kavinsky",
                avatarUrl = null,
                followersCount = 90_000,
                trackCount = 12,
                verified = false,
            )

            val scheme = darkColorScheme(
                surface = Color.Black,
                background = Color.Black,
                surfaceContainerHigh = Color(0xFF282828),
            )
            val scene = ImageComposeScene(width = 200, height = 260, density = Density(1f)) {
                MaterialTheme(colorScheme = scheme) {
                    Box(Modifier.width(180.dp).background(Color.Black)) {
                        SearchArtistCard(
                            user = user,
                            onClick = {},
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            try {
                scene.render(16_666_667L).close()
                val diameterPx = scene.render(33_333_334L).use { image ->
                    Bitmap.makeFromImage(image).use { bmp ->
                        // 180dp card with 10dp padding -> 160dp circular avatar centered at y = 10 + 80 = 90.
                        val y = 90
                        var left = -1
                        var right = -1
                        for (x in 0 until 180) {
                            val color = bmp.getColor(x, y)
                            val maxChannel = maxOf((color shr 16) and 0xFF, (color shr 8) and 0xFF, color and 0xFF)
                            if (maxChannel >= 12) {
                                if (left == -1) left = x
                                right = x
                            }
                        }
                        if (left >= 0) right - left + 1 else 0
                    }
                }
                assertTrue(
                    diameterPx in 152..166,
                    "Grid artist card avatar should fill 180dp card minus 20dp padding (~160px, actual=$diameterPx)"
                )
            } finally {
                scene.close()
            }
        } finally {
            Strings.appLanguage = previousLanguage
        }
    }
}
