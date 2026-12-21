package com.alananasss.kittytune.ui.profile

import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerHost
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerPill
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerCardTitleFraction
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.ui.main.StyledVolumeTrack
import com.alananasss.kittytune.ui.player.slider.PlayerSlider
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.data.artist.ArtistClips
import com.alananasss.kittytune.data.artist.Clip
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.media.ClipPlayback
import com.alananasss.kittytune.media.ClipPreviewPlayback
import com.alananasss.kittytune.ui.home.formatCompactNumber
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.common.pressScale

/**
 * The artist's music videos, watched right here (tester's list, 5.5). Nothing is shown when there are none.
 *
 * The videos are found by name. On the page of a SoundCloud [owner] that may only share its name with the artist
 * (not verified, and no streaming profile confirmed by its songs, see ArtistReach.profileFor), only videos of its
 * own songs are kept, and there is no list of all of them.
 */
@Composable
internal fun ArtistClipsSection(
    artistName: String,
    playerViewModel: PlayerViewModel,
    onSeeAll: (() -> Unit)? = null,
    owner: com.alananasss.kittytune.domain.User? = null,
    profileViewModel: ProfileViewModel? = null,
) {
    val found by produceState(emptyList<Clip>(), artistName) { value = ArtistClips.clipsFor(artistName) }
    val ownTitles = remember(profileViewModel?.popularTracks?.size, profileViewModel?.allTracks?.size, owner?.id) {
        profileViewModel?.ownTrackTitles.orEmpty()
    }
    val trusted = owner == null || profileViewModel == null || profileViewModel.isExternalProfile || owner.verified
    val confirmed = owner != null && !trusted &&
        com.alananasss.kittytune.ui.common.rememberArtistProfileFor(owner, ownTitles, trusted = false) != null
    val open = trusted || confirmed
    val clips = remember(found, ownTitles, open) { if (open) found else ArtistClips.ofOwnSongs(found, ownTitles) }
    val seeAll = onSeeAll?.takeIf { open }
    var watching by remember { mutableStateOf<Clip?>(null) }
    LaunchedEffect(clips) {
        if (clips.isNotEmpty()) ArtistClips.prefetchShelf(clips)
    }
    if (clips.isEmpty()) return

    Column {
        ArtistSectionTitle(str("artist_clips_title"), onOpen = seeAll, icon = androidx.compose.material.icons.Icons.Rounded.SlowMotionVideo, accentIndex = 9)
        // Arrows at the ends, and a held left button drags it: the row is longer than the page.
        com.alananasss.kittytune.ui.common.ScrollableLazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(clips, key = { it.url }) { clip ->
                ClipCard(clip = clip, previewEnabled = watching == null) { watching = clip }
            }
        }
    }
    watching?.let { clip -> ClipPlayerDialog(clip, playerViewModel, onDismiss = { watching = null }) }
}

@Composable
internal fun ClipCard(
    clip: Clip,
    modifier: Modifier = Modifier.width(CLIP_CARD_WIDTH),
    previewEnabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val preview = remember(clip.url) { ClipPreviewPlayback(scope) }
    val hovered by interaction.collectIsHoveredAsState()
    val windowSeen = com.alananasss.kittytune.core.LocalWindowSeen.current
    var resolvingPreview by remember(clip.url) { mutableStateOf(false) }

    DisposableEffect(preview) {
        onDispose { preview.stop() }
    }

    // Hovering uses already-prefetched streams right away (or runs a single-POST VisionOS lookup) and starts
    // a muted YouTube-style inline preview from 0:00 as fast as possible, cancelling instantly on leave/click.
    LaunchedEffect(hovered, previewEnabled, windowSeen, clip.url) {
        if (!hovered || !previewEnabled || !windowSeen) {
            resolvingPreview = false
            preview.stop()
            return@LaunchedEffect
        }
        val cached = ArtistClips.cachedStreams(clip)
        if (cached != null) {
            // Brief settle so sweeping the pointer across a row does not flash previews on skipped cards.
            kotlinx.coroutines.delay(CLIP_PREVIEW_START_MS)
            val previewStreams = ArtistClips.previewOrder(cached)
            if (previewStreams.isNotEmpty()) preview.start(previewStreams)
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(CLIP_PREFETCH_HOVER_MS)
        resolvingPreview = true
        try {
            val resolved = ArtistClips.streams(clip)
            val previewStreams = ArtistClips.previewOrder(resolved)
            if (previewStreams.isNotEmpty()) preview.start(previewStreams)
        } finally {
            resolvingPreview = false
        }
    }

    val previewFrame = preview.frame
    val isPreviewPlaying = previewFrame != null && hovered && previewEnabled
    val isPreviewBuffering = hovered && previewEnabled && !isPreviewPlaying && (resolvingPreview || preview.isLoading)
    val previewAlpha by animateFloatAsState(
        targetValue = if (isPreviewPlaying) 1f else 0f,
        animationSpec = tween(160),
        label = "clipPreviewAlpha",
    )
    val playIconAlpha by animateFloatAsState(
        targetValue = if (isPreviewPlaying) 0f else 1f,
        animationSpec = tween(160),
        label = "clipPlayIconAlpha",
    )
    val totalDurationMs = preview.durationMs.takeIf { it > 0L } ?: (clip.durationSec * 1000L)

    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .pressScale(interaction)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .hoverable(interaction)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick),
        ) {
            AsyncImage(model = clip.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (previewFrame != null && previewAlpha > 0.01f) {
                androidx.compose.foundation.Image(
                    bitmap = previewFrame,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = previewAlpha },
                )
            }
            if (playIconAlpha > 0.01f) {
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(48.dp)
                        .graphicsLayer { alpha = playIconAlpha }
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isPreviewBuffering) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                if (isPreviewPlaying) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(12.dp),
                    )
                }
                val displayedMs = if (isPreviewPlaying && totalDurationMs > 0L) {
                    (totalDurationMs - preview.positionMs).coerceAtLeast(0L)
                } else {
                    clip.durationSec * 1000L
                }
                Text(
                    formatClock(displayedMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = Color.White,
                )
            }
            if (isPreviewPlaying && totalDurationMs > 0L) {
                val fraction = (preview.positionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(clip.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (clip.viewCount > 0) {
            Text(
                str("artist_clip_views", formatCompactNumber(clip.viewCount)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A clip playing over the page. The music pauses while it plays and carries on afterwards if it was playing. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ClipPlayerDialog(clip: Clip, playerViewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val playback = remember(clip) { ClipPlayback(scope) }
    var streams by remember(clip) { mutableStateOf<List<ArtistClips.ClipStream>?>(null) }
    val preferences = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    var maxHeight by remember { mutableStateOf(preferences.getClipMaxHeight()) }
    var showQuality by remember { mutableStateOf(false) }
    var reload by remember(clip) { mutableStateOf(0) }
    val choices = remember(streams, maxHeight) { ArtistClips.playbackOrder(streams.orEmpty(), maxHeight) }
    val hasNoStream = streams != null && choices.isEmpty()

    var fullscreen by remember { mutableStateOf(false) }
    // Full screen is the main window's (the dialog draws inside it), put back as it was afterwards;
    // Escape and the back button leave full screen first and close the clip only from the window.
    val ownsFullscreen = remember { booleanArrayOf(false) }

    fun setClipFullscreen(enabled: Boolean) {
        val window = com.alananasss.kittytune.core.AppWindowState
        if (enabled && !window.fullScreen) {
            ownsFullscreen[0] = true
            window.fullScreen = true
        } else if (!enabled && ownsFullscreen[0]) {
            ownsFullscreen[0] = false
            window.fullScreen = false
        }
        fullscreen = enabled
    }

    DisposableEffect(clip) {
        // Watching something else leaves a shared playlist, the way playing your own music does; otherwise the
        // pause below would pause it for everyone.
        com.alananasss.kittytune.data.together.Together.stopListening()
        val wasPlaying = playerViewModel.isPlaying
        val pausedTrack = playerViewModel.currentTrack?.playbackKey()
        playerViewModel.pause()
        onDispose {
            if (ownsFullscreen[0]) com.alananasss.kittytune.core.AppWindowState.fullScreen = false
            playback.stop()
            if (wasPlaying && playerViewModel.currentTrack?.playbackKey() == pausedTrack) playerViewModel.play()
        }
    }
    LaunchedEffect(clip, reload) {
        // The retry asks YouTube again; the first open takes what a hover may already have found.
        streams = ArtistClips.streams(clip, fresh = reload > 0)
    }
    LaunchedEffect(choices, maxHeight, reload) {
        if (choices.isNotEmpty()) playback.play(choices, playback.positionMs, playback.isPaused) else playback.stop()
    }

    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    // Full screen is for the picture: the controls fade out once the pointer has been still for a moment, and come
    // back as soon as it moves. They stay while the clip is paused, loading or over, when they are what is needed.
    var lastPointerMove by remember { mutableStateOf(0L) }
    var controlsShown by remember { mutableStateOf(true) }
    val keepControls = !fullscreen || playback.isPaused || playback.isLoading || playback.hasEnded || playback.hasFailed
    LaunchedEffect(lastPointerMove, keepControls) {
        controlsShown = true
        if (keepControls) return@LaunchedEffect
        kotlinx.coroutines.delay(CLIP_CONTROLS_HIDE_MS)
        controlsShown = false
    }
    val controlsAlpha by androidx.compose.animation.core.animateFloatAsState(
        if (controlsShown) 1f else 0f,
        androidx.compose.animation.core.tween(if (controlsShown) 180 else 600),
        label = "clipControls",
    )

    BackHandler(onBack = { if (fullscreen) setClipFullscreen(false) else onDismiss() })
    Dialog(onDismissRequest = { if (fullscreen) setClipFullscreen(false) else onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = if (fullscreen) RectangleShape else RoundedCornerShape(28.dp),
            color = if (fullscreen) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = (if (fullscreen) Modifier.fillMaxSize() else Modifier.widthIn(max = 960.dp).fillMaxWidth(0.86f))
                .focusRequester(focus)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            if (event.type == PointerEventType.Move || event.type == PointerEventType.Press) {
                                lastPointerMove = System.nanoTime()
                            }
                        }
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        if (fullscreen) fullscreen = false else onDismiss()
                        true
                    } else false
                },
        ) {
            Column(Modifier.padding(if (fullscreen) 0.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(if (fullscreen) 0.dp else 12.dp)) {
                if (!fullscreen) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(clip.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(clip.uploader, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Box {
                        TextButton(onClick = { showQuality = true }) {
                            Text(str("artist_clip_resolution", maxHeight))
                        }
                        DropdownMenu(expanded = showQuality, onDismissRequest = { showQuality = false }) {
                            listOf(360, 720, 1080, 1440, 2160).forEach { height ->
                                DropdownMenuItem(
                                    text = { Text(str("artist_clip_resolution", height)) },
                                    onClick = {
                                        showQuality = false
                                        if (height != maxHeight) {
                                            maxHeight = height
                                            preferences.setClipMaxHeight(height)
                                        }
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
                    }
                }
                Box(
                    (if (fullscreen) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)))
                        .background(Color.Black)
                        .pointerInput(playback.isLoading) {
                            detectTapGestures(
                                onDoubleTap = { fullscreen = !fullscreen },
                                onTap = { if (!playback.isLoading) playback.togglePause() },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val frame = playback.frame
                    if (frame != null) {
                        androidx.compose.foundation.Image(frame, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    } else if (!hasNoStream && !playback.hasFailed) {
                        AsyncImage(model = clip.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    when {
                        hasNoStream || playback.hasFailed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(str("artist_clip_failed"), color = Color.White, style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = {
                                playback.stop()
                                streams = null
                                reload++
                            }) { Text(str("btn_retry")) }
                        }
                        streams == null || playback.isLoading -> ContainedLoadingIndicator(Modifier.size(56.dp))
                    }
                }
                // Faded rather than removed, so the picture keeps its size as they come and go.
                Box((if (fullscreen) Modifier.padding(16.dp) else Modifier).graphicsLayer { alpha = controlsAlpha }) {
                    ClipControls(playback, fullscreen, onToggleFullscreen = { setClipFullscreen(!fullscreen) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClipControls(playback: ClipPlayback, fullscreen: Boolean, onToggleFullscreen: () -> Unit) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val duration = playback.durationMs.coerceAtLeast(1L)
    val prefsSnapshot by Prefs.flow.collectAsState()
    val sliderStyle = remember(prefsSnapshot) { PlayerPreferences().getPlayerSliderStyle() }
    val isClipPlaying = !playback.isPaused && !playback.hasEnded && !playback.isLoading
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledIconButton(onClick = { playback.togglePause() }, enabled = !playback.isLoading, shapes = IconButtonDefaults.shapes()) {
            Icon(
                when {
                    playback.hasEnded -> Icons.Rounded.Replay
                    playback.isPaused -> Icons.Rounded.PlayArrow
                    else -> Icons.Rounded.Pause
                },
                contentDescription = null,
            )
        }
        Text(
            formatClock(playback.positionMs),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        )
        PlayerSlider(
            value = dragged ?: (playback.positionMs.toFloat() / duration).coerceIn(0f, 1f),
            onValueChange = { dragged = it },
            onValueChangeFinished = {
                dragged?.let { playback.seekTo((it * duration).toLong()) }
                dragged = null
            },
            sliderStyle = sliderStyle,
            isPlaying = isClipPlaying,
            enabled = playback.durationMs > 0,
            // The wheel over the bar moves the clip, five seconds a notch.
            modifier = Modifier.weight(1f).wheelSteps { notches ->
                if (playback.durationMs > 0) playback.seekTo((playback.positionMs - (notches * CLIP_WHEEL_SEEK_MS).toLong()).coerceIn(0L, playback.durationMs))
            },
        )
        Text(
            formatClock(playback.durationMs),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        )
        Icon(
            if (playback.volume <= 0.001f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        StyledVolumeTrack(
            volume = playback.volume,
            isPlaying = isClipPlaying,
            activeColor = MaterialTheme.colorScheme.primary,
            inactiveColor = MaterialTheme.colorScheme.surfaceVariant,
            onVolumeChange = { playback.volume = it },
            onVolumeChangeFinished = {},
            // And over the volume, five per cent a notch.
            modifier = Modifier.width(110.dp).height(24.dp).wheelSteps { notches -> playback.volume = (playback.volume - notches * 0.05f).coerceIn(0f, 1f) },
        )
        IconButton(onClick = onToggleFullscreen, shapes = IconButtonDefaults.shapes()) {
            Icon(if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, contentDescription = null)
        }
    }
}

private const val CLIP_WHEEL_SEEK_MS = 5_000f

/** Calls [onNotches] with the wheel's delta over this element, positive down, and keeps the page from scrolling under it. */
private fun Modifier.wheelSteps(onNotches: (Float) -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type != PointerEventType.Scroll) continue
            val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
            if (delta == 0f) continue
            onNotches(delta)
            event.changes.forEach { it.consume() }
        }
    }
}

private fun formatClock(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val hours = totalSec / 3600
    val minutes = totalSec / 60 % 60
    val seconds = totalSec % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

private val CLIP_CARD_WIDTH = 260.dp

/** How long the pointer stays still in a full-screen clip before its controls fade out. */
private const val CLIP_CONTROLS_HIDE_MS = 2_500L

/** How long the pointer rests on an uncached clip before resolving its streams. */
private const val CLIP_PREFETCH_HOVER_MS = 50L

/** Brief settle before starting preview on an already-prefetched clip, so quick mouse sweeps don't flash. */
private const val CLIP_PREVIEW_START_MS = 80L

/**
 * Clips on the home page: the videos of the artists the listener plays most (round 3 of the tester's list, 24). The
 * artists come from the liked songs, the most liked first, and each one's clips are looked up once and kept.
 */
@Composable
internal fun HomeClipsShelf(
    playerViewModel: PlayerViewModel,
    clips: List<Clip> = ArtistClips.homeClips.collectAsState().value,
    onSeeAll: (() -> Unit)? = null,
) {
    val orderedClips = remember(clips) { ArtistClips.orderHomeClipsByDate(clips) }
    var watching by remember { mutableStateOf<Clip?>(null) }
    LaunchedEffect(orderedClips) {
        if (orderedClips.isNotEmpty()) ArtistClips.prefetchShelf(orderedClips)
    }
    if (orderedClips.isEmpty()) return

    Column {
        ArtistSectionTitle(str("home_clips_title"), onOpen = onSeeAll)
        com.alananasss.kittytune.ui.common.ScrollableLazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            fadeColor = MaterialTheme.colorScheme.background,
        ) {
            items(orderedClips, key = { it.url }) { clip ->
                ClipCard(clip = clip, previewEnabled = watching == null) { watching = clip }
            }
        }
    }
    watching?.let { clip -> ClipPlayerDialog(clip, playerViewModel, onDismiss = { watching = null }) }
}

/**
 * Full grid of clips (opened by clicking the "Clips" heading on an artist's page or the home feed),
 * with sort chips to order by newest, popularity, oldest, or title.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AllClipsScreen(
    title: String,
    clips: List<Clip>,
    playerViewModel: PlayerViewModel,
    onBack: () -> Unit,
    isLoading: Boolean = false,
    initialSort: ArtistOrder.ClipSort = ArtistOrder.ClipSort.NEWEST,
) {
    var sort by remember { mutableStateOf(initialSort) }
    val ordered = remember(clips, sort) { ArtistOrder.sortClips(sort, clips) }
    var watching by remember { mutableStateOf<Clip?>(null) }
    LaunchedEffect(ordered) {
        if (ordered.isNotEmpty()) ArtistClips.prefetchShelf(ordered)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (!com.alananasss.kittytune.ui.common.LocalMainNavigationVisible.current) {
                        IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("btn_back"))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        if (isLoading && ordered.isEmpty()) {
            ShimmerHost(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 260.dp),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    userScrollEnabled = false,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "sort_shimmer") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val widths = listOf(78.dp, 88.dp, 96.dp, 72.dp)
                            widths.forEachIndexed { idx, w ->
                                ShimmerPill(width = w, height = 32.dp, tone = if (idx == 0) ShimmerTone.Accent else ShimmerTone.Surface)
                            }
                        }
                    }
                    items(12, key = { "clip_shimmer_$it" }) { index ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                                ShimmerBox(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(18.dp),
                                )
                                ShimmerPill(
                                    width = 44.dp,
                                    height = 20.dp,
                                    tone = ShimmerTone.OnContainer,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            ShimmerLine(Modifier.fillMaxWidth(shimmerCardTitleFraction(index)).height(14.dp))
                            Spacer(Modifier.height(6.dp))
                            ShimmerLine(Modifier.fillMaxWidth(0.42f).height(11.dp))
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 260.dp),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp, top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.padding(innerPadding).fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "sort") {
                    SortChips(
                        options = ArtistOrder.ClipSort.entries,
                        selected = sort,
                        labelOf = { str(it.labelKey) },
                        onSelect = { sort = it },
                        sidePadding = 0.dp,
                    )
                }
                items(ordered, key = { it.url }) { clip ->
                    ClipCard(
                        clip = clip,
                        modifier = Modifier.fillMaxWidth(),
                        previewEnabled = watching == null,
                        onClick = { watching = clip },
                    )
                }
                if (isLoading) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "loading_more") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            ContainedLoadingIndicator(Modifier.size(36.dp))
                        }
                    }
                }
            }
        }
    }
    watching?.let { clip -> ClipPlayerDialog(clip, playerViewModel, onDismiss = { watching = null }) }
}

