package com.alananasss.kittytune.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.player.cover.AnimatedArtwork
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The Sonora full player (tester's list, 1): the sleeve fills one half of the screen, drifting slowly while the music
 * plays and melting into the background at its inner edge, the words take the other half, and the transport sits on
 * a contrasted plate under the sleeve so it never blends into the art.
 *
 * After Sonora's own full screen: a pill switches the half beside the sleeve between the words and what plays next,
 * the controls sleep once the pointer has rested (the title stays), and the leave button sits in a pill in the corner.
 */
@Composable
internal fun SonoraFullPlayer(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    drift: () -> Float,
    showText: Boolean,
    onToggleText: () -> Unit,
    quickSettingsOpen: Boolean,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
) {
    val track = viewModel.uiCurrentTrack ?: return
    var showQueue by remember { mutableStateOf(false) }
    val chrome = rememberChromeAwake(keepAwake = !viewModel.uiIsPlaying || quickSettingsOpen || viewModel.showMenuSheet)
    val chromeAlpha = chromeAlpha(chrome)
    // How much of the width the half beside the sleeve has: it closes when the words are hidden, and the sleeve
    // takes the whole screen.
    val besideShare by animateFloatAsState(
        if (showText) 1f else 0f,
        spring(dampingRatio = 0.88f, stiffness = 280f),
        label = "sonoraBeside",
    )

    BoxWithConstraints(Modifier.fillMaxSize().wakesChrome(chrome)) {
        val portrait = maxHeight > maxWidth
        val sleeveWidth = if (portrait) maxWidth else maxWidth * (1f - 0.5f * besideShare)
        val sleeveHeight = if (portrait) maxHeight * (1f - 0.42f * besideShare) else maxHeight

        // The sleeve, edge to edge on its half, drifting.
        SonoraSleeve(
            viewModel = viewModel,
            artworkUrl = track.fullResArtwork,
            drift = drift,
            fadeEnd = !portrait && besideShare > 0.01f,
            fadeBottom = true,
            modifier = Modifier.size(sleeveWidth, sleeveHeight),
        )

        // The other half: the words, or what plays next.
        if (besideShare > 0.01f) {
            val besideModifier = if (portrait) {
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.42f * besideShare + 0.0001f)
                    .padding(start = 24.dp, end = 24.dp, bottom = DECK_ROOM_PORTRAIT)
            } else {
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.5f)
                    .padding(start = 16.dp, end = 40.dp, top = 76.dp, bottom = 32.dp)
            }
            Column(besideModifier.graphicsLayer { alpha = besideShare }) {
                SonoraPill(
                    showQueue = showQueue,
                    onChange = { showQueue = it },
                    palette = palette,
                    modifier = Modifier.graphicsLayer { alpha = chromeAlpha.coerceAtLeast(0.35f) },
                )
                Spacer(Modifier.height(12.dp))
                AnimatedContent(
                    targetState = showQueue || !viewModel.hasLyrics,
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                    label = "sonoraBeside",
                    modifier = Modifier.weight(1f),
                ) { queue ->
                    if (queue) {
                        UpNextList(viewModel, titleColor = palette.bright, subtitleColor = palette.dim, modifier = Modifier.fillMaxSize(), header = false)
                    } else {
                        Box(Modifier.fillMaxSize()) { LyricsOnCoverColour(viewModel, palette) }
                    }
                }
            }
        }

        // Under the sleeve: what is playing, and the plate the controls sit on.
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 40.dp, bottom = 32.dp, end = 24.dp)
                .widthIn(max = (sleeveWidth - 64.dp).coerceIn(280.dp, 560.dp)),
        ) {
            SonoraCredit(viewModel, palette)
            Spacer(Modifier.height(16.dp))
            SonoraDeck(
                viewModel = viewModel,
                palette = palette,
                showText = showText,
                onToggleText = onToggleText,
                modifier = Modifier.graphicsLayer { alpha = chromeAlpha },
            )
        }

        // The corner: search, settings and the way out, in one pill.
        Surface(
            shape = CircleShape,
            color = palette.base.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).graphicsLayer { alpha = chromeAlpha.coerceAtLeast(0.25f) },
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

/** Room the deck takes at the bottom of a tall window, kept clear by the words above it. */
private val DECK_ROOM_PORTRAIT: Dp = 250.dp

/**
 * The sleeve filling its half: cropped to cover it, slowly drifting and breathing while the music plays (the drift
 * is the background's clock, which glides to a halt on pause), and melting into the screen at its inner edge and
 * at the bottom, where the controls sit over it.
 */
@Composable
private fun SonoraSleeve(
    viewModel: PlayerViewModel,
    artworkUrl: String?,
    drift: () -> Float,
    fadeEnd: Boolean,
    fadeBottom: Boolean,
    modifier: Modifier,
) {
    val endFade by animateFloatAsState(if (fadeEnd) 1f else 0f, tween(400), label = "sleeveEndFade")
    Box(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; clip = true }
            .drawWithContent {
                drawContent()
                if (endFade > 0f) {
                    drawRect(
                        Brush.horizontalGradient(
                            0f to Color.Black,
                            (1f - 0.42f * endFade) to Color.Black,
                            1f to Color.Black.copy(alpha = 1f - endFade),
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (fadeBottom) {
                    drawRect(
                        Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Black.copy(alpha = 0.18f)),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    ) {
        AnimatedArtwork(
            artworkUrl = artworkUrl,
            animatedCoverUrl = viewModel.uiCurrentAnimatedCoverUrl,
            isPlaying = viewModel.uiIsPlaying,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                // Two slow waves, so the movement never repeats in a way the eye catches.
                val t = drift() * 2f * PI.toFloat()
                val breath = SLEEVE_ZOOM + SLEEVE_BREATH * sin(t * 0.5f)
                scaleX = breath
                scaleY = breath
                translationX = size.width * SLEEVE_PAN * cos(t * 0.37f)
                translationY = size.height * SLEEVE_PAN * sin(t * 0.29f)
            },
        )
    }
}

/** Zoomed past the edges, so the drift never shows one. */
private const val SLEEVE_ZOOM = 1.12f
private const val SLEEVE_BREATH = 0.04f
private const val SLEEVE_PAN = 0.025f

/** Title and artist, large, with a soft shadow so they hold over any part of the sleeve. */
@Composable
private fun SonoraCredit(viewModel: PlayerViewModel, palette: FullPlayerPalette) {
    val track = viewModel.uiCurrentTrack ?: return
    val shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 18f)
    Text(
        track.title.orEmpty(),
        style = MaterialTheme.typography.headlineLarge.copy(shadow = shadow),
        fontWeight = FontWeight.ExtraBold,
        color = palette.bright,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Text(
        track.displayArtist,
        style = MaterialTheme.typography.titleLarge.copy(shadow = shadow),
        color = palette.bright.copy(alpha = 0.78f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The plate under the sleeve: the seek bar, the transport with a play button that stands out in the sleeve's own
 * colour, and the volume. Contrasted against the art on purpose, so it is never lost in it.
 */
@Composable
private fun SonoraDeck(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    showText: Boolean,
    onToggleText: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = palette.base.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        shadowElevation = 12.dp,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            FullPlayerSeekBar(viewModel, palette)
            Spacer(Modifier.height(6.dp))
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
                QuietButton(
                    Icons.Rounded.Shuffle,
                    "Shuffle",
                    if (viewModel.uiShuffleEnabled) palette.bright else palette.dim.copy(alpha = 0.6f),
                    onClick = { viewModel.toggleShuffle() },
                )
                QuietButton(Icons.Rounded.SkipPrevious, str("player_previous"), palette.bright, size = 30.dp, onClick = { viewModel.smartPrevious() })
                // The one thing on the plate in the sleeve's colour: a disc of the light tone with the dark one on it.
                IconButton(
                    onClick = { viewModel.togglePlayPause() },
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.iconButtonColors(containerColor = palette.bright, contentColor = palette.base),
                    modifier = Modifier.size(64.dp).focusProperties { canFocus = false },
                ) {
                    Icon(
                        if (viewModel.uiIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = str("player_play_pause"),
                        modifier = Modifier.size(34.dp),
                    )
                }
                QuietButton(Icons.Rounded.SkipNext, str("player_next"), palette.bright, size = 30.dp, onClick = { viewModel.playNext() })
                QuietButton(
                    if (viewModel.uiRepeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    "Repeat",
                    if (viewModel.uiRepeatMode != RepeatMode.NONE) palette.bright else palette.dim.copy(alpha = 0.6f),
                    onClick = { viewModel.toggleRepeatMode() },
                )
                QuietButton(Icons.Rounded.Lyrics, str("player_lyrics"), if (showText) palette.bright else palette.dim, onClick = onToggleText)
            }
            Spacer(Modifier.height(4.dp))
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
}

/** Sonora's pill: the words or what plays next, beside the sleeve. */
@Composable
private fun SonoraPill(showQueue: Boolean, onChange: (Boolean) -> Unit, palette: FullPlayerPalette, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = palette.base.copy(alpha = 0.45f),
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
                    color = if (selected) palette.base else palette.dim,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) palette.bright else Color.Transparent)
                        .clickable { onChange(queue) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}
