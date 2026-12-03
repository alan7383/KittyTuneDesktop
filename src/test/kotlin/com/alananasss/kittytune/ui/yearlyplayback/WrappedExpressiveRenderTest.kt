package com.alananasss.kittytune.ui.yearlyplayback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.yearlyplayback.ArtBoardTextRun
import com.alananasss.kittytune.data.yearlyplayback.ArtboardAction
import com.alananasss.kittytune.data.yearlyplayback.Block
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackState
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackTarget
import com.alananasss.kittytune.domain.User
import com.alananasss.kittytune.ui.theme.SoundTuneTheme
import com.alananasss.kittytune.ui.theme.getDynamicTypography
import java.io.File
import javax.imageio.ImageIO
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Offscreen Skia render suite for Wrapped desktop views (dark/light + widescreen/compact),
 * writing PNG verification renders to build/previews/.
 */
class WrappedExpressiveRenderTest {

    private fun sample2026Blocks(): List<Block> = listOf(
        Block.ArtBoard(
            artboardId = "intro",
            durationMs = 6000,
            index = 0,
        ),
        Block.ArtBoard(
            artboardId = "topTracks",
            durationMs = 9000,
            index = 1,
            textRuns = listOf(
                ArtBoardTextRun("track1", "Hyperlight"),
                ArtBoardTextRun("artist1", "Lumina"),
                ArtBoardTextRun("track2", "velvet.wav"),
                ArtBoardTextRun("artist2", "Nori"),
                ArtBoardTextRun("track3", "Glass Coast"),
                ArtBoardTextRun("artist3", "Sora"),
                ArtBoardTextRun("track4", "Night Drive"),
                ArtBoardTextRun("artist4", "Kairo"),
                ArtBoardTextRun("track5", "Echoes"),
                ArtBoardTextRun("artist5", "Mizu"),
            ),
        ),
        Block.ArtBoard(
            artboardId = "topArtists",
            durationMs = 9000,
            index = 2,
            textRuns = listOf(
                ArtBoardTextRun("artist1", "Lumina"),
                ArtBoardTextRun("time1", "1,840 min"),
                ArtBoardTextRun("artist2", "Nori"),
                ArtBoardTextRun("time2", "1,120 min"),
                ArtBoardTextRun("artist3", "Sora"),
                ArtBoardTextRun("time3", "740 min"),
                ArtBoardTextRun("artist4", "Kairo"),
                ArtBoardTextRun("time4", "510 min"),
                ArtBoardTextRun("artist5", "Mizu"),
                ArtBoardTextRun("time5", "390 min"),
            ),
        ),
        Block.ArtBoard(
            artboardId = "topGenres",
            durationMs = 8000,
            index = 3,
            textRuns = listOf(
                ArtBoardTextRun("genre1", "UK Garage"),
                ArtBoardTextRun("genre2", "Synthwave"),
                ArtBoardTextRun("genre3", "Ambient"),
                ArtBoardTextRun("genreBott1", "Dream Pop"),
                ArtBoardTextRun("genreBott2", "Breakbeat"),
                ArtBoardTextRun("genreBott3", "Jazztronica"),
            ),
        ),
        Block.ArtBoard(
            artboardId = "topScenes",
            durationMs = 8000,
            index = 4,
            textRuns = listOf(
                ArtBoardTextRun("scene1", "Tokyo Underground"),
                ArtBoardTextRun("scene2", "London Club"),
                ArtBoardTextRun("scene3", "Berlin Dub"),
                ArtBoardTextRun("scene4", "Paris Electro"),
                ArtBoardTextRun("scene5", "Seoul Indie"),
            ),
        ),
        Block.ArtBoard(
            artboardId = "sceneIndividual",
            durationMs = 8000,
            index = 5,
            textRuns = listOf(
                ArtBoardTextRun("sceneName", "Tokyo Underground"),
                ArtBoardTextRun("minutes", "2,140 min"),
                ArtBoardTextRun("likes", "84"),
                ArtBoardTextRun("reposts", "19"),
                ArtBoardTextRun("comments", "12"),
            ),
        ),
        Block.ArtBoard(
            artboardId = "totalPlays",
            durationMs = 8000,
            index = 6,
            textRuns = listOf(
                ArtBoardTextRun("plays", "4,218"),
                ArtBoardTextRun("days", "14"),
                ArtBoardTextRun("hours", "342"),
            ),
        ),
        Block.ArtBoard(
            artboardId = "doppleganger",
            durationMs = 8000,
            index = 7,
            textRuns = listOf(
                ArtBoardTextRun("textUsername", "SoraWave"),
                ArtBoardTextRun("musicTaste", "96% match"),
            ),
        ),
        Block.ArtBoard(
            artboardId = "summary",
            durationMs = 12000,
            index = 8,
            textRuns = listOf(
                ArtBoardTextRun("topTrackTrack1", "Hyperlight"),
                ArtBoardTextRun("topTrackArtist1", "Lumina"),
                ArtBoardTextRun("topTrackTrack2", "velvet.wav"),
                ArtBoardTextRun("topTrackArtist2", "Nori"),
                ArtBoardTextRun("topArtistTrack1", "Lumina"),
                ArtBoardTextRun("topArtistArtist1", "1,840 min"),
                ArtBoardTextRun("topArtistTrack2", "Nori"),
                ArtBoardTextRun("topArtistArtist2", "1,120 min"),
                ArtBoardTextRun("genre1", "UK Garage"),
                ArtBoardTextRun("genre2", "Synthwave"),
                ArtBoardTextRun("mood1", "Atmospheric"),
                ArtBoardTextRun("mood2", "Nocturnal"),
            ),
        ),
        Block.ArtBoard(
            artboardId = "personalPlaylist",
            durationMs = 10000,
            index = 9,
            actions = listOf(
                ArtboardAction.TogglePlaylistLike(
                    trigger = "savePlaylist",
                    playlistUrn = "soundcloud:playlists:777888",
                    stateBinding = "isPlaylistSaved",
                ),
            ),
        ),
    )

    @Test
    fun renderWrappedHubAndButtonInDarkTheme() {
        renderOffscreen("wrapped-hub-guest-dark", width = 1280, height = 860, mode = AppThemeMode.DARK) {
            WrappedHubScreen(
                user = User(id = 42L, username = "Alan", avatarUrl = null, createdAt = "2020/05/01 00:00:00 +0000"),
                isGuest = true,
                onBackClick = {},
                onLaunchStory = { _, _ -> },
                onOpenPlaylist = {},
            )
        }
        renderOffscreen("wrapped-hub-button", width = 540, height = 140, mode = AppThemeMode.DARK) {
            Box(Modifier.padding(16.dp)) {
                WrappedHubButton(onClick = {})
            }
        }
        val samplePeek = WrappedPreviewPeek(
            topTrackTitle = "serrure 667 X drums",
            topTrackArtist = "kilyaaaan",
            topTrackArt = null,
            topArtistName = "Падонок 15 улицы",
            topArtistArt = null,
            hoursLabel = "424",
        )
        listOf(
            Triple("wrapped-hub-hero-indigo-dark", AppThemeMode.DARK, 0xFF4F5FFF.toInt()),
            Triple("wrapped-hub-hero-indigo-light", AppThemeMode.LIGHT, 0xFF4F5FFF.toInt()),
            Triple("wrapped-hub-hero-orange-dark", AppThemeMode.DARK, 0xFFFF6B35.toInt()),
        ).forEach { (name, mode, keyColor) ->
            renderOffscreen(name, width = 980, height = 360, mode = mode, keyColor = keyColor) {
                Box(Modifier.padding(24.dp)) {
                    FeaturedWrappedHeroCard(
                        year = 2026,
                        target = YearlyPlaybackTarget.FAN,
                        isChecking = false,
                        isStoryAvailable = true,
                        isPlaylistAvailable = true,
                        playlistUrn = "soundcloud:playlists:777888",
                        previewPeek = samplePeek,
                        onLaunchStory = {},
                        onOpenPlaylist = {},
                    )
                }
            }
        }
    }

    @Test
    fun renderStorySlidesWideCompactDarkAndLight() {
        val blocks = sample2026Blocks()
        val callbacks = WrappedSlideCallbacks()
        val slides = listOf(
            Triple("wrapped-slide-top-tracks-wide", 1, AppThemeMode.DARK to Pair(1280, 800)),
            Triple("wrapped-slide-top-genres-compact-light", 3, AppThemeMode.LIGHT to Pair(620, 800)),
            Triple("wrapped-slide-scene-individual", 5, AppThemeMode.DARK to Pair(1280, 800)),
            Triple("wrapped-slide-doppelganger", 7, AppThemeMode.DARK to Pair(1280, 800)),
            Triple("wrapped-slide-summary-light", 8, AppThemeMode.LIGHT to Pair(1280, 800)),
            Triple("wrapped-slide-personal-playlist", 9, AppThemeMode.DARK to Pair(1280, 800)),
        )

        slides.forEach { (name, blockIndex, stylePair) ->
            val (mode, size) = stylePair
            val slideBlock = blocks[blockIndex]
            renderOffscreen(name, width = size.first, height = size.second, mode = mode) {
                val palette = slidePaletteFor(slideBlock, slideBlock.index, MaterialTheme.colorScheme)
                Surface(Modifier.fillMaxSize(), color = palette.container, contentColor = palette.onContainer) {
                    CompositionLocalProvider(LocalContentColor provides palette.onContainer) {
                        Box(Modifier.fillMaxSize()) {
                            WrappedMorphingBackdrop(
                                targetPolygon = slidePolygonFor(slideBlock, slideBlock.index),
                                accentColor = palette.accent,
                            )
                            WrappedDesktopSlideStage(
                                block = slideBlock,
                                year = 2026,
                                imageAssets = emptyMap(),
                                likedPlaylistUrns = setOf("soundcloud:playlists:777888"),
                                callbacks = callbacks,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun renderBentoBoardAndSharePosters() {
        val blocks = sample2026Blocks()
        renderOffscreen("wrapped-bento-2026-dark", width = 1280, height = 860, mode = AppThemeMode.DARK) {
            WrappedBentoOverviewBoard(
                blocks = blocks,
                year = 2026,
                imageAssets = emptyMap(),
                likedPlaylistUrns = emptySet(),
                onSelectSlide = {},
                callbacks = WrappedSlideCallbacks(),
            )
        }

        val summary = buildWrappedPosterSummary(
            year = 2026,
            target = YearlyPlaybackTarget.FAN,
            blocks = blocks,
            imageAssets = emptyMap(),
            currentUser = User(42L, "Alan", null),
            activeBlock = blocks[8],
        )
        assertEquals("https://soundcloud.com/your/playback?ref=clipboard&p=a&c=0", summary.shareUrl)
        val artboardPlaylistShareUrl = buildSoundCloudShareUrl(blocks[9])
        assertEquals("https://soundcloud.com/playlists/777888?ref=clipboard&p=a&c=0", artboardPlaylistShareUrl)
        val savePlaylistShareUrl = buildSoundCloudShareUrl(
            Block.SavePlaylist(
                artboardId = "savePlaylist",
                durationMs = 5000,
                index = 10,
                backgroundTrack = null,
                playlistArtwork = "",
                backgroundImageUrl = "",
                text = "My Playback",
                activeTitle = "Saved",
                inactiveTitle = "Save",
                playlistUrn = "soundcloud:playlists:777888",
                isLiked = false,
            ),
        )
        assertEquals("https://soundcloud.com/playlists/777888?ref=clipboard&p=a&c=0", savePlaylistShareUrl)

        val storySlidePng = renderWrappedStorySlidePng(
            block = blocks[3],
            year = 2026,
            imageAssets = emptyMap(),
            likedPlaylistUrns = emptySet(),
            scheme = darkColorScheme(),
        )
        assertTrue(storySlidePng != null && storySlidePng.isNotEmpty())
        val storyDim = ImageIO.read(storySlidePng!!.inputStream())
        assertEquals(720, storyDim.width)
        assertEquals(1280, storyDim.height)

        listOf(
            "wrapped-poster-dark" to AppThemeMode.DARK,
            "wrapped-poster-light" to AppThemeMode.LIGHT,
        ).forEach { (name, mode) ->
            renderOffscreen(
                name = name,
                width = (420f * 2.25f).toInt(),
                height = (525f * 2.25f).toInt(),
                density = 2.25f,
                mode = mode,
            ) {
                WrappedPosterCanvas(
                    summary = summary,
                    topTrackBitmap = null,
                    topArtistBitmap = null,
                    modifier = Modifier.size(420.dp, 525.dp),
                )
            }
        }
    }

    @Test
    fun rendersVerticalPhoneStoryStageInsideDesktopBackdrop() {
        val blocks = sample2026Blocks()
        val slide = blocks[3]
        listOf(
            Triple("wrapped-phone-stage-dark", 1280, 820),
            Triple("wrapped-studio-split-820x630", 820, 630),
        ).forEach { (previewName, w, h) ->
            renderOffscreen(
                name = previewName,
                width = w,
                height = h,
                density = 1f,
                mode = AppThemeMode.DARK,
            ) {
                val accent = slideStudioAccentFor(slide, 3)
                val baseBg = lerp(Color(0xFF0A0B0F), accent, 0.065f)
                val content = Color(0xFFF4F4F7)
                Surface(Modifier.fillMaxSize(), color = baseBg, contentColor = content) {
                    Box(Modifier.fillMaxSize()) {
                        WrappedMorphingBackdrop(
                            targetPolygon = slidePolygonFor(slide, 3),
                            accentColor = accent,
                        )
                        CompositionLocalProvider(
                            LocalContentColor provides content,
                            LocalWrappedOnAccent provides Color(0xFF0A0B0F),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                WrappedTopHeaderBar(
                                    year = 2026,
                                    target = YearlyPlaybackTarget.FAN,
                                    slideTitle = "Genres favoris",
                                    totalSteps = 10,
                                    currentStep = 3,
                                    activeProgress = { 0.45f },
                                    isStoryMode = true,
                                    onModeChange = {},
                                    onSelectStep = {},
                                    onShare = {},
                                    onClose = {},
                                    contentColor = content,
                                    accentColor = accent,
                                    studioDarkChrome = true,
                                )
                                Box(Modifier.weight(1f)) {
                                    WrappedVerticalPhoneStoryStage(
                                        state = YearlyPlaybackState.Display(
                                            block = slide,
                                            totalBlocks = 10,
                                            durationMs = slide.durationMs,
                                        ),
                                        currentIndex = 3,
                                        year = 2026,
                                        rivBytes = null,
                                        canUseZeroCopyRive = false,
                                        forceComposeFallback = false,
                                        onRequestFallback = {},
                                        imageAssets = emptyMap(),
                                        likedPlaylistUrns = emptySet(),
                                        isPaused = false,
                                        callbacks = WrappedSlideCallbacks(),
                                        contentColor = content,
                                        accentColor = accent,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                WrappedFloatingControlPill(
                                    isStoryMode = true,
                                    canPrevious = true,
                                    canNext = true,
                                    currentStep = 3,
                                    totalSteps = 10,
                                    isPaused = false,
                                    isMuted = false,
                                    snippetTrack = null,
                                    isSnippetBuffering = false,
                                    accentColor = accent,
                                    studioDarkChrome = true,
                                    onPrevious = {},
                                    onTogglePause = {},
                                    onNext = {},
                                    onToggleMute = {},
                                    onOpenSnippetTrack = {},
                                    modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun rendersHomeAnnouncementBannerResponsiveAtNarrowAndWideWidths() {
        listOf(
            Triple("wrapped-home-banner-narrow-410", 430, 260),
            Triple("wrapped-home-banner-wide-760", 780, 160),
        ).forEach { (name, w, h) ->
            renderOffscreen(
                name = name,
                width = w,
                height = h,
                density = 1f,
                mode = AppThemeMode.DARK,
            ) {
                Box(Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) {
                    WrappedAnnouncementBannerCard(
                        year = 2026,
                        onOpenWrapped = {},
                        onDismiss = {},
                    )
                }
            }
        }
    }

    private fun renderOffscreen(
        name: String,
        width: Int,
        height: Int,
        density: Float = 1f,
        mode: AppThemeMode = AppThemeMode.DARK,
        keyColor: Int = 0xFFFF6B35.toInt(),
        content: @Composable () -> Unit,
    ) {
        val previous = Strings.appLanguage
        Strings.appLanguage = "fr"
        try {
            val scene = ImageComposeScene(width = width, height = height, density = Density(density)) {
                SoundTuneTheme(
                    themeMode = mode,
                    dynamicColor = false,
                    pureBlack = false,
                    keyColor = keyColor,
                    colorStyle = "Expressive",
                    typography = getDynamicTypography(true, 400, 100f, 0f, 0f, 0f, 14f),
                ) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        content()
                    }
                }
            }
            try {
                val output = File("build/previews/$name.png").apply { parentFile.mkdirs() }
                var frameTime = 0L
                scene.render(frameTime).close()
                repeat(100) {
                    frameTime += 16_000_000L
                    scene.render(frameTime).close()
                }
                scene.render(frameTime).use { image ->
                    image.encodeToData(EncodedImageFormat.PNG)!!.use { data -> output.writeBytes(data.bytes) }
                }
                val img = ImageIO.read(output)
                assertEquals(width, img.width)
                assertEquals(height, img.height)
            } finally {
                scene.close()
            }
        } finally {
            Strings.appLanguage = previous
        }
    }
}
