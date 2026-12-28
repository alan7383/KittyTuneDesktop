package com.alananasss.kittytune.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.player.cover.AnimatedArtwork
import com.alananasss.kittytune.ui.player.cover.MusicVideoBackground
import com.alananasss.kittytune.ui.player.cover.MusicVideoState

/**
 * The Sonora full player, after Sonora's own full screen (crates/views/src/shells/fullscreen.rs):
 *
 * - Behind it, Sonora's ambient field: five pools of the sleeve's colours folding into one another over a dark stage
 *   (see [SonoraWavesBackground]), drifting only while the music plays.
 * - The sleeve as a rounded card in its column, sized as Sonora sizes it (46% of the height, 34% of the width, at most
 *   520 dp, while the controls are up), with the title and the artist centred under it.
 * - The controls docked under them, at most 420 dp wide. After a second without the pointer travelling they go to
 *   sleep, and the sleeve grows into the room they leave (56%, 40%, 560 dp), as Sonora's does.
 * - The other column: a pill switching between the words and what plays next. The way out in the corner.
 */
@Composable
internal fun SonoraFullPlayer(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    @Suppress("UNUSED_PARAMETER") drift: () -> Float,
    musicVideo: MusicVideoState,
    showText: Boolean,
    onToggleText: () -> Unit,
    quickSettingsOpen: Boolean,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
) {
    com.alananasss.kittytune.core.MovesSmoothly()
    val track = viewModel.uiCurrentTrack ?: return
    var showQueue by remember { mutableStateOf(false) }
    val chrome = rememberChromeAwake(keepAwake = !viewModel.uiIsPlaying || quickSettingsOpen || viewModel.showMenuSheet || viewModel.isSearchingLyrics)
    // 1 once the controls are asleep: the sleeve grows by it and the controls leave by it.
    val hide by animateFloatAsState(
        if (chrome.awake) 0f else 1f,
        spring(dampingRatio = 1f, stiffness = 120f),
        label = "sonoraHide",
    )
    val panelShare by animateFloatAsState(
        if (showText) 1f else 0f,
        spring(dampingRatio = 0.9f, stiffness = 240f),
        label = "sonoraPanel",
    )
    // The field's colours: the sleeve's accent and its second colour, as Sonora samples them.
    val accent = com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor?.let { Color(it) } ?: palette.mesh.firstOrNull() ?: palette.base
    val second = palette.mesh.getOrNull(1)
    val fieldColors = remember(accent, second) { sonoraWaveColors(accent, second) }
    val seconds = rememberPlaybackAngle(playing = { viewModel.uiIsPlaying && !musicVideo.isShowing }, degreesPerSecond = 1f, wrap = FIELD_TIME_WRAP)

    BoxWithConstraints(Modifier.fillMaxSize().wakesChrome(chrome)) {
        SonoraWavesBackground(fieldColors, SONORA_STAGE, seconds = { seconds.value }, modifier = Modifier.fillMaxSize())
        MusicVideoBackground(musicVideo, viewModel.playerPrefs)

        val viewportHeight = maxHeight
        val viewportWidth = maxWidth
        val portrait = viewportHeight > viewportWidth
        // Sonora's fit: the smaller of a share of the height, a share of the width and a ceiling, from the
        // awake size to the resting one as the controls sleep.
        fun fit(tall: Float, wide: Float, ceiling: Dp): Dp = minOf(viewportHeight * tall, viewportWidth * wide, ceiling)
        val near = if (portrait) fit(COVER_TALL_TIGHT, COVER_WIDE_TIGHT, viewportWidth) else fit(COVER_TALL, COVER_WIDE, COVER_MAX)
        val far = if (portrait) fit(COVER_TALL_TIGHT_REST, COVER_WIDE_TIGHT, viewportWidth) else fit(COVER_TALL_REST, COVER_WIDE_REST, COVER_MAX_REST)
        val side = (near + (far - near) * hide).coerceAtLeast(COVER_MIN)

        Row(Modifier.fillMaxSize().padding(start = PAGE_SIDE, end = PAGE_SIDE, top = 56.dp, bottom = 24.dp)) {
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                SonoraCover(viewModel, track.fullResArtwork, side)
                Spacer(Modifier.height(20.dp))
                SonoraMeta(viewModel, palette, Modifier.width(maxOf(side, DECK_MAX)))
                AnimatedVisibility(
                    visible = chrome.awake,
                    enter = fadeIn(tween(220)) + expandVertically(tween(320), expandFrom = Alignment.Top),
                    exit = fadeOut(tween(500)) + shrinkVertically(tween(700), shrinkTowards = Alignment.Top),
                ) {
                    Column {
                        Spacer(Modifier.height(20.dp))
                        SonoraDeck(viewModel, palette, showText, onToggleText, Modifier.width(DECK_MAX))
                    }
                }
            }
            if (!portrait && panelShare > 0.01f) {
                Spacer(Modifier.width(ROW_GAP * panelShare))
                Column(
                    Modifier.weight(panelShare).fillMaxHeight().graphicsLayer { alpha = panelShare },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SonoraPill(showQueue, { showQueue = it }, palette)
                    Spacer(Modifier.height(16.dp))
                    AnimatedContent(
                        targetState = showQueue || !viewModel.hasLyrics,
                        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                        label = "sonoraPanel",
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) { queue ->
                        if (queue) {
                            UpNextList(viewModel, titleColor = palette.bright, subtitleColor = palette.dim, modifier = Modifier.fillMaxSize(), header = false)
                        } else {
                            Box(Modifier.fillMaxSize()) { LyricsOnCoverColour(viewModel, palette) }
                        }
                    }
                }
            }
        }

        // The corner: search, settings and the way out, frosted, asleep with the rest.
        Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = FROST),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).graphicsLayer { alpha = 1f - hide },
        ) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                com.alananasss.kittytune.ui.together.TogetherSyncBadge()
                com.alananasss.kittytune.ui.together.TogetherReactionButton(tint = palette.dim)
                QuietButton(Icons.Rounded.Search, str("lyrics_manual_search"), if (viewModel.isSearchingLyrics) palette.bright else palette.dim, onClick = onSearch)
                QuietButton(Icons.Rounded.Tune, str("pref_lyrics_title"), if (quickSettingsOpen) palette.bright else palette.dim, onClick = onSettings)
                QuietButton(Icons.Rounded.CloseFullscreen, str("lyrics_exit_fullscreen"), palette.dim, onClick = onExit)
            }
        }
    }
}

// Sonora's cover fit (fullscreen.rs): shares of the height and width, and the ceilings, awake and at rest.
private const val COVER_TALL = 0.46f
private const val COVER_WIDE = 0.34f
private const val COVER_TALL_REST = 0.56f
private const val COVER_WIDE_REST = 0.40f
private const val COVER_TALL_TIGHT = 0.6f
private const val COVER_WIDE_TIGHT = 0.86f
private const val COVER_TALL_TIGHT_REST = 0.72f
private val COVER_MIN: Dp = 96.dp
private val COVER_MAX: Dp = 520.dp
private val COVER_MAX_REST: Dp = 560.dp

/** The seek bar and transport's widest (Sonora's `SEEK_MAX`). */
private val DECK_MAX: Dp = 420.dp
private val PAGE_SIDE: Dp = 32.dp
private val ROW_GAP: Dp = 32.dp

/** How much white the frosted controls carry over the field. */
private const val FROST = 0.08f

/** Where the field's clock starts over: long enough that nobody sits through one. */
private const val FIELD_TIME_WRAP = 100_000f

/** The sleeve as a rounded card over the field. */
@Composable
private fun SonoraCover(viewModel: PlayerViewModel, artworkUrl: String?, side: Dp) {
    val shape = RoundedCornerShape(COVER_RADIUS)
    CoverWithMoments(viewModel, Modifier.size(side)) {
        AnimatedArtwork(
            artworkUrl = artworkUrl,
            animatedCoverUrl = viewModel.uiCurrentAnimatedCoverUrl,
            isPlaying = viewModel.uiIsPlaying,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(side)
                .shadow(24.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.5f))
                .clip(shape),
        )
    }
}

private val COVER_RADIUS: Dp = 20.dp

/** Title and artist, centred under the sleeve, with the stacked shadow Sonora gives them over the field. */
@Composable
private fun SonoraMeta(viewModel: PlayerViewModel, palette: FullPlayerPalette, modifier: Modifier) {
    val track = viewModel.uiCurrentTrack ?: return
    val shadow = Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 8f)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            track.title.orEmpty(),
            style = MaterialTheme.typography.titleLarge.copy(shadow = shadow),
            fontWeight = FontWeight.Bold,
            color = palette.bright,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            track.displayArtist,
            style = MaterialTheme.typography.bodyLarge.copy(shadow = shadow),
            color = palette.dim,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The docked controls: seek bar, transport and volume, frosted over the field. */
@Composable
private fun SonoraDeck(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    showText: Boolean,
    onToggleText: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        FullPlayerSeekBar(viewModel, palette)
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            QuietButton(
                if (viewModel.uiIsLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                str("player_like"),
                if (viewModel.uiIsLiked) palette.bright else palette.dim,
                onClick = { viewModel.toggleLike() },
            )
            QuietButton(Icons.Rounded.Shuffle, "Shuffle", if (viewModel.uiShuffleEnabled) palette.bright else palette.dim.copy(alpha = 0.6f), onClick = { viewModel.toggleShuffle() })
            QuietButton(Icons.Rounded.SkipPrevious, str("player_previous"), palette.bright, size = 30.dp, onClick = { viewModel.smartPrevious() })
            QuietButton(
                if (viewModel.uiIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                str("player_play_pause"),
                palette.bright,
                size = 40.dp,
                onClick = { viewModel.togglePlayPause() },
            )
            QuietButton(Icons.Rounded.SkipNext, str("player_next"), palette.bright, size = 30.dp, onClick = { viewModel.playNext() })
            QuietButton(
                if (viewModel.uiRepeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                "Repeat",
                if (viewModel.uiRepeatMode != RepeatMode.NONE) palette.bright else palette.dim.copy(alpha = 0.6f),
                onClick = { viewModel.toggleRepeatMode() },
            )
            QuietButton(Icons.Rounded.Lyrics, str("player_lyrics"), if (showText) palette.bright else palette.dim, onClick = onToggleText)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { FullPlayerVolumeBar(viewModel, palette) }
            QuietButton(
                Icons.Rounded.MoreHoriz,
                str("btn_more"),
                if (viewModel.showMenuSheet) palette.bright else palette.dim,
                onClick = { viewModel.uiCurrentTrack?.let { viewModel.showTrackOptions(it, fromPlayer = true) } },
            )
        }
    }
}

/** Sonora's pill over the panel: the words or what plays next, frosted over the field. */
@Composable
private fun SonoraPill(showQueue: Boolean, onChange: (Boolean) -> Unit, palette: FullPlayerPalette, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = FROST),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier,
    ) {
        Row(Modifier.padding(4.dp)) {
            listOf(false to str("player_lyrics"), true to str("queue_up_next")).forEach { (queue, label) ->
                val selected = queue == showQueue
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) palette.bright else palette.dim,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onChange(queue) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}
