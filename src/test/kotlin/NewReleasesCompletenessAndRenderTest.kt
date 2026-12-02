import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.spotify.SpotifyAlbum
import com.alananasss.kittytune.data.spotify.SpotifyArtistRef
import com.alananasss.kittytune.data.spotify.SpotifyRepository
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.common.InlineSectionHeader
import com.alananasss.kittytune.ui.profile.AllReleasesScreen
import com.alananasss.kittytune.ui.profile.ArtistRelease
import com.alananasss.kittytune.ui.profile.ArtistReleaseStrip
import com.alananasss.kittytune.ui.profile.ReleaseDate
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.theme.getDynamicTypography
import org.jetbrains.skia.EncodedImageFormat
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Locale

class NewReleasesCompletenessAndRenderTest {

    @Test
    fun `parseSpotifyDate preserves full release dates before falling back to year`() {
        val fullIso = JSONObject(mapOf("year" to 2025, "month" to 9, "day" to 15, "precision" to "DAY", "isoString" to "2025-09-15T00:00:00Z"))
        val parsedIso = SpotifyRepository.parseSpotifyDate(fullIso)
        assertEquals("2025-09-15T00:00:00Z", parsedIso)
        assertEquals(LocalDate.of(2025, 9, 15), ReleaseDate.parse(parsedIso))
        assertEquals("Sep 15, 2025", ReleaseDate.shortFormat(ReleaseDate.parse(parsedIso)!!, Locale.ENGLISH))

        val ymdFieldsOnly = JSONObject(mapOf("year" to 2026, "month" to 3, "day" to 4))
        assertEquals("2026-03-04", SpotifyRepository.parseSpotifyDate(ymdFieldsOnly))

        val yearOnlyPrecision = JSONObject(mapOf("year" to 2020, "precision" to "YEAR", "isoString" to "2020-01-01T00:00:00Z"))
        assertEquals("2020", SpotifyRepository.parseSpotifyDate(yearOnlyPrecision))

        assertEquals("2025-09-15", SpotifyRepository.parseSpotifyDate(null, "2025-09-15"))
    }

    @Test
    fun `more than thirty releases stay ordered newest leftmost to oldest rightmost without truncation`() {
        val artist = User(id = 77L, username = "Liked Artist", avatarUrl = null)
        val scTracks = (1..25).map { idx ->
            val day = LocalDate.of(2025, 9, 1).plusDays(idx.toLong())
            Track(
                id = idx.toLong(),
                title = "Track $idx",
                artworkUrl = null,
                durationMs = 120_000L,
                user = artist,
                releaseDate = day.toString(),
                createdAt = day.toString(),
            )
        }
        val spotifySingles = (1..15).map { idx ->
            val day = LocalDate.of(2026, 1, 1).plusDays(idx.toLong())
            SpotifyAlbum(
                id = "sp_$idx",
                name = "Single $idx",
                artists = listOf(SpotifyArtistRef("art_1", "Spotify Fav")),
                releaseDate = "${day}T00:00:00Z",
                releaseType = "SINGLE",
                totalTracks = 1,
            ).toPlaylist()
        }

        val ordered = ArtistRelease.latestOf(scTracks, spotifySingles)
        assertEquals(40, ordered.size)
        assertEquals(LocalDate.of(2026, 1, 16), ordered.first().day)
        assertEquals(LocalDate.of(2025, 9, 2), ordered.last().day)
    }

    @Test
    fun `renders large clickable New releases section header, short dates, and detailed screen`() {
        val previous = Strings.appLanguage
        val artist = User(id = 42L, username = "kai angel", avatarUrl = null)
        val releases = listOf(
            ArtistRelease.Song(
                Track(id = 1L, title = "newest track", artworkUrl = null, durationMs = 130_000L, user = artist, releaseDate = "2026-11-28"),
            ),
            ArtistRelease.Record(
                SpotifyAlbum(
                    id = "alb_mid",
                    name = "sep drop",
                    artists = listOf(SpotifyArtistRef("a1", "kai angel")),
                    releaseDate = "2025-09-15T00:00:00Z",
                    releaseType = "ALBUM",
                    totalTracks = 12,
                ).toPlaylist().let { pl -> pl.copy(user = pl.user?.copy(username = "kai angel")) },
            ),
            ArtistRelease.Song(
                Track(id = 3L, title = "older track", artworkUrl = null, durationMs = 140_000L, user = artist, releaseDate = "2024-02-01"),
            ),
        )

        try {
            for (lang in listOf("en", "ru")) {
                Strings.appLanguage = lang
                val scene = ImageComposeScene(width = 960, height = 900) {
                    SoundTuneTheme(
                        themeMode = AppThemeMode.DARK,
                        dynamicColor = false,
                        pureBlack = false,
                        keyColor = 0xFF829ADF.toInt(),
                        colorStyle = "Expressive",
                        typography = getDynamicTypography(true, 400, 100f, 0f, 0f, 0f, 14f),
                    ) {
                        Column(
                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Column {
                                InlineSectionHeader(
                                    title = str("home_from_your_artists"),
                                    subtitle = str("home_releases_order"),
                                    titleStyle = MaterialTheme.typography.headlineSmall,
                                    actionTooltip = str("btn_see_all"),
                                    arrowSize = 26.dp,
                                    onAction = {},
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                                )
                                ArtistReleaseStrip(releases = releases, onOpen = {})
                            }
                            Box(Modifier.height(480.dp)) {
                                AllReleasesScreen(
                                    title = str("home_from_your_artists"),
                                    releases = releases,
                                    onBack = {},
                                    onOpen = {},
                                )
                            }
                        }
                    }
                }
                try {
                    scene.render(0)
                    val out = File("build/previews/new-releases-$lang.png").apply { parentFile.mkdirs() }
                    scene.render(2_000_000_000L).use { img ->
                        img.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) }
                    }
                } finally {
                    scene.close()
                }
            }
        } finally {
            Strings.appLanguage = previous
        }
    }
}
