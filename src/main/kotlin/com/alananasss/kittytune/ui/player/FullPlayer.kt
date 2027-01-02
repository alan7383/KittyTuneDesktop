package com.alananasss.kittytune.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Lyrics
import com.alananasss.kittytune.ui.player.slider.mixGlow
import com.alananasss.kittytune.ui.player.lyrics.SearchLyricsDialog
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import com.alananasss.kittytune.ui.main.PlaybackSeekBar
import com.alananasss.kittytune.ui.main.rememberShowRemainingTime
import com.alananasss.kittytune.ui.main.volumeWheel
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.draw.blur
import com.alananasss.kittytune.data.local.FullPlayerBgStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import com.alananasss.kittytune.ui.player.lyrics.withEvenWords
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.min
import coil3.compose.AsyncImage
import com.alananasss.kittytune.ui.player.cover.AnimatedArtwork
import com.alananasss.kittytune.ui.player.cover.CanvasVideo
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.FullPlayerInfoAlign
import com.alananasss.kittytune.data.local.FullPlayerLayout
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.together.Together
import com.alananasss.kittytune.ui.main.PanelLyrics
import com.alananasss.kittytune.ui.together.REACTION_OVERLAY_WIDTH
import com.alananasss.kittytune.ui.together.TogetherReactionOverlay
import com.alananasss.kittytune.ui.utils.fadingEdge
import com.alananasss.kittytune.utils.makeTimeString

/**
 * The player at the size of the window, built from the reference he sent (issue #33).
 *
 * ## Why there was a first attempt and why this is not it
 *
 * The first one was described, not shown: "the cover appears on the left, text appears on the right […]
 * all buttons such as rewind the next track, last track, volume, shuffle, etc. it's under the cover". I
 * built exactly that on the app's own surface colour, with a large filled play button and a cover sized
 * to most of the height, and the verdict was "c'est très très mauvais". Fair — the words describe the
 * arrangement and say nothing about what makes the thing worth looking at.
 *
 * Then he sent a screenshot of Apple Music's, and everything that was wrong is in it:
 *
 *  - **The colour is the record's.** Full-bleed, saturated, with one soft bloom off the top right corner.
 *    Not a panel colour with a cover placed on it — the cover is where the whole screen's colour comes
 *    from, which is why [ThemeState.coverSeedColor] is read directly here rather than going through the
 *    scheme.
 *  - **The cover is small.** About a third of the width, left of centre, with air around it. It is not
 *    trying to be the biggest thing on screen; the words are.
 *  - **The controls are quiet.** A hairline progress bar, times at the ends, small glyphs. No filled
 *    primary button — nothing in that screenshot asks to be pressed, because the screen is for reading.
 *  - **The words are enormous and mostly transparent.** The line being sung is nearly opaque and the rest
 *    are the same white at a third of it, so the page reads as one block of text with a lit line in it.
 *
 * ## One lyrics renderer, told to look different
 *
 * The words are [PanelLyrics] — the renderer the side panel already uses, which follows the song, handles
 * word-by-word and untimed text, and honours every lyrics setting. It reads its colours and its type from
 * the theme, so instead of adding parameters to it (or copying it, which is how the sidebar ended up with
 * two layouts that disagreed for three rounds) this hands it a *local* theme: white on the record's
 * colour, at four times the size. One renderer, one place where the following logic lives, and a caller
 * that says what it should look like.
 */
@Composable
internal fun FullPlayerScreen(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette = rememberFullPlayerPalette(),
    onExitFullScreen: () -> Unit,
) {
    com.alananasss.kittytune.core.MovesSmoothly()
    com.alananasss.kittytune.ui.debug.TraceRecompositions("FullPlayer")
    val track = viewModel.uiCurrentTrack
    var showText by remember { mutableStateOf(true) }
    var showQuickSettings by remember { mutableStateOf(false) }
    var lastActivityMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var screensaverActive by remember { mutableStateOf(false) }

    val toggleLyricsAction: () -> Unit = { showText = !showText }

    // Nothing to build a screen around. Leaving rather than drawing an empty sleeve on a grey wall: the
    // lyrics screen underneath is still there and is the better thing to be looking at.
    if (track == null) {
        LaunchedEffect(Unit) { onExitFullScreen() }
        return
    }

    if (showQuickSettings) {
        // The same dialog the lyrics screen's own gear opens. Asked for explicitly — "pouvoir aussi avoir
        // les paramètres rapides du lyrics screen" — and it would be needed anyway: the offset controls are
        // the one thing you reach for *while* reading along, which is exactly what this screen is for.
        com.alananasss.kittytune.ui.player.lyrics.QuickLyricsSettingsDialog(
            viewModel = viewModel,
            isFullScreen = true,
            // The focus mode lives with the other settings, not as a button of its own in the corner.
            onFocusMode = {
                lastActivityMs = System.currentTimeMillis()
                screensaverActive = true
            },
            onDismiss = { showQuickSettings = false },
        )
    }

    // Escape and the mouse's back button leave, through the app's own back stack so this takes precedence
    // over whatever registered before it and gives way to a dialog opened on top. A full-window view whose
    // only exit is a dim glyph in a corner is a trap, and being trapped in a view is the complaint that
    // produced the search-field fix a few commits ago (issue #33).
    com.alananasss.kittytune.core.BackHandler(onBack = {
        if (viewModel.isSearchingLyrics) {
            viewModel.isSearchingLyrics = false
        } else {
            onExitFullScreen()
        }
    })

    val musicVideo = com.alananasss.kittytune.ui.player.cover.rememberMusicVideo(viewModel)
    // Nothing behind the video is worth animating while the video covers it.
    val drift = rememberMeshDrift(playing = { viewModel.uiIsPlaying && !musicVideo.isShowing })

    // — Screensaver / Focus mode (Point 22) —
    // Auto standby after inactivity in fullscreen displaying large clock, cover, track info, and session stats.
    val layout = viewModel.fullPlayerLayout
    val screensaverEnabled = viewModel.fullPlayerScreensaverEnabled
    val screensaverTimeoutMs = (viewModel.fullPlayerScreensaverTimeoutSeconds * 1000L).coerceAtLeast(10_000L)

    LaunchedEffect(screensaverEnabled, screensaverTimeoutMs) {
        if (!screensaverEnabled) {
            screensaverActive = false
            return@LaunchedEffect
        }
        while (true) {
            kotlinx.coroutines.delay(1_000L)
            val idle = System.currentTimeMillis() - lastActivityMs
            if (idle >= screensaverTimeoutMs && !screensaverActive) {
                screensaverActive = true
            }
        }
    }

    // How much of the row the words have, animated rather than switched.
    //
    // `weight` reserves its share whatever the child is doing, so an AnimatedVisibility that shrank its
    // content still held 1.3 shares of the row until it was removed — and then the cover jumped to the middle
    // in one frame: "quand on enlève les lyrics la cover elle va au milieu sans animations". Animating the
    // weight itself is what makes the two halves trade width instead (issue #33).
    val lyricsShare by animateFloatAsState(
        targetValue = if (showText) LYRICS_SHARE else 0f,
        animationSpec = spring(
            dampingRatio = 0.88f,
            stiffness = 280f,
        ),
        label = "lyricsShare",
    )

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(palette.base)
            // Intercept pointer events at Initial pass to reset the inactivity timer when screensaver is not active
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (!screensaverActive) {
                            lastActivityMs = System.currentTimeMillis()
                        }
                    }
                }
            }
    ) {
        val theme = viewModel.fullPlayerTheme
        // The other looks draw their own backgrounds; Apple Music sits on the chosen one.
        if (theme == com.alananasss.kittytune.data.local.FullPlayerTheme.APPLE_MUSIC) FullPlayerBackground(
            style = viewModel.fullPlayerBgStyle,
            palette = palette,
            drift = { drift.value },
            playing = { viewModel.uiIsPlaying && !musicVideo.isShowing },
            artworkUrl = track.fullResArtwork,
            animatedVideoUrl = (viewModel.currentAnimatedCoverTallUrl ?: viewModel.uiCurrentAnimatedCoverUrl)
                .takeUnless { musicVideo.isShowing },
            fadeUiEnabled = viewModel.playerPrefs.getAnimatedCoversFadeUiEnabled(),
            fluidLook = viewModel.fluidLook,
            lyricsShown = showText && viewModel.hasLyrics,
            // Another device's sound never passes through here, so there is nothing to follow.
            bass = {
                if (viewModel.isRemotePlayback) 0f
                else com.alananasss.kittytune.data.MusicManager.run { liveBeat.bassLevel(player.currentPosition) }
            },
        )
        if (theme == com.alananasss.kittytune.data.local.FullPlayerTheme.APPLE_MUSIC) {
            com.alananasss.kittytune.ui.player.cover.MusicVideoBackground(musicVideo, viewModel.playerPrefs)
        }

        val isPortrait = maxHeight > maxWidth
        val hasLyrics = viewModel.hasLyrics
        val showPortraitLyrics = isPortrait && layout != FullPlayerLayout.COVER_AND_LINE && hasLyrics && showText
        val lyricsBesideCover = !isPortrait && lyricsShare > 0.001f &&
            (layout == FullPlayerLayout.LYRICS_LEFT || layout == FullPlayerLayout.LYRICS_RIGHT)
        val reactionRoom by Together.active.collectAsState()
        val creditAlignment = viewModel.fullPlayerInfoAlign.takeUnless {
            showPortraitLyrics || (layout == FullPlayerLayout.LYRICS_CENTRED && hasLyrics && showText)
        }
        val reactionsAtEnd = fullPlayerReactionsAtEnd(layout, lyricsBesideCover, creditAlignment)
        // Reserve room on the cover's outer side, including when the cover is zoomed in.
        val reactionWidth = if (reactionRoom != null) {
            (maxWidth * 0.14f).coerceIn(64.dp, REACTION_OVERLAY_WIDTH).coerceAtMost(maxWidth * 0.2f)
        } else 0.dp
        val lyricsProgress = if (lyricsBesideCover) (lyricsShare / LYRICS_SHARE).coerceIn(0f, 1f) else 0f
        val oppositeGutter = reactionWidth * (1f - lyricsProgress)
        val startGutter = if (reactionsAtEnd) oppositeGutter else reactionWidth
        val endGutter = if (reactionsAtEnd) reactionWidth else oppositeGutter
        val bodyModifier = Modifier.fillMaxSize().padding(
            start = startGutter,
            end = endGutter,
        )

        when (theme) {
        com.alananasss.kittytune.data.local.FullPlayerTheme.SONORA -> SonoraFullPlayer(
            viewModel = viewModel,
            palette = palette,
            drift = { drift.value },
            musicVideo = musicVideo,
            showText = showText,
            onToggleText = toggleLyricsAction,
            quickSettingsOpen = showQuickSettings,
            onSearch = { viewModel.isSearchingLyrics = true },
            onSettings = { showQuickSettings = true },
            onExit = onExitFullScreen,
        )
        com.alananasss.kittytune.data.local.FullPlayerTheme.MATERIAL_3 -> MaterialFullPlayer(
            viewModel = viewModel,
            palette = palette,
            musicVideo = musicVideo,
            showText = showText,
            onToggleText = toggleLyricsAction,
            onSearch = { viewModel.isSearchingLyrics = true },
            onSettings = { showQuickSettings = true },
            onExit = onExitFullScreen,
        )
        com.alananasss.kittytune.data.local.FullPlayerTheme.RELIEF -> ReliefFullPlayer(
            viewModel = viewModel,
            musicVideo = musicVideo,
            quickSettingsOpen = showQuickSettings,
            onSearch = { viewModel.isSearchingLyrics = true },
            onSettings = { showQuickSettings = true },
            onExit = onExitFullScreen,
        )
        com.alananasss.kittytune.data.local.FullPlayerTheme.APPLE_MUSIC -> {
        // The single line suits a tall window as well as a wide one, so it is the one layout a portrait window
        // honours; the others become the stacked portrait layout below (issue #33, round 5).
        if (layout == FullPlayerLayout.COVER_AND_LINE) {
            CoverAndLineLayout(viewModel, palette, showText, toggleLyricsAction, bodyModifier)
        } else if (isPortrait) {
            AnimatedContent(
                targetState = showPortraitLyrics,
                transitionSpec = {
                    if (targetState) {
                        (fadeIn(tween(380, easing = FastOutSlowInEasing)) + slideInVertically(
                            animationSpec = tween(380, easing = FastOutSlowInEasing)
                        ) { it / 14 } + scaleIn(
                            initialScale = 0.95f,
                            animationSpec = tween(380, easing = FastOutSlowInEasing)
                        )).togetherWith(
                            fadeOut(tween(240, easing = FastOutSlowInEasing)) + scaleOut(
                                targetScale = 0.95f,
                                animationSpec = tween(240, easing = FastOutSlowInEasing)
                            )
                        )
                    } else {
                        (fadeIn(tween(380, easing = FastOutSlowInEasing)) + scaleIn(
                            initialScale = 0.95f,
                            animationSpec = tween(380, easing = FastOutSlowInEasing)
                        )).togetherWith(
                            fadeOut(tween(240, easing = FastOutSlowInEasing)) + slideOutVertically(
                                animationSpec = tween(240, easing = FastOutSlowInEasing)
                            ) { it / 14 } + scaleOut(
                                targetScale = 0.95f,
                                animationSpec = tween(240, easing = FastOutSlowInEasing)
                            )
                        )
                    }
                },
                label = "portraitCoverLyricsCrossfade",
                modifier = bodyModifier,
            ) { isShowingLyrics ->
                if (isShowingLyrics) {
                    // Portrait mode with lyrics: Cover is HIDDEN, lyrics take full width/height
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(top = 44.dp, bottom = 10.dp, start = 24.dp, end = 24.dp)
                        ) {
                            LyricsOnCoverColour(viewModel, palette)
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, bottom = 28.dp, top = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.Start
                            ) {
                                TrackCredit(viewModel = viewModel, palette = palette)
                                Spacer(Modifier.height(10.dp))
                                FullPlayerControls(
                                    viewModel = viewModel,
                                    palette = palette,
                                    showText = showText,
                                    onToggleText = toggleLyricsAction,
                                )
                            }
                        }
                    }
                } else {
                    // Portrait mode with NO lyrics or user toggled lyrics off: Cover is centered
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CoverColumn(
                            viewModel = viewModel,
                            palette = palette,
                            roomToItself = 1f,
                            showText = showText,
                            onToggleText = toggleLyricsAction,
                        )
                    }
                }
            }
        } else if (layout == FullPlayerLayout.LYRICS_CENTRED) {
            CentredLyricsLayout(viewModel, palette, showText, toggleLyricsAction, bodyModifier)
        } else {
            CoverBesideLyrics(
                viewModel = viewModel,
                palette = palette,
                lyricsShare = lyricsShare,
                showText = showText,
                onToggleText = toggleLyricsAction,
                lyricsFirst = layout == FullPlayerLayout.LYRICS_LEFT,
                totalWidth = maxWidth - startGutter - endGutter,
                modifier = bodyModifier,
            )
        }

        // The two things this screen needs of its own, in the corner and dim: the way out, and the lyrics
        // settings. The reference has no chrome at all, and controls that announce themselves would be the
        // loudest thing on a screen built for reading — but a full-window view with no visible exit is a
        // trap, which is the complaint that produced the search-field fix.
        Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.alananasss.kittytune.ui.together.TogetherSyncBadge()
            com.alananasss.kittytune.ui.together.TogetherReactionButton(tint = palette.dim)
            // Lit only while what they open is open, and never left lit by keyboard focus after a click: the
            // one pressed last used to stay highlighted until the player was closed (issue #66).
            QuietButton(
                icon = Icons.Rounded.Search,
                label = str("lyrics_manual_search"),
                tint = if (viewModel.isSearchingLyrics) palette.bright else palette.dim,
                onClick = { viewModel.isSearchingLyrics = true },
            )
            QuietButton(
                icon = Icons.Rounded.Tune,
                label = str("pref_lyrics_title"),
                tint = if (showQuickSettings) palette.bright else palette.dim,
                onClick = { showQuickSettings = true },
            )
            QuietButton(
                icon = Icons.Rounded.CloseFullscreen,
                label = str("lyrics_exit_fullscreen"),
                tint = palette.dim,
                onClick = onExitFullScreen,
            )
        }
        }
        }

        // Screensaver overlay — fades in over the full player after idle timeout or manual trigger.
        AnimatedVisibility(
            visible = screensaverActive,
            enter = fadeIn(tween(320, easing = LinearOutSlowInEasing)),
            exit = fadeOut(tween(220, easing = FastOutLinearInEasing)),
            modifier = Modifier.fillMaxSize(),
        ) {
            SleepScreen(
                viewModel = viewModel,
                accent = palette.bright,
                onWake = {
                    lastActivityMs = System.currentTimeMillis()
                    screensaverActive = false
                },
            )
        }

        val room = reactionRoom
        if (room != null && reactionWidth > 0.dp && viewModel.isLyricsFullScreen) {
            val overlayAtEnd = screensaverActive || reactionsAtEnd
            TogetherReactionOverlay(
                code = room,
                modifier = Modifier
                    .align(if (overlayAtEnd) Alignment.BottomEnd else Alignment.BottomStart)
                    .width(reactionWidth)
                    .padding(bottom = 20.dp),
                atEnd = overlayAtEnd,
            )
        }

        // Inside this window, not in a window of its own: that one opened behind the full-screen player.
        if (viewModel.isSearchingLyrics) {
            SearchLyricsDialog(viewModel = viewModel, onDismiss = { viewModel.isSearchingLyrics = false })
        }
    }
}

internal fun fullPlayerReactionsAtEnd(
    layout: FullPlayerLayout,
    lyricsBesideCover: Boolean,
    creditAlignment: FullPlayerInfoAlign?,
): Boolean = when {
    lyricsBesideCover && layout == FullPlayerLayout.LYRICS_RIGHT -> false
    lyricsBesideCover && layout == FullPlayerLayout.LYRICS_LEFT -> true
    else -> creditAlignment != FullPlayerInfoAlign.END
}

/**
 * The cover and the words side by side, the words on the right or — mirrored — on the left.
 *
 * The words' share of the row is animated rather than switched, so hiding them lets the sleeve grow into the
 * room they leave instead of jumping to the middle.
 */
@Composable
private fun CoverBesideLyrics(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    lyricsShare: Float,
    showText: Boolean,
    onToggleText: () -> Unit,
    lyricsFirst: Boolean,
    totalWidth: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
) {
    val fullLyricsWidth = totalWidth * (LYRICS_SHARE / (1f + LYRICS_SHARE))
    val progress = (lyricsShare / LYRICS_SHARE).coerceIn(0f, 1f)
    // The cover's inset on the window's side grows as the words arrive, so the pair sits as one composition.
    val outerInset = 24.dp + 32.dp * progress

    // No padding on this Row, and the two halves inset themselves: the words have to reach the window's own edge
    // so that their scrollbar sits against it — "met la barre de slide tout à droite" (issue #33).
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        val cover: @Composable RowScope.() -> Unit = {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(
                        start = if (lyricsFirst) 24.dp else outerInset,
                        end = if (lyricsFirst) outerInset else 24.dp,
                        top = 40.dp,
                        bottom = 40.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                CoverColumn(
                    viewModel = viewModel,
                    palette = palette,
                    // How much room the cover has to itself decides how large it gets: the sleeve grows into the
                    // space the words leave rather than sliding across it.
                    roomToItself = 1f - progress,
                    showText = showText,
                    onToggleText = onToggleText,
                )
            }
        }
        // Kept out of the row entirely once it has no width, since `weight` refuses zero.
        val words: @Composable RowScope.() -> Unit = {
            if (lyricsShare > 0.001f) {
                val alpha = if (showText) {
                    FastOutSlowInEasing.transform(progress)
                } else {
                    FastOutSlowInEasing.transform((progress * 1.25f - 0.25f).coerceIn(0f, 1f))
                }
                val slide = if (lyricsFirst) -1f else 1f
                Box(
                    Modifier
                        .weight(lyricsShare)
                        .fillMaxHeight()
                        .clipToBounds()
                        .graphicsLayer {
                            this.alpha = alpha
                            this.translationX = slide * (1f - progress) * 48.dp.toPx()
                            val s = 0.95f + 0.05f * progress
                            this.scaleX = s
                            this.scaleY = s
                        },
                    contentAlignment = if (lyricsFirst) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    Box(
                        Modifier
                            .requiredWidth(fullLyricsWidth)
                            .fillMaxHeight()
                            .padding(
                                start = if (lyricsFirst) 40.dp else 16.dp,
                                end = if (lyricsFirst) 16.dp else 40.dp,
                                top = 24.dp,
                                bottom = 24.dp,
                            )
                    ) {
                        LyricsOnCoverColour(viewModel, palette)
                    }
                }
            }
        }
        if (lyricsFirst) {
            words()
            cover()
        } else {
            cover()
            words()
        }
    }
}

/**
 * The words alone in the middle, the way Apple Music's full-screen lyrics are, with the sleeve shrunk into a bar
 * along the bottom beside the credit and the transport. Hiding the words brings the full cover back.
 */
@Composable
private fun CentredLyricsLayout(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    showText: Boolean,
    onToggleText: () -> Unit,
    modifier: Modifier,
) {
    val track = viewModel.uiCurrentTrack ?: return
    AnimatedContent(
        targetState = showText && viewModel.hasLyrics,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(380, easing = FastOutSlowInEasing)) + slideInVertically(
                    animationSpec = tween(380, easing = FastOutSlowInEasing)
                ) { it / 14 } + scaleIn(
                    initialScale = 0.95f,
                    animationSpec = tween(380, easing = FastOutSlowInEasing)
                )).togetherWith(
                    fadeOut(tween(240, easing = FastOutSlowInEasing)) + scaleOut(
                        targetScale = 0.95f,
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    )
                )
            } else {
                (fadeIn(tween(380, easing = FastOutSlowInEasing)) + scaleIn(
                    initialScale = 0.95f,
                    animationSpec = tween(380, easing = FastOutSlowInEasing)
                )).togetherWith(
                    fadeOut(tween(240, easing = FastOutSlowInEasing)) + slideOutVertically(
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    ) { it / 14 } + scaleOut(
                        targetScale = 0.95f,
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    )
                )
            }
        },
        label = "centredLyrics",
        modifier = modifier,
    ) { showsWords ->
        if (!showsWords) {
            Box(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 40.dp), contentAlignment = Alignment.Center) {
                CoverColumn(viewModel, palette, roomToItself = 1f, showText = showText, onToggleText = onToggleText)
            }
            return@AnimatedContent
        }
        Column(
            Modifier.fillMaxSize().padding(top = 32.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .widthIn(max = CENTRED_LYRICS_MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                LyricsOnCoverColour(viewModel, palette)
            }
            Spacer(Modifier.height(12.dp))
            // Only the transport, centred under the words. Split three ways beside a thumbnail and the credit it
            // was squeezed into a third of the row (issue #66); the words are the subject here, and the song is
            // one tap on the lyrics button away, which brings the cover and the credit back.
            Box(
                Modifier.widthIn(max = CENTRED_CONTROLS_MAX_WIDTH).fillMaxWidth().padding(horizontal = 24.dp),
            ) {
                FullPlayerControls(viewModel = viewModel, palette = palette, showText = showText, onToggleText = onToggleText)
            }
        }
    }
}

/** Wide enough for a long line at a large size, narrow enough that the eye does not travel across a 4K screen. */
private val CENTRED_LYRICS_MAX_WIDTH = 1100.dp

/** The transport under centred lyrics: as wide as it is under a cover. */
private val CENTRED_CONTROLS_MAX_WIDTH = 520.dp

/**
 * The cover alone with one line under it — the line being sung, replaced as the next one starts. The lyrics
 * button hides the line and leaves the cover.
 */
@Composable
private fun CoverAndLineLayout(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    showText: Boolean,
    onToggleText: () -> Unit,
    modifier: Modifier,
) {
    Box(modifier.padding(horizontal = 24.dp, vertical = 40.dp), contentAlignment = Alignment.Center) {
        CoverColumn(
            viewModel = viewModel,
            palette = palette,
            roomToItself = 1f,
            showText = showText,
            onToggleText = onToggleText,
            showCurrentLine = showText && viewModel.lyricsLines.isNotEmpty(),
        )
    }
}

/**
 * The line being sung, sliding up as the next one takes its place. Two lines tall whatever it says, so the
 * credit under it does not bob as short and long lines alternate.
 *
 * Drawn by the same renderer as every other view of the lyrics, from the same smooth position: it used to be the
 * plain text of the line, set all at once, while the list, the panel and the floating card all fill the words in
 * as they are sung. A line timed only as a whole fills the way it does in the floating card, with its words spread
 * across it, unless the top-to-bottom sweep is chosen; the line arrives as the song reaches it, not up to a quarter
 * of a second later on the player's next report.
 */
@Composable
private fun CurrentLyricLine(viewModel: PlayerViewModel, palette: FullPlayerPalette, modifier: Modifier = Modifier) {
    val position = com.alananasss.kittytune.ui.player.lyrics.rememberSmoothPosition(
        positionMs = { viewModel.uiCurrentPosition },
        isPlaying = viewModel.uiIsPlaying,
        speed = viewModel.uiPlaybackSpeed,
    )
    val index by remember {
        androidx.compose.runtime.derivedStateOf {
            val lines = viewModel.lyricsLines
            val i = com.alananasss.kittytune.ui.player.lyrics.LyricsUtils.activeLineIndex(
                lines, (position.value + viewModel.lyricsOffset).toLong()
            )
            // Breaks show as no line at all, as before.
            if (lines.getOrNull(i)?.text.isNullOrBlank()) -1 else i
        }
    }
    val style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
    val twoRows = with(androidx.compose.ui.platform.LocalDensity.current) { style.lineHeight.toDp() * 2 }
    AnimatedContent(
        // Keyed on the line, not its words, so a line sung twice in a row still moves on.
        targetState = index,
        transitionSpec = {
            (fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 2 })
                .togetherWith(fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 2 })
        },
        label = "currentLyricLine",
        modifier = modifier.heightIn(min = twoRows),
    ) { i ->
        val lines = viewModel.lyricsLines
        val raw = lines.getOrNull(i) ?: return@AnimatedContent
        val isEven = raw.words.isEmpty()
        val sweep = isEven && viewModel.lyricsSweepEnabled
        val line = remember(raw, lines) {
            val main = com.alananasss.kittytune.ui.player.lyrics.separateBackingVocals(raw).first
            // A line timed only as a whole gets its words spread across it, ending where the next line starts.
            if (isEven && !sweep) main.withEvenWords(lines.getOrNull(i + 1)?.startTime) else main
        }
        com.alananasss.kittytune.ui.player.lyrics.LyricLineText(
            line = line,
            isActive = true,
            positionMs = { position.value + viewModel.lyricsOffset },
            // Words spread evenly over a line are only worth showing as a smooth fill, as in the floating card.
            wordSync = viewModel.isWordSyncEnabled || (isEven && !sweep),
            fillEffect = viewModel.isAppleMusicEffectEnabled || (isEven && !sweep),
            activeStyle = style,
            inactiveStyle = style,
            activeColor = palette.bright,
            inactiveColor = palette.bright.copy(alpha = 0.45f),
            unsungColor = palette.bright.copy(alpha = 0.45f),
            textAlign = TextAlign.Start,
            sweep = if (sweep) com.alananasss.kittytune.ui.player.lyrics.LyricSweepSpec(
                brightColor = palette.bright,
                dimColor = palette.bright.copy(alpha = 0.45f),
                progress = {
                    val start = raw.startTime.toFloat()
                    val end = (raw.endTime.takeIf { it > raw.startTime } ?: lines.getOrNull(i + 1)?.startTime ?: (raw.startTime + 4_000L))
                        .toFloat().coerceAtLeast(start + 1f)
                    ((position.value + viewModel.lyricsOffset - start) / (end - start)).coerceIn(0f, 1f)
                },
            ) else null,
        )
    }
}

/** The words get more room than the cover, because in the reference they are the subject. */
private const val LYRICS_SHARE = 1.3f

/**
 * The four colours the screen is built from, all of them the record's.
 *
 * Derived rather than taken: a cover's dominant colour is often too light or too washed out to put white
 * text on, so it is pushed towards a deep, saturated version of itself — which is what Apple's own screen
 * does, and why a pale pink cover still gives a screen you can read. The bloom is the same hue lifted, not
 * white, or it would read as a lens flare rather than as light on a wall.
 */
internal class FullPlayerPalette(
    val base: Color,
    /** Four soft lights of the record's own hue family, for [drawMesh]. */
    val mesh: List<Color>,
    val bright: Color,
    val dim: Color,
)

@Composable
internal fun FullPlayerBackground(
    style: FullPlayerBgStyle,
    palette: FullPlayerPalette,
    drift: () -> Float,
    playing: () -> Boolean,
    artworkUrl: String?,
    animatedVideoUrl: String? = null,
    fadeUiEnabled: Boolean = false,
    fluidLook: com.alananasss.kittytune.data.local.FluidLook = com.alananasss.kittytune.data.local.FluidLook.DEFAULT,
    lyricsShown: Boolean = false,
    bass: () -> Float = { 0f },
) {
    if (fadeUiEnabled && !animatedVideoUrl.isNullOrBlank()) {
        Box(modifier = Modifier.fillMaxSize().background(palette.base)) {
            CanvasVideo(
                canvasUrl = animatedVideoUrl,
                isPlaying = true,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(50.dp)
                    .graphicsLayer { alpha = 0.55f }
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.35f),
                                Color.Black.copy(alpha = 0.65f)
                            )
                        )
                    )
            )
        }
        return
    }

    when (style) {
        FullPlayerBgStyle.APPLE_MUSIC -> {
            FluidArtworkBackground(
                artworkUrl = artworkUrl,
                modifier = Modifier.fillMaxSize(),
                playing = playing,
                look = fluidLook,
                colors = palette.mesh,
                lyricsShown = lyricsShown,
                bass = bass,
            ) {
                // The lights are the stand-in, not the effect. A sleeve has to be fetched and decoded before
                // there is anything to twist, and the honest alternative — a flat rectangle for a second or
                // two after the screen opens — is the thing three rounds of the old background were spent
                // removing. This is also what is left on a track with no artwork.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(palette.base)
                        .drawBehind { drawMesh(palette, drift()) }
                )
            }
        }
        FullPlayerBgStyle.BLUR -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(palette.base)
            ) {
                if (!artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(70.dp)
                            .graphicsLayer { alpha = 0.55f }
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.40f),
                                    Color.Black.copy(alpha = 0.70f)
                                )
                            )
                        )
                )
            }
        }
        FullPlayerBgStyle.GRADIENT -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                palette.mesh.firstOrNull() ?: palette.base,
                                palette.base
                            ),
                            center = Offset.Unspecified,
                            radius = Float.POSITIVE_INFINITY
                        )
                    )
                    .drawBehind {
                        drawRect(
                            Brush.verticalGradient(
                                listOf(
                                    palette.mesh.getOrElse(0) { palette.base }.copy(alpha = 0.6f),
                                    palette.base
                                )
                            )
                        )
                    }
            )
        }
        FullPlayerBgStyle.PURE_BLACK -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(fullPlayerBlack)
            )
        }
    }
}

/**
 * Several huge soft lights of the record's colour, drifting.
 *
 * No longer the background it was written to be: [FluidArtworkBackground] is, and this stands in for the
 * second or so before the sleeve has been decoded — plus for good on a track that has no artwork, or a
 * machine whose driver refuses the shader. Kept rather than deleted because those cases are exactly the ones
 * a flat rectangle would look broken in, and this is a background that needs nothing but four colours.
 *
 * "Refais aussi le fond car un fond simple comme ça c'est pas ouf, refais-le entièrement, faut que ça claque
 * mais lisible."
 *
 * Three attempts. A flat colour with one bloom in the corner was "pas ouf". Four tints of the single dominant
 * colour, rotated a few degrees apart, was better on a colourful sleeve and produced a flat dark grey
 * rectangle on a nearly black one — which is the screenshot that prompted this, and the reason is that a
 * palette faked from one colour is still one colour.
 *
 * So the lights are the sleeve's own *shades* now — "le fond est animé sur différentes nuances de la cover" —
 * read from the same histogram the theme's seed comes from and keeping the brightness they had there, which is
 * why one corner of this screen can be nearly cream while another is nearly black. See
 * [ArtworkPalette.meshPalette] for what is held back and why. Four of them move; the fifth and darkest is the
 * ground they move over.
 *
 * "Faut que ça claque mais lisible" is the constraint that sets every number here. Claquer is the travel —
 * a light crosses forty per cent of the screen, so a corner that was cream becomes deep red inside half a
 * minute. Lisible is the radius: wide enough that no light has an edge sharp enough to catch a line of text
 * on, because a hard boundary behind a word is what makes a pretty background unreadable.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMesh(
    palette: FullPlayerPalette,
    drift: Float,
) {
    val w = size.width
    val h = size.height
    // Where each light starts, how fast it goes round, and where in its circuit it begins. The rates are
    // deliberately not multiples of each other: shared or harmonic rates make four lights read as one shape
    // pulsing, which is the thing that gives a mesh away as an animation rather than as weather.
    MESH_LIGHTS.forEachIndexed { index, blob ->
        val angle = ((drift * blob.rate + blob.phase) * 2f * Math.PI).toFloat()
        // Different multipliers on the two axes, so a light travels an ellipse rather than a circle and the
        // whole field never returns to a shape you recognise from a moment ago.
        val x = w * (blob.baseX + WANDER * kotlin.math.cos(angle))
        val y = h * (blob.baseY + WANDER * 0.72f * kotlin.math.sin(angle * 1.3f))
        drawRect(
            Brush.radialGradient(
                colors = listOf(palette.mesh[index % palette.mesh.size], Color.Transparent),
                center = Offset(x, y),
                radius = size.minDimension * BLOB_RADIUS,
            )
        )
    }
}

/** One light in the mesh: where it lives, how fast it circles, and where in that circle it starts. */
private data class Blob(val baseX: Float, val baseY: Float, val rate: Float, val phase: Float)

/** The four lights, built once rather than once per frame: [drawMesh] runs on every frame of the player. */
private val MESH_LIGHTS = listOf(
    Blob(baseX = 0.78f, baseY = 0.12f, rate = 1.00f, phase = 0.00f),
    Blob(baseX = 0.20f, baseY = 0.74f, rate = 0.71f, phase = 0.31f),
    Blob(baseX = 0.92f, baseY = 0.66f, rate = 1.29f, phase = 0.63f),
    Blob(baseX = 0.10f, baseY = 0.22f, rate = 0.53f, phase = 0.86f),
)

/**
 * How far a light strays from where it started, as a fraction of the screen.
 *
 * Was a tenth, which is why the background barely moved: "je veux vraiment que ça ressemble à la vidéo, le
 * fond est animé genre un truc de ouf". In the reference the whole character of the screen changes inside
 * twenty seconds — a corner that was cream becomes deep red — and that takes lights crossing a real distance,
 * not shifting by a tenth of one (issue #33).
 */
private const val WANDER = 0.40f

/**
 * How wide a light is, as a fraction of the screen's shorter side.
 *
 * Smaller than it was, because bigger travel needs it: four lights this size at the old radius overlapped
 * everywhere and averaged into one flat colour. Still large enough that no light has an edge sharp enough to
 * catch a line of text on, which is the readability half of "faut que ça claque mais lisible".
 */
private const val BLOB_RADIUS = 0.80f

/**
 * The clock every light circles on, at its own rate.
 *
 * Twenty-six seconds for one turn of the slowest, which is about what the reference does: long enough that
 * you never catch a light moving, short enough that the screen you are looking at is not the screen you
 * looked at a minute ago.
 */
@Composable
private fun rememberMeshDrift(playing: () -> Boolean): androidx.compose.runtime.State<Float> {
    val drift = remember { mutableFloatStateOf(0f) }
    // The lights drift with the music: they glide to a halt on pause and back up to speed on play.
    val motion = remember { com.alananasss.kittytune.ui.common.PlaybackMotion(playing()) }
    val isSeen = com.alananasss.kittytune.core.LocalWindowSeen.current
    // Returned as state and read while drawing, and paced by `delay`: it used to be read at the top of
    // the screen and advanced by awaiting every frame, so the whole full player recomposed at the display
    // rate for lights that take twenty-six seconds to go round once.
    //
    // Stepped on the shared ambient pulse rather than its own 30 fps `delay`: every independently paced loop on this
    // screen landed between the others' frames, and together with the lyrics, the bar and the backdrop they had the
    // full player redrawn about 190 times a second on a 240 Hz monitor. On the one pulse they share each frame.
    val ambientClock = com.alananasss.kittytune.ui.common.LocalAmbientClock.current
    LaunchedEffect(isSeen, ambientClock) {
        if (!isSeen) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { playing() }.collectLatest { isPlaying ->
            if (!isPlaying && motion.stopped) return@collectLatest
            var last = com.alananasss.kittytune.ui.common.withAmbientFrameNanos(ambientClock) { it }
            while (isPlaying || !motion.stopped) {
                com.alananasss.kittytune.ui.common.withAmbientFrameNanos(ambientClock) { now ->
                    val seconds = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    last = now
                    drift.floatValue += seconds * motion.step(seconds, isPlaying) / (MESH_CYCLE_MS / 1000f)
                }
            }
        }
    }
    return drift
}

private const val MESH_CYCLE_MS = 26_000f

@Composable
internal fun rememberFullPlayerPalette(): FullPlayerPalette {
    val cover = com.alananasss.kittytune.ui.theme.ThemeState.coverMeshColors
    val fallbackSeed = com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor
        ?.let { Color(it) }
        ?: MaterialTheme.colorScheme.primary

    // The sleeve's own colours when they have been read, and a spread derived from the one seed until then, so
    // the first frame after opening is never a flat rectangle waiting for a histogram.
    val target = remember(cover, fallbackSeed) {
        if (cover.size >= 2) cover.map { Color(it) } else spreadFrom(fallbackSeed)
    }

    // Animated per light, so a track change is the whole field travelling to the next record rather than
    // cutting to it. Five, because the reference has about that many and a sixth adds nothing you can see.
    val one by animateColorAsState(target[0], tween(COLOUR_TRAVEL_MS), label = "mesh1")
    val two by animateColorAsState(target.getOrElse(1) { target[0] }, tween(COLOUR_TRAVEL_MS), label = "mesh2")
    val three by animateColorAsState(target.getOrElse(2) { target[0] }, tween(COLOUR_TRAVEL_MS), label = "mesh3")
    val four by animateColorAsState(target.getOrElse(3) { target[0] }, tween(COLOUR_TRAVEL_MS), label = "mesh4")
    val five by animateColorAsState(target.getOrElse(4) { target[0] }, tween(COLOUR_TRAVEL_MS), label = "mesh5")

    return FullPlayerPalette(
        // The ground is the darkest of them, which is what the extractor puts last.
        base = five,
        mesh = listOf(one, two, three, four),
        bright = Color.White.copy(alpha = 0.94f),
        dim = Color.White.copy(alpha = 0.34f),
    )
}

private val fullPlayerBlack = Color(0xFF080808)

/** A representative colour from the background the selected player will actually draw. */
@Composable
internal fun fullPlayerBackgroundTransitionColor(viewModel: PlayerViewModel, palette: FullPlayerPalette): Color {
    val accent = palette.mesh.first()
    return when (viewModel.fullPlayerTheme) {
        com.alananasss.kittytune.data.local.FullPlayerTheme.APPLE_MUSIC -> {
            val hasVideoBackground = viewModel.playerPrefs.getAnimatedCoversFadeUiEnabled() &&
                !(viewModel.currentAnimatedCoverTallUrl ?: viewModel.uiCurrentAnimatedCoverUrl).isNullOrBlank()
            if (hasVideoBackground) {
                lerp(palette.base, Color.Black, 0.35f)
            } else {
                when (viewModel.fullPlayerBgStyle) {
                    FullPlayerBgStyle.PURE_BLACK -> fullPlayerBlack
                    FullPlayerBgStyle.BLUR -> palette.base
                    FullPlayerBgStyle.GRADIENT, FullPlayerBgStyle.APPLE_MUSIC -> lerp(palette.base, accent, 0.40f)
                }
            }
        }
        com.alananasss.kittytune.data.local.FullPlayerTheme.SONORA -> {
            val seed = com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor?.let { Color(it) } ?: accent
            sonoraWaveColors(seed, palette.mesh.getOrNull(1)).first()
        }
        com.alananasss.kittytune.data.local.FullPlayerTheme.MATERIAL_3 -> {
            val scheme = if (viewModel.fullPlayerMaterialAppColors) MaterialTheme.colorScheme
            else rememberCoverColorScheme(fallbackSeed = accent)
            lerp(scheme.surfaceContainerLowest, scheme.primaryContainer, 0.35f)
        }
        com.alananasss.kittytune.data.local.FullPlayerTheme.RELIEF -> {
            val seed = if (viewModel.reliefLook.isAppColors) MaterialTheme.colorScheme.primary
            else com.alananasss.kittytune.ui.theme.ThemeState.coverSeedColor?.let { Color(it) } ?: accent
            reliefColors(seed, viewModel.reliefLook.saturation).first
        }
    }
}

/**
 * Five brightnesses of one colour, for the moment before the cover has been read.
 *
 * Mirrors what the extractor does to a monochrome sleeve, so the fallback and the real thing differ in which
 * colours move rather than in how the screen is built.
 */
private fun spreadFrom(seed: Color): List<Color> {
    val hsb = com.alananasss.kittytune.core.Hsb.fromRgb(
        (seed.red * 255f).toInt(),
        (seed.green * 255f).toInt(),
        (seed.blue * 255f).toInt(),
        null,
    )
    // Around the seed's own brightness rather than on a fixed ramp, so the stand-in is shades of this colour
    // the way the extractor's answer will be shades of that cover.
    val middle = hsb[2].coerceIn(0.30f, 0.52f)
    return listOf(1.38f, 1.12f, 0.90f, 0.70f, 0.52f).map { factor ->
        Color(com.alananasss.kittytune.core.Hsb.toRgb(hsb[0], maxOf(hsb[1], 0.30f), (middle * factor).coerceIn(0.14f, 0.72f)))
    }
}

/** Long enough to be a transition and short enough to be over before the next line is sung. */
private const val COLOUR_TRAVEL_MS = 900

@Composable
internal fun LyricsOnCoverColour(viewModel: PlayerViewModel, palette: FullPlayerPalette) {
    // Faded at both ends. "Les lyrics à droite il faut le refaire car y'a pas de fond dégradé en sombre en
    // bas" — without it the lines are cut off mid-letter by the bottom of the window, which is the one detail
    // that makes a column of huge type look like a clipped list rather than like text passing through
    // (issue #33). The screen's own lyrics view has had this from the start; the panel renderer had not,
    // because in a panel the list is short enough not to need it.
    val fade = remember {
        Brush.verticalGradient(
            // A short fade at the top only: the words start up there and the first lines have to be readable.
            0f to Color.Transparent,
            0.035f to Color.Black,
            0.78f to Color.Black,
            1f to Color.Transparent,
        )
    }

    val scheme = MaterialTheme.colorScheme.copy(
        onSurface = palette.bright,
        onSurfaceVariant = palette.dim,
        surface = Color.Transparent,
        surfaceContainerLow = Color.Transparent,
    )
    // The reader's own size, not a constant. "Quand on augmente/baisse la taille des lyrics, que ça fasse
    // vraiment quelque chose" — it did nothing here, because this view set its own 34 sp and ignored the
    // setting the small screen has always honoured (issue #33).
    val size = viewModel.lyricsFullScreenFontSize.coerceIn(LYRIC_MIN, LYRIC_MAX).sp
    val type = MaterialTheme.typography.let { t ->
        t.copy(
            // What `PanelLyrics` sets a line in, whether or not it carries timings.
            titleMedium = t.displaySmall.copy(fontSize = size, lineHeight = size * LINE_HEIGHT_RATIO),
        )
    }
    MaterialTheme(colorScheme = scheme, typography = type, shapes = MaterialTheme.shapes) {
        PanelLyrics(
            vm = viewModel,
            modifier = Modifier
                .fillMaxSize()
                .fadingEdge(
                    fade,
                    // Light added to the cover's colours rather than white laid over them, so the resting lines
                    // take on the colour behind them.
                    blendMode = if (viewModel.lyricsLookFor(isFullScreen = true).isLuminous) {
                        androidx.compose.ui.graphics.BlendMode.Plus
                    } else {
                        androidx.compose.ui.graphics.BlendMode.SrcOver
                    },
                ),
            // Spacing scaled from the size the reader chose, rather than a setting of its own. The knob was
            // there for one round and taken back out: "enlève le line spacing stp en paramètres". It was
            // asked for because lines ran together, and lines ran together because the gap was fixed while
            // the type was not — so tying it to the type is the fix the setting was standing in for
            // (issue #33).
            style = com.alananasss.kittytune.ui.main.PanelLyricsStyle.FullScreen.copy(
                lineSpacing = (size.value * SPACING_PER_SP).dp,
            ),
        )
    }
}

/**
 * What the lyrics font-size setting is multiplied by here, and the range the result is held to.
 *
 * The setting is calibrated against the lyrics screen, which is the width of the window. This column is a
 * little over half that, so using the number raw would wrap every line in two. The scale keeps the control
 * meaningful — turning it up still turns this up — and the bounds stop either end of the slider producing
 * something unreadable.
 */
private const val LYRIC_MIN = 12f
private const val LYRIC_MAX = 100f

/** Leading, as a multiple of the size, so it follows the type instead of being set once for one size. */
private const val LINE_HEIGHT_RATIO = 1.28f

/**
 * Gap between lines, per sp of type.
 *
 * A third of the size, which holds at both ends of the slider: at 16 sp it is five dp and the lines are close
 * without touching, at 64 sp it is twenty-one and they are separate without drifting apart.
 */
private const val SPACING_PER_SP = 0.34f

/**
 * The cover, and under it the only controls the reference shows.
 *
 * Sized against the room it has: the square takes the smaller of the width it is given and half the
 * height, capped, so it stays about a third of the window and keeps its air instead of growing to fill
 * whatever it is put in. That cap is the difference between this and the first attempt.
 */
/**
 * How much of each side of the sleeve fades out, from the setting's 0..1: from a thin fringe to the outer third of the cover.
 * The old fixed sixth was reported as hardly blurring the edges at all.
 */
private fun featherFraction(amount: Float): Float = 0.10f + 0.30f * amount.coerceIn(0f, 1f)

/** Fades all four edges of what it is drawn over to nothing, so the image melts into whatever is behind it. */
private fun Modifier.featheredEdges(fraction: Float): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val across = Brush.horizontalGradient(0f to Color.Transparent, fraction to Color.Black, 1f - fraction to Color.Black, 1f to Color.Transparent)
        val down = Brush.verticalGradient(0f to Color.Transparent, fraction to Color.Black, 1f - fraction to Color.Black, 1f to Color.Transparent)
        drawRect(brush = across, blendMode = BlendMode.DstIn)
        drawRect(brush = down, blendMode = BlendMode.DstIn)
    }

@Composable
private fun CoverColumn(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    /** 0 while the words have their full share of the row, 1 once the cover has it to itself. */
    roomToItself: Float,
    showText: Boolean,
    onToggleText: () -> Unit,
    /** The line being sung, between the sleeve and the credit — the single-line layout. */
    showCurrentLine: Boolean = false,
) {
    val track = viewModel.uiCurrentTrack ?: return

    BoxWithConstraints {
        // The cap rises as the words leave, and incorporates user cover zoom factor
        val coverScale = viewModel.fullPlayerCoverScale
        val cap = (COVER_MAX + (COVER_MAX_ALONE - COVER_MAX) * roomToItself) * coverScale
        val lineProgress by animateFloatAsState(
            targetValue = if (showCurrentLine) 1f else 0f,
            animationSpec = tween(380, easing = FastOutSlowInEasing),
            label = "lineRoomProgress",
        )
        val lineRoom = CURRENT_LINE_ROOM * lineProgress
        val maxCoverHeight = maxOf(maxHeight - 210.dp - lineRoom, maxHeight * 0.5f)
        val side = min(min(maxWidth, maxCoverHeight), cap)
        val controlsWidth = maxOf(side, min(maxWidth, 400.dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // The sleeve alone. During a mix it used to light up from behind and have bands of colour run up it,
            // which read as the cover lifting and lines crossing it; the mix shows on the seek bar now, as in
            // the window (issue #66).
            val coverShape = RoundedCornerShape(14.dp)
            CoverWithMoments(viewModel, Modifier.width(side)) {
                AnimatedArtwork(
                    artworkUrl = track.fullResArtwork,
                    animatedCoverUrl = viewModel.uiCurrentAnimatedCoverUrl,
                    isPlaying = viewModel.uiIsPlaying,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(side)
                        .aspectRatio(1f)
                        // A real shadow, because in the reference the sleeve sits above the wall rather than being
                        // printed on it. Softer than it was: at full strength it swallowed the lower corners of a
                        // dark sleeve, which then looked unfinished (issue #66).
                        .shadow(
                            elevation = 22.dp,
                            shape = coverShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.25f),
                            spotColor = Color.Black.copy(alpha = 0.45f),
                        )
                        .clip(coverShape)
                        // With the words beside it the sleeve's edges melt into the screen rather than stopping at a line.
                        .then(if (showText && viewModel.fullPlayerCoverFeather) Modifier.featheredEdges(featherFraction(viewModel.fullPlayerCoverFeatherAmount)) else Modifier)
                        // A hairline, so the sleeve's edge and corners read even when it is as dark as the wall.
                        .border(1.dp, Color.White.copy(alpha = 0.08f), coverShape),
                )
            }

            AnimatedVisibility(
                visible = showCurrentLine,
                enter = fadeIn(tween(350, delayMillis = 40, easing = FastOutSlowInEasing)) + expandVertically(
                    animationSpec = tween(380, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Top,
                ),
                exit = fadeOut(tween(220, easing = FastOutSlowInEasing)) + shrinkVertically(
                    animationSpec = tween(300, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Top,
                ),
            ) {
                Column {
                    Spacer(Modifier.height(20.dp))
                    CurrentLyricLine(viewModel, palette, Modifier.width(controlsWidth))
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(Modifier.width(controlsWidth)) {
                TrackCredit(viewModel = viewModel, palette = palette)
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.width(controlsWidth)) {
                FullPlayerControls(
                    viewModel = viewModel,
                    palette = palette,
                    showText = showText,
                    onToggleText = onToggleText,
                )
            }
        }
    }
}

/**
 * Wide enough to be the subject on a laptop, small enough that a 4K window does not turn it into a poster.
 */
private val COVER_MAX = 480.dp

/** Height the single-line layout takes from the cover for its two lines of text and their gap. */
private val CURRENT_LINE_ROOM = 90.dp

/**
 * And what it may reach once it is the only thing on screen.
 *
 * Not the whole window: a sleeve at 640 dp on a 4K display is a poster, and the screen is still a player.
 */
private val COVER_MAX_ALONE = 620.dp

/**
 * What is playing, and the two things you do to it from here (issue #33).
 *
 * "Le titre, l'artiste, le like et les trois petits points comme t'as mis, mais façon material 3."
 *
 * The reference puts the title and the credit under the sleeve with two small round buttons opposite them,
 * and this had neither — the screen said what the words were and never what the song was. Material 3 rather
 * than Apple's chrome: the buttons are tonal circles rather than grey pills, sized to Material's own 40 dp,
 * and the type is the scheme's title and body rather than a copy of San Francisco's proportions.
 *
 * The heart is filled when the track is liked, which is the app's own convention everywhere else. The three
 * dots stay where they were, in the transport row, because he asked for them there.
 */
@Composable
internal fun TrackCredit(viewModel: PlayerViewModel, palette: FullPlayerPalette) {
    val track = viewModel.uiCurrentTrack ?: return
    val align = viewModel.fullPlayerInfoAlign
    // Centred text lets the heart go either side; at an edge it takes the other one (issue #66).
    val heartAtStart = when (align) {
        com.alananasss.kittytune.data.local.FullPlayerInfoAlign.START -> false
        com.alananasss.kittytune.data.local.FullPlayerInfoAlign.END -> true
        com.alananasss.kittytune.data.local.FullPlayerInfoAlign.CENTER ->
            viewModel.fullPlayerHeartSide == com.alananasss.kittytune.data.local.FullPlayerHeartSide.START
    }
    val textAlign = when (align) {
        com.alananasss.kittytune.data.local.FullPlayerInfoAlign.START -> androidx.compose.ui.text.style.TextAlign.Start
        com.alananasss.kittytune.data.local.FullPlayerInfoAlign.CENTER -> androidx.compose.ui.text.style.TextAlign.Center
        com.alananasss.kittytune.data.local.FullPlayerInfoAlign.END -> androidx.compose.ui.text.style.TextAlign.End
    }
    val rowArrangement = when (align) {
        com.alananasss.kittytune.data.local.FullPlayerInfoAlign.START -> Arrangement.Start
        com.alananasss.kittytune.data.local.FullPlayerInfoAlign.CENTER -> Arrangement.Center
        com.alananasss.kittytune.data.local.FullPlayerInfoAlign.END -> Arrangement.End
    }

    val buttons: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            QuietButton(
                icon = if (viewModel.uiIsLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = str("player_like"),
                tint = if (viewModel.uiIsLiked) MaterialTheme.colorScheme.primary else palette.dim,
                size = 22.dp,
                onClick = { viewModel.toggleLike() },
            )
            if (viewModel.uiIsYourMixActive) {
                val dislike = com.alananasss.kittytune.ui.common.rememberDislikeFill(viewModel.uiCurrentTrack?.id)
                androidx.compose.material3.IconButton(
                    onClick = { dislike.press { viewModel.dislikeCurrentTrackInMix() } },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier
                        .size(22.dp + QUIET_BUTTON_INSET * 2)
                        .focusProperties { canFocus = false },
                ) {
                    com.alananasss.kittytune.ui.common.DislikeFillIcon(
                        fill = dislike,
                        contentDescription = str("mix_dislike"),
                        tint = palette.dim,
                        fillTint = palette.bright,
                        size = 22.dp,
                    )
                }
            }
        }
    }
    val text: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = rowArrangement,
                modifier = Modifier.fillMaxWidth(),
            ) {
                androidx.compose.material3.Text(
                    text = track.title.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = palette.bright,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    textAlign = textAlign,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // ArtifactNet AI-detection badge (issue #41)
                com.alananasss.kittytune.ui.player.ai.AiDetectionBadge(
                    result = viewModel.uiAiDetectionResult,
                    showPending = !viewModel.isRemotePlayback,
                    textColor = palette.bright,
                    onClick = { viewModel.showAiDetectionSheet = true },
                    modifier = Modifier.padding(start = 6.dp),
                )
                // The source and the codec are under the seek bar now (see AudioQualityPill), not crowding the title.
            }
            androidx.compose.material3.Text(
                // Artist and album on one line, separated by an em dash, which is how the reference reads and
                // is one line instead of two for something nobody needs two lines of.
                text = listOfNotNull(
                    track.displayArtist.takeIf { it.isNotBlank() } ?: track.user?.username?.takeIf { it.isNotBlank() },
                    track.publisherMetadata?.albumTitle?.takeIf { it.isNotBlank() },
                ).joinToString(" — "),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.dim,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // The heart's glyph sits flush with the edge of the cover and the bar, not a touch target's padding in.
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (align == com.alananasss.kittytune.data.local.FullPlayerInfoAlign.CENTER) {
            // Centred on the cover itself, not on what is left beside the heart: the same room is kept
            // free on both sides.
            text(Modifier.fillMaxWidth().padding(horizontal = CREDIT_BUTTON_ROOM))
        } else {
            text(
                Modifier.fillMaxWidth().padding(
                    start = if (heartAtStart) CREDIT_BUTTON_ROOM else 0.dp,
                    end = if (heartAtStart) 0.dp else CREDIT_BUTTON_ROOM,
                )
            )
        }
        Box(
            Modifier
                .align(if (heartAtStart) Alignment.CenterStart else Alignment.CenterEnd)
                .offset(x = if (heartAtStart) -QUIET_BUTTON_INSET else QUIET_BUTTON_INSET)
        ) { buttons() }
    }
}

/** Room the credit leaves for the heart (and the mix's dislike button beside it) on its side. */
private val CREDIT_BUTTON_ROOM = 48.dp

/**
 * The progress bar and the transport, as quiet as the reference has them.
 *
 * Nothing here is a filled button. That is the single biggest difference from the first attempt, which put
 * a 64 dp primary-coloured play button under the cover: on a screen whose purpose is reading along, the
 * loudest thing must not be a control. Apple's has a hairline bar, the two times at its ends, and five
 * small glyphs — and the remaining time counts down with a minus in front of it, which is worth copying
 * because it answers "how long left" without arithmetic.
 */
@Composable
private fun FullPlayerControls(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
    showText: Boolean,
    onToggleText: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        FullPlayerSeekBar(viewModel, palette)

        Spacer(Modifier.height(8.dp))

        // The middle three are centred on the bar itself, and the two outer glyphs sit flush with its ends,
        // like the times above them. Weighted spacers between buttons of unequal size left the pause button a
        // few pixels off centre and the outer icons a touch target's padding in from the edges, which is what
        // read as crooked (issue #66).
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            QuietButton(
                icon = Icons.Rounded.MoreHoriz,
                label = str("btn_more"),
                // Lit while its menu is open, like the lyrics button while the words show.
                tint = if (viewModel.showMenuSheet) palette.bright else palette.dim,
                onClick = { viewModel.uiCurrentTrack?.let { viewModel.showTrackOptions(it, fromPlayer = true) } },
                modifier = Modifier.align(Alignment.CenterStart).offset(x = -QUIET_BUTTON_INSET),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                QuietButton(
                    icon = Icons.Rounded.SkipPrevious,
                    label = str("player_previous"),
                    tint = palette.bright,
                    size = 28.dp,
                    onClick = { viewModel.smartPrevious() },
                )
                QuietButton(
                    icon = if (viewModel.uiIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    label = str("player_play_pause"),
                    tint = palette.bright,
                    size = 34.dp,
                    onClick = { viewModel.togglePlayPause() },
                )
                QuietButton(
                    icon = Icons.Rounded.SkipNext,
                    label = str("player_next"),
                    tint = palette.bright,
                    size = 28.dp,
                    onClick = { viewModel.playNext() },
                )
            }
            QuietButton(
                icon = Icons.Rounded.Lyrics,
                label = str("player_lyrics"),
                tint = if (showText) palette.bright else palette.dim,
                onClick = onToggleText,
                modifier = Modifier.align(Alignment.CenterEnd).offset(x = QUIET_BUTTON_INSET),
            )
        }

        Spacer(Modifier.height(6.dp))
        FullPlayerVolumeBar(viewModel = viewModel, palette = palette)
    }
}

/**
 * The full player's volume: the same styled track as the player bar's — plain, slim, wavy or squiggly, with
 * the dot that jumps when grabbed and the wave that moves only while music plays — in the artwork's colours.
 *
 * Laid out like the seek bar above it: the speaker at one end, glyph flush with the bar's end, and the level in
 * per cent at the other, its last digit flush with the other end. A second, louder speaker used to sit where the
 * level is: two near-identical icons that said nothing the track did not. The speaker mutes; the wheel works
 * anywhere on the row.
 */
@Composable
internal fun FullPlayerVolumeBar(
    viewModel: PlayerViewModel,
    palette: FullPlayerPalette,
) {
    val volume = viewModel.uiVolume.coerceIn(0f, 1f)
    val isMuted = volume <= 0.001f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .volumeWheel(
                currentVolume = { viewModel.uiVolume },
                onVolumeChange = {
                    viewModel.updateVolume(it)
                    viewModel.persistVolumeSoon()
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.alananasss.kittytune.ui.main.OutputDevicePicker(onSelect = { viewModel.changeOutputDevice(it) }) { pickerModifier ->
            QuietButton(
                icon = com.alananasss.kittytune.ui.main.volumeIcon(volume),
                label = if (isMuted) "Unmute" else str("volume_title"),
                tint = if (isMuted) palette.dim.copy(alpha = 0.45f) else palette.dim,
                size = 18.dp,
                onClick = { viewModel.toggleMute() },
                modifier = pickerModifier.offset(x = -VOLUME_BUTTON_INSET),
            )
        }
        com.alananasss.kittytune.ui.main.StyledVolumeTrack(
            volume = volume,
            isPlaying = viewModel.uiIsPlaying,
            activeColor = palette.bright,
            inactiveColor = palette.dim.copy(alpha = 0.25f),
            thumbColor = palette.bright,
            onVolumeChange = { viewModel.updateVolume(it) },
            onVolumeChangeFinished = { viewModel.persistVolume() },
            modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.Text(
            text = com.alananasss.kittytune.ui.main.volumePercentLabel(volume),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = if (isMuted) palette.dim.copy(alpha = 0.45f) else palette.dim,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(VOLUME_LABEL_WIDTH),
        )
    }
}

/** Space between a [QuietButton]'s touch target and its glyph, on each side. */
internal val QUIET_BUTTON_INSET = 9.dp

/** The same for the volume row's 18 dp speaker. */
private val VOLUME_BUTTON_INSET = 9.dp

/**
 * The level at the volume row's right end, as wide as the speaker at its left (18 dp glyph plus its insets),
 * so the track keeps the length it had and the text ends flush with the seek bar above.
 */
private val VOLUME_LABEL_WIDTH = 18.dp + VOLUME_BUTTON_INSET * 2

/** One glyph, no container, no ripple worth noticing. */
@Composable
internal fun QuietButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    size: androidx.compose.ui.unit.Dp = 20.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = modifier
            .size(size + QUIET_BUTTON_INSET * 2)
            .focusProperties { canFocus = false },
    ) {
        androidx.compose.material3.Icon(
            icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
internal fun FullPlayerSeekBar(viewModel: PlayerViewModel, palette: FullPlayerPalette) {
    PlaybackSeekBar(
        viewModel = viewModel,
        colors = SliderDefaults.colors(
            thumbColor = palette.bright,
            activeTrackColor = palette.bright,
            inactiveTrackColor = palette.dim.copy(alpha = 0.25f),
        ),
    ) { position, duration, slider ->
        Column(Modifier.fillMaxWidth()) {
            slider(Modifier.fillMaxWidth())

            val showRemaining = rememberShowRemainingTime()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimeLabel(makeTimeString(position), palette)
                // Where and how it plays, between the two times, as Apple Music sets its quality badge.
                AudioQualityPill(
                    viewModel = viewModel,
                    contentColor = palette.bright,
                    showLogo = viewModel.fullPlayerShowSourceLogo,
                    showCodec = viewModel.fullPlayerShowCodec,
                    modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp),
                )
                TimeLabel(
                    text = if (showRemaining) "-" + makeTimeString(duration - position) else makeTimeString(duration),
                    palette = palette,
                    modifier = Modifier
                        .widthIn(min = 56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { PlayerPreferences().setShowRemainingTime(!showRemaining) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun TimeLabel(text: String, palette: FullPlayerPalette, modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        color = palette.dim,
        modifier = modifier,
    )
}
