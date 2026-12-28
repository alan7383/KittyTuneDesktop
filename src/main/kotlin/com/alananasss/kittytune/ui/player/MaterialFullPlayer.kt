package com.alananasss.kittytune.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.material3.toPath
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.player.cover.AnimatedArtwork
import com.alananasss.kittytune.ui.player.cover.MusicVideoBackground
import com.alananasss.kittytune.ui.player.cover.MusicVideoState

/**
 * The Material 3 full player (tester's list, 2): the full screen made to look like the rest of KittyTune instead of
 * like Apple Music. Everything is Material 3 Expressive, in a dark scheme generated from the playing sleeve:
 *
 * - The sleeve cut to one of Material's expressive shapes, the same for the same song, morphing into the next song's
 *   shape and turning slowly while the music plays (after Essentials' ambient music and the media card of the ii
 *   dotfiles). A click turns it over to show what plays next (tester's list, 8).
 * - The transport as a connected button group, the play button a wide pill that rounds off while playing, every
 *   button rounding further while pressed.
 * - The words in a tonal surface beside it, with a connected toggle between them and the queue.
 *
 * Depth is tonal, not shadows, as Material 3 asks.
 */
@Composable
internal fun MaterialFullPlayer(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    musicVideo: MusicVideoState,
    showText: Boolean,
    onToggleText: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
) {
    // The sleeve's colours by default; the app's own theme when the listener prefers the full screen to match it.
    val coverScheme = rememberCoverColorScheme(fallbackSeed = palette.mesh.firstOrNull() ?: palette.base)
    val scheme = if (viewModel.fullPlayerMaterialAppColors) MaterialTheme.colorScheme else coverScheme
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        MaterialFullPlayerContent(viewModel, musicVideo, showText, onToggleText, onSearch, onSettings, onExit)
    }
}

@Composable
private fun MaterialFullPlayerContent(
    viewModel: PlayerViewModel,
    musicVideo: MusicVideoState,
    showText: Boolean,
    onToggleText: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // The palette the shared pieces (lyrics, seek bar, volume) are drawn with, in this scheme's roles.
    val textPalette = remember(scheme) { FullPlayerPalette(scheme.surfaceContainer, listOf(scheme.primary), scheme.onSurface, scheme.onSurfaceVariant) }
    val accentPalette = remember(scheme) { FullPlayerPalette(scheme.surfaceContainer, listOf(scheme.primary), scheme.primary, scheme.onSurfaceVariant) }
    val besideShare by animateFloatAsState(
        if (showText) 1f else 0f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "m3Beside",
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        ExpressiveBackdrop(playing = { viewModel.uiIsPlaying && !musicVideo.isShowing })
        MusicVideoBackground(musicVideo, viewModel.playerPrefs, scrim = scheme.surfaceContainerLowest)
        val portrait = maxHeight > maxWidth
        if (portrait) {
            Column(
                Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 72.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (showText && viewModel.hasLyrics) {
                    MaterialSidePane(viewModel, textPalette, Modifier.weight(1f).fillMaxWidth())
                    Spacer(Modifier.height(16.dp))
                } else {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        MaterialCover(viewModel, Modifier.widthIn(max = 460.dp).fillMaxWidth().aspectRatio(1f))
                    }
                    Spacer(Modifier.height(24.dp))
                }
                MaterialNowPlaying(viewModel, accentPalette, showText, onToggleText, Modifier.widthIn(max = 520.dp))
            }
        } else {
            Row(
                Modifier.fillMaxSize().padding(start = 48.dp, end = 32.dp, top = 72.dp, bottom = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f).fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                        // Measured after the controls under it (a weighted child), so this is the room actually left.
                        val side = minOf(maxWidth * 0.86f, maxHeight, 600.dp).coerceAtLeast(160.dp)
                        MaterialCover(viewModel, Modifier.size(side))
                    }
                    Spacer(Modifier.height(28.dp))
                    MaterialNowPlaying(viewModel, accentPalette, showText, onToggleText, Modifier.widthIn(max = 520.dp))
                }
                if (besideShare > 0.01f) {
                    Spacer(Modifier.width(32.dp * besideShare))
                    MaterialSidePane(
                        viewModel, textPalette,
                        Modifier.weight(1.15f * besideShare).fillMaxSize().graphicsLayer { alpha = besideShare },
                    )
                }
            }
        }

        // Top bar actions: tonal icon buttons, as the app's own toolbars.
        Row(
            Modifier.align(Alignment.TopEnd).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.alananasss.kittytune.ui.together.TogetherSyncBadge()
            com.alananasss.kittytune.ui.together.TogetherReactionButton(tint = scheme.onSurfaceVariant)
            TonalAction(Icons.Rounded.Search, str("lyrics_manual_search"), onSearch)
            TonalAction(Icons.Rounded.Tune, str("pref_lyrics_title"), onSettings)
            TonalAction(Icons.Rounded.Close, str("lyrics_exit_fullscreen"), onExit)
        }
    }
}

@Composable
private fun TonalAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = Modifier.focusProperties { canFocus = false },
    ) {
        Icon(icon, contentDescription = label)
    }
}

/** The sleeve in its song's shape, turning over to what plays next. */
@Composable
private fun MaterialCover(viewModel: PlayerViewModel, modifier: Modifier) {
    val track = viewModel.uiCurrentTrack ?: return
    val scheme = MaterialTheme.colorScheme
    var flipped by remember { mutableStateOf(false) }
    val shape = rememberTrackShape(trackKey = track.id, playing = { viewModel.uiIsPlaying })
    FlipCover(
        flipped = flipped,
        modifier = modifier,
        front = {
            CoverWithMoments(viewModel, Modifier.fillMaxSize()) {
                AnimatedArtwork(
                    artworkUrl = track.fullResArtwork,
                    animatedCoverUrl = viewModel.uiCurrentAnimatedCoverUrl,
                    isPlaying = viewModel.uiIsPlaying,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .trackShapeClip(shape)
                        .background(scheme.surfaceContainerHighest)
                        .clickable { flipped = true },
                )
            }
        },
        back = { NextUpCard(viewModel, onBack = { flipped = false }) },
    )
}

/** Title, artist, the seek bar, the connected transport and the volume. */
@Composable
private fun MaterialNowPlaying(
    viewModel: PlayerViewModel,
    accent: FullPlayerPalette,
    showText: Boolean,
    onToggleText: () -> Unit,
    modifier: Modifier,
) {
    val track = viewModel.uiCurrentTrack ?: return
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(track.title.orEmpty(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(track.displayArtist, style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            ToggleAction(
                checked = viewModel.uiIsLiked,
                icon = if (viewModel.uiIsLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = str("player_like"),
                onClick = { viewModel.toggleLike() },
            )
            IconButton(
                onClick = { viewModel.uiCurrentTrack?.let { viewModel.showTrackOptions(it, fromPlayer = true) } },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.focusProperties { canFocus = false },
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = str("btn_more"), tint = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(16.dp))
        FullPlayerSeekBar(viewModel, accent)
        Spacer(Modifier.height(12.dp))
        // The transport, connected: the outer ends fully round, the joins tight, the play button the widest.
        Row(
            Modifier.fillMaxWidth().height(TRANSPORT_HEIGHT),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            ConnectedButton(
                icon = Icons.Rounded.Shuffle, label = "Shuffle",
                container = if (viewModel.uiShuffleEnabled) scheme.tertiaryContainer else scheme.surfaceContainerHighest,
                content = if (viewModel.uiShuffleEnabled) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                position = ButtonPosition.Start, modifier = Modifier.weight(0.8f),
                onClick = { viewModel.toggleShuffle() },
            )
            ConnectedButton(
                icon = Icons.Rounded.SkipPrevious, label = str("player_previous"),
                container = scheme.secondaryContainer, content = scheme.onSecondaryContainer,
                position = ButtonPosition.Middle, modifier = Modifier.weight(1f),
                onClick = { viewModel.smartPrevious() },
            )
            PlayPauseButton(viewModel, Modifier.weight(1.6f))
            ConnectedButton(
                icon = Icons.Rounded.SkipNext, label = str("player_next"),
                container = scheme.secondaryContainer, content = scheme.onSecondaryContainer,
                position = ButtonPosition.Middle, modifier = Modifier.weight(1f),
                onClick = { viewModel.playNext() },
            )
            ConnectedButton(
                icon = if (viewModel.uiRepeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, label = "Repeat",
                container = if (viewModel.uiRepeatMode != RepeatMode.NONE) scheme.tertiaryContainer else scheme.surfaceContainerHighest,
                content = if (viewModel.uiRepeatMode != RepeatMode.NONE) scheme.onTertiaryContainer else scheme.onSurfaceVariant,
                position = ButtonPosition.End, modifier = Modifier.weight(0.8f),
                onClick = { viewModel.toggleRepeatMode() },
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { FullPlayerVolumeBar(viewModel, accent) }
            Spacer(Modifier.width(8.dp))
            ToggleAction(checked = showText, icon = Icons.Rounded.Lyrics, label = str("player_lyrics"), onClick = onToggleText)
        }
    }
}

private val TRANSPORT_HEIGHT: Dp = 64.dp

private enum class ButtonPosition { Start, Middle, End }

/**
 * One button of the connected transport: the outer corner of the group fully round, the inner ones tight, and every
 * corner rounding off further while pressed, on a spring, as Material 3 Expressive's button groups do.
 */
@Composable
private fun ConnectedButton(
    icon: ImageVector,
    label: String,
    container: Color,
    content: Color,
    position: ButtonPosition,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val full = TRANSPORT_HEIGHT / 2
    val inner by animateDpAsState(if (pressed) full else INNER_CORNER, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "innerCorner")
    val start = if (position == ButtonPosition.Start) full else inner
    val end = if (position == ButtonPosition.End) full else inner
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
        color = container,
        contentColor = content,
        interactionSource = interaction,
        modifier = modifier.fillMaxSize().focusProperties { canFocus = false },
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, modifier = Modifier.size(28.dp)) }
    }
}

private val INNER_CORNER: Dp = 10.dp

/** The widest of the group, in the primary role: a soft square while paused that rounds into a pill while playing. */
@Composable
private fun PlayPauseButton(viewModel: PlayerViewModel, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(
        when {
            pressed -> TRANSPORT_HEIGHT / 2
            viewModel.uiIsPlaying -> TRANSPORT_HEIGHT / 2
            else -> 18.dp
        },
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "playCorner",
    )
    Surface(
        onClick = { viewModel.togglePlayPause() },
        shape = RoundedCornerShape(corner),
        color = scheme.primary,
        contentColor = scheme.onPrimary,
        interactionSource = interaction,
        modifier = modifier.fillMaxSize().focusProperties { canFocus = false },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                if (viewModel.uiIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = str("player_play_pause"),
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

/** An icon button that fills in the secondary container while on. */
@Composable
private fun ToggleAction(checked: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (checked) scheme.secondaryContainer else Color.Transparent,
            contentColor = if (checked) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        ),
        modifier = Modifier.focusProperties { canFocus = false },
    ) {
        Icon(icon, contentDescription = label)
    }
}

/**
 * The words in a tonal pane, and under them what plays next as a Material 3 carousel of sleeves: a glance at the next
 * few songs rather than a long list to read.
 */
@Composable
private fun MaterialSidePane(
    viewModel: PlayerViewModel,
    textPalette: FullPlayerPalette,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            // Translucent, so the backdrop's shapes move behind the words; tonal, not raised.
            color = scheme.surfaceContainerLow.copy(alpha = 0.72f),
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            Box(Modifier.fillMaxSize().padding(8.dp).clip(RoundedCornerShape(24.dp))) { LyricsOnCoverColour(viewModel, textPalette) }
        }
        UpNextCarousel(viewModel, Modifier.fillMaxWidth().padding(top = 16.dp))
    }
}

/** The next few songs as a multi-browse carousel: the first large, the rest narrowing; a click plays one. */
@Composable
private fun UpNextCarousel(viewModel: PlayerViewModel, modifier: Modifier) {
    val queue = viewModel.uiQueueState
    val current = viewModel.uiCurrentQueueIndex
    val upcoming = remember(queue, current) { queue.withIndex().drop(current + 1).take(CAROUSEL_ITEMS).toList() }
    if (upcoming.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Text(
            str("queue_up_next"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            modifier = Modifier.padding(start = 8.dp, bottom = 10.dp),
        )
        val state = androidx.compose.material3.carousel.rememberCarouselState { upcoming.size }
        androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel(
            state = state,
            preferredItemWidth = 168.dp,
            itemSpacing = 8.dp,
            modifier = Modifier.fillMaxWidth().height(CAROUSEL_HEIGHT),
        ) { i ->
            val (index, track) = upcoming[i]
            Box(
                Modifier
                    .fillMaxSize()
                    .maskClip(RoundedCornerShape(28.dp))
                    .background(scheme.surfaceContainerHighest)
                    .clickable { viewModel.skipToQueueItem(index) },
            ) {
                coil3.compose.AsyncImage(
                    model = track.fullResArtwork,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))),
                )
                Text(
                    track.title.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
                )
            }
        }
    }
}

private const val CAROUSEL_ITEMS = 10
private val CAROUSEL_HEIGHT: Dp = 152.dp

/**
 * The back of the sleeve: the next song large, in its own shape, with a button to play it now, and the two after it
 * small underneath. A click anywhere else turns the sleeve back.
 */
@Composable
private fun NextUpCard(viewModel: PlayerViewModel, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val queue = viewModel.uiQueueState
    val current = viewModel.uiCurrentQueueIndex
    val next = queue.getOrNull(current + 1)
    Surface(
        onClick = onBack,
        shape = RoundedCornerShape(48.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(24.dp)) {
            if (next == null) {
                Text(str("queue_up_next"), style = MaterialTheme.typography.titleLarge, color = scheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
                return@BoxWithConstraints
            }
            val art = minOf(maxWidth, maxHeight) * 0.52f
            val shape = rememberTrackShape(trackKey = next.id, playing = { false })
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(
                    str("queue_up_next"),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(12.dp))
                coil3.compose.AsyncImage(
                    model = next.fullResArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(art).trackShapeClip(shape).background(scheme.surfaceContainerHighest),
                )
                Spacer(Modifier.height(14.dp))
                Text(next.title.orEmpty(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(next.displayArtist, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
                androidx.compose.material3.Button(
                    onClick = { viewModel.skipToQueueItem(current + 1); onBack() },
                    shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(str("btn_play"))
                }
                val after = queue.drop(current + 2).take(2)
                if (after.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        after.forEachIndexed { i, track ->
                            coil3.compose.AsyncImage(
                                model = track.thumbnailUrl,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .clickable { viewModel.skipToQueueItem(current + 2 + i); onBack() },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Behind everything: three of Material's shapes, huge and blurred into soft light in the scheme's container colours,
 * turning slowly with the music and coming to rest on pause. Expressive without competing with the words: a scrim
 * keeps the lower half calm.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveBackdrop(playing: () -> Boolean) {
    val scheme = MaterialTheme.colorScheme
    val angle = rememberPlaybackAngle(playing, BACKDROP_DEGREES_PER_SECOND)
    val paths = listOf(
        androidx.compose.material3.MaterialShapes.Cookie9Sided.toPath(),
        androidx.compose.material3.MaterialShapes.Sunny.toPath(),
        androidx.compose.material3.MaterialShapes.Clover8Leaf.toPath(),
    )
    val blobs = remember(scheme, paths) {
        listOf(
            BackdropShape(paths[0], scheme.primaryContainer, 0.02f, 0.05f, 0.6f, 1f),
            BackdropShape(paths[1], scheme.tertiaryContainer, 1.0f, 0.98f, 0.55f, -0.8f),
            BackdropShape(paths[2], scheme.secondaryContainer, 0.7f, -0.05f, 0.34f, 1.4f),
        )
    }
    Box(Modifier.fillMaxSize().background(scheme.surfaceContainerLowest)) {
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxSize()
                .blur(BACKDROP_BLUR, androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle),
        ) {
            val longest = maxOf(size.width, size.height)
            for (blob in blobs) {
                val bounds = blob.path.getBounds()
                val side = longest * blob.size
                val m = androidx.compose.ui.graphics.Matrix()
                m.translate(size.width * blob.x, size.height * blob.y)
                m.rotateZ(angle.value * blob.turn)
                m.scale(side / bounds.width.coerceAtLeast(1e-3f), side / bounds.height.coerceAtLeast(1e-3f))
                m.translate(-bounds.center.x, -bounds.center.y)
                val path = androidx.compose.ui.graphics.Path().apply { addPath(blob.path); transform(m) }
                drawPath(path, blob.color.copy(alpha = BACKDROP_ALPHA))
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Transparent, 0.55f to scheme.surfaceContainerLowest.copy(alpha = 0.35f), 1f to scheme.surfaceContainerLowest.copy(alpha = 0.75f)),
            ),
        )
    }
}

private class BackdropShape(
    val path: androidx.compose.ui.graphics.Path,
    val color: Color,
    /** Centre, as a share of the width and height. */
    val x: Float,
    val y: Float,
    /** Side, as a share of the window's longer side. */
    val size: Float,
    /** How fast it turns, against the shared angle; negative turns the other way. */
    val turn: Float,
)

private const val BACKDROP_DEGREES_PER_SECOND = 4f

/** Soft light, not a light leak: at full strength the brightest container glared from its corner. */
private const val BACKDROP_ALPHA = 0.42f
private val BACKDROP_BLUR: Dp = 120.dp
