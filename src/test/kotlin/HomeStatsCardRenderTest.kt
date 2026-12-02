import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.ListeningStatsEvent
import com.alananasss.kittytune.data.local.TopArtistResult
import com.alananasss.kittytune.ui.main.HomeStatsDays
import com.alananasss.kittytune.ui.main.HomeStatsSummary
import com.alananasss.kittytune.ui.main.StatsCardContent
import com.alananasss.kittytune.ui.main.resolveTopArtistCovers
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.theme.getDynamicTypography
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.test.assertEquals

/**
 * Verifies the home listening statistics card across compact, medium-wide, and large desktop widths,
 * and ensures missing/default SoundCloud avatars fall back to track artwork from the same 7-day window.
 */
class HomeStatsCardRenderTest {

    @Test
    fun `resolveTopArtistCovers falls back to real avatar or highest-listen track cover`() {
        val artists = listOf(
            TopArtistResult("RealAvatarArtist", "https://i1.sndcdn.com/avatars-real-large.jpg", 1L, null, "soundcloud", 5, 600_000L),
            TopArtistResult("DefaultAvatarArtist", "https://a1.sndcdn.com/images/default_avatar_large.png", 2L, null, "soundcloud", 4, 400_000L),
            TopArtistResult("CollabOnlyArtist", null, null, null, "soundcloud", 2, 250_000L),
        )
        val events = listOf(
            ListeningStatsEvent(
                trackId = 10L, trackTitle = "Small Track", artistName = "DefaultAvatarArtist",
                artistAvatarUrl = "https://a1.sndcdn.com/images/default_avatar_large.png",
                artworkUrl = "https://i1.sndcdn.com/artworks-small.jpg",
                eventType = "PLAY_COMPLETE", listenDurationMs = 100_000L, trackDurationMs = 100_000L, timestamp = 1_000L,
            ),
            ListeningStatsEvent(
                trackId = 11L, trackTitle = "Top Track", artistName = "DefaultAvatarArtist",
                artistAvatarUrl = "https://a1.sndcdn.com/images/default_avatar_large.png",
                artworkUrl = "https://i1.sndcdn.com/artworks-top.jpg",
                eventType = "PLAY_COMPLETE", listenDurationMs = 300_000L, trackDurationMs = 300_000L, timestamp = 2_000L,
            ),
            ListeningStatsEvent(
                trackId = 12L, trackTitle = "Collab Track", artistName = "RealAvatarArtist, CollabOnlyArtist",
                artistAvatarUrl = "https://i1.sndcdn.com/avatars-real-large.jpg",
                artworkUrl = "https://i1.sndcdn.com/artworks-collab.jpg",
                eventType = "PLAY_COMPLETE", listenDurationMs = 250_000L, trackDurationMs = 250_000L, timestamp = 3_000L,
            ),
        )

        val resolved = resolveTopArtistCovers(artists, events)
        assertEquals("https://i1.sndcdn.com/avatars-real-large.jpg", resolved[0].artworkUrl)
        assertEquals("https://i1.sndcdn.com/artworks-top.jpg", resolved[1].artworkUrl)
        assertEquals("https://i1.sndcdn.com/artworks-collab.jpg", resolved[2].artworkUrl)
    }

    @Test
    fun `renders compact medium and large stats cards cleanly`() {
        val previous = Strings.appLanguage
        val start = LocalDate.of(2026, 11, 22)
        val days = listOf(90, 150, 55, 180, 75, 120, 210).mapIndexed { index, minutes ->
            HomeStatsDays.Day(start.plusDays(index.toLong()), minutes * 60_000L)
        }
        val topThree = listOf(
            TopArtistResult("Kai Angel", null, 1L, null, "soundcloud", 42, (6 * 60 + 12) * 60_000L),
            TopArtistResult("Tyler, The Creator", null, 2L, null, "soundcloud", 24, (3 * 60 + 40) * 60_000L),
            TopArtistResult("Bring Me The Horizon & Friends", null, 3L, null, "soundcloud", 11, 45_000L),
        )
        val stats = HomeStatsSummary(
            listenedMs = (17 * 60 + 47) * 60_000L,
            uniqueTracks = 302,
            uniqueArtists = 40,
            topArtists = topThree,
            days = days,
        )

        try {
            for (lang in listOf("ru", "en", "de")) {
                Strings.appLanguage = lang
                for (dark in listOf(true, false)) {
                    val scene = ImageComposeScene(width = 1280, height = 1040) {
                        SoundTuneTheme(
                            themeMode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT,
                            dynamicColor = false,
                            pureBlack = false,
                            keyColor = 0xFF829ADF.toInt(),
                            colorStyle = "Expressive",
                            typography = getDynamicTypography(true, 400, 100f, 0f, 0f, 0f, 14f),
                        ) {
                            Column(
                                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerLow).padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                // Large screen full width (~1240dp)
                                StatsCardContent(stats, onClick = {}, onArtistClick = {})
                                // Threshold large screen (960dp)
                                Box(Modifier.width(960.dp)) {
                                    StatsCardContent(stats.copy(topArtists = topThree.take(2)), onClick = {}, onArtistClick = {})
                                }
                                // Medium-wide screen (740dp)
                                Box(Modifier.width(740.dp)) {
                                    StatsCardContent(stats, onClick = {}, onArtistClick = {})
                                }
                                // Compact screen (460dp)
                                Box(Modifier.width(460.dp)) {
                                    StatsCardContent(stats, onClick = {}, onArtistClick = {})
                                }
                            }
                        }
                    }
                    try {
                        scene.render(0)
                        val out = File("build/previews/home-stats-$lang-${if (dark) "dark" else "light"}.png")
                            .apply { parentFile.mkdirs() }
                        scene.render(2_000_000_000L).use { img ->
                            img.encodeToData(EncodedImageFormat.PNG)!!.use { out.writeBytes(it.bytes) }
                        }
                    } finally {
                        scene.close()
                    }
                }
            }
        } finally {
            Strings.appLanguage = previous
        }
    }
}
