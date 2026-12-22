package com.alananasss.kittytune.ui.main

import androidx.compose.ui.unit.Dp
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.player.cover.AnimatedArtwork

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Tune

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ripple
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import com.alananasss.kittytune.ui.common.ArtistLinkText
import com.alananasss.kittytune.ui.common.Discord
import com.alananasss.kittytune.ui.common.DiscordOff
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.pet.PetPlacement
import com.alananasss.kittytune.ui.pet.PetWindowState
import com.alananasss.kittytune.ui.pet.placementIcon
import com.alananasss.kittytune.ui.pet.placementTitle
import com.alananasss.kittytune.ui.player.CodecBadge
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.RepeatMode
import com.alananasss.kittytune.utils.makeTimeString
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Podcasts
import com.alananasss.kittytune.ui.player.slider.mixGlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.sp

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.onClick
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.alananasss.kittytune.data.local.PlayerPreferences
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ViewSidebar

/**
 * Bottom full-width playback bar: track info left, transport + progress center,
 * lyrics/effects/queue/volume right — mirrors the reference player bar.
 */

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerBar(
    playerViewModel: PlayerViewModel,
    onToggleNowPlaying: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenDevices: (() -> Unit)? = null,
    onOpenSyncSettings: (() -> Unit)? = null,
    /**
     * The cover and the credit at the bottom left. It opened the side panel on its Info tab; it opens the
     * whole player now — "I think you can do this when you click on it, the player opens in full"
     * (issue #33). The Info tab is still one press away on the panel's own tab row.
     */
    onOpenFullPlayer: () -> Unit = {},
    isNowPlayingOpen: Boolean = false,
    isQueueOpen: Boolean = false,
    isDevicesOpen: Boolean = false,
    modifier: Modifier = Modifier,
    /** Floating only: told where the pill itself is, which the content uses to keep clear of it. */
    onBarPlaced: ((androidx.compose.ui.layout.LayoutCoordinates) -> Unit)? = null,
) {
    com.alananasss.kittytune.ui.debug.TraceRecompositions("PlayerBar")
    val vm = playerViewModel
    val track = vm.uiCurrentTrack
    val visibleButtons = rememberPlayerBarButtons()
    val showLyricsButton = rememberShowLyricsButton()
    val oneLineLyrics = rememberOneLineLyrics() && track != null
    val barStyle = rememberPlayerBarStyle()
    val isFloating = barStyle == com.alananasss.kittytune.data.local.PlayerBarStyle.FLOATING
    val floatLook = rememberFloatingBarLook()
    // Unified output + phone/Connect devices popover anchored to the speaker icon (#78).
    var showDevicesPopover by remember { mutableStateOf(false) }
    // In the pill every hover and press is a circle, like the pill itself; the stock shape is a squircle.
    val iconShapes = if (isFloating) IconButtonShapes(androidx.compose.foundation.shape.CircleShape, androidx.compose.foundation.shape.CircleShape) else IconButtonDefaults.shapes()

    Box(modifier, contentAlignment = Alignment.Center) {
    Surface(
        modifier = when (barStyle) {
            // A pill that floats clear of the window's edges, like a dock: centred, capped in width so it
            // reads as an object rather than a strip, lifted by a soft shadow and a hairline edge.
            com.alananasss.kittytune.data.local.PlayerBarStyle.FLOATING -> Modifier
                .fillMaxWidth(floatLook.widthPercent / 100f)
                .padding(horizontal = 24.dp)
                .height(76.dp)
                .then(onBarPlaced?.let { report -> Modifier.onGloballyPositioned { report(it) } } ?: Modifier)
                // The Kitty pet walks along the bar's top edge, wherever the bar is drawn.
                .onGloballyPositioned { com.alananasss.kittytune.ui.pet.PetBarAnchor.report(it) }
            else -> Modifier.fillMaxWidth().height(88.dp)
                .onGloballyPositioned { com.alananasss.kittytune.ui.pet.PetBarAnchor.report(it) }
        },
        shape = when (barStyle) {
            com.alananasss.kittytune.data.local.PlayerBarStyle.DEFAULT -> PanelShape
            com.alananasss.kittytune.data.local.PlayerBarStyle.ROUNDED -> RoundedCornerShape(28.dp)
            com.alananasss.kittytune.data.local.PlayerBarStyle.FLOATING -> RoundedCornerShape(floatLook.cornerDp.dp)
        },
        // Floating, it lies over the content: a little see-through, so what scrolls beneath shows, and lifted
        // by a deep soft shadow and a light edge so it reads as an object above the page.
        color = when {
            !isFloating -> com.alananasss.kittytune.ui.theme.panelColor()
            floatLook.isTranslucent -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        // A see-through container matches no colour role, so Material cannot work this one out.
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = if (isFloating) {
            androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
        } else null,
        shadowElevation = if (isFloating) 18.dp else 0.dp,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val barWidth = maxWidth
            val isCompact = barWidth < 900.dp
            val isVeryCompact = barWidth < 740.dp
            // Proportional to the bar's width rather than stepped at a few widths. The steps were where the
            // transport visibly jumped narrower while a window was being resized (issue #66).
            // Narrow bars give the title and the artist the room: at the smallest window the transport used to take
            // over 400 dp and left them about 50.
            val centerMax = lerpByWidth(barWidth, from = 700.dp to 264.dp, to = 1500.dp to 560.dp)
            // Never narrower than the buttons need: below that the play button was squeezed to a sliver while the
            // title and the volume took the room, and the shuffle went with it.
            val centerMin = maxOf(lerpByWidth(barWidth, from = 700.dp to 180.dp, to = 850.dp to 300.dp), if (isVeryCompact) 264.dp else 248.dp)

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (isFloating) 18.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // --- left: artwork + title/artist + like -----------------------------------
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (track != null) {
                        val trackInteractionSource = remember { MutableInteractionSource() }
                        val isTrackHovered by trackInteractionSource.collectIsHoveredAsState()
                        val hoverScrimAlpha by animateFloatAsState(
                            if (isTrackHovered) 0.48f else 0f,
                            tween(150),
                            label = "barArtworkHoverScrim",
                        )
                        // Artwork + title/artist open the now-playing panel on the track info tab (left click), or options popup (right click)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                // Yields width before the like button does. A Row measures its
                                // unweighted children first, so without this the artwork and title
                                // take what they want and the heart — last in the row — is the part
                                // that gets clipped away as the UI scale goes up (issue #33).
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(if (isFloating) 28.dp else 8.dp))
                                .hoverable(trackInteractionSource)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .onClick(
                                    matcher = PointerMatcher.mouse(PointerButton.Secondary),
                                    onClick = { vm.showTrackOptions(track, fromPlayer = true) }
                                )
                                .clickable(
                                    interactionSource = trackInteractionSource,
                                    indication = ripple(),
                                    onClick = onOpenFullPlayer,
                                )
                                .padding(4.dp),
                        ) {
                            val artworkSize by animateDpAsState(
                                if (isVeryCompact) 48.dp else if (isFloating) 52.dp else 56.dp,
                                tween(BAR_MORPH_MS, easing = FastOutSlowInEasing),
                                label = "barArtwork",
                            )
                            val artworkShape = RoundedCornerShape(if (isFloating) 26.dp else 8.dp)

                            Box(modifier = Modifier.size(artworkSize)) {
                                AnimatedArtwork(
                                    artworkUrl = track.fullResArtwork,
                                    animatedCoverUrl = vm.uiCurrentAnimatedCoverUrl,
                                    isPlaying = vm.uiIsPlaying,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(artworkShape),
                                )
                                if (hoverScrimAlpha > 0.01f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(artworkShape)
                                            .background(Color.Black.copy(alpha = hoverScrimAlpha)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.OpenInFull,
                                            contentDescription = str("btn_fullscreen"),
                                            tint = Color.White.copy(alpha = (hoverScrimAlpha / 0.48f).coerceIn(0f, 1f)),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                // The source is in the quality pill under the artist now, not stuck on the sleeve's corner.
                            }
                            val artworkGap by animateDpAsState(
                                if (isVeryCompact) 8.dp else 12.dp, tween(BAR_MORPH_MS), label = "barArtworkGap",
                            )
                            val titleMaxWidth by animateDpAsState(
                                if (isCompact) 180.dp else 260.dp,
                                tween(BAR_MORPH_MS, easing = FastOutSlowInEasing),
                                label = "barTitleWidth",
                            )
                            Spacer(Modifier.width(artworkGap))
                            Column(
                                modifier = Modifier.weight(1f, fill = false).widthIn(max = titleMaxWidth),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = track.title.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val deviceLabel = vm.playbackDeviceLabel
                                    if (deviceLabel != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    if (onOpenDevices != null) onOpenDevices()
                                                    else showDevicesPopover = true
                                                }
                                                .padding(end = 6.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Devices,
                                                null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                text = deviceLabel,
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "·",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    ArtistLinkText(
                                        track = track,
                                        onArtistClick = vm::navigateToTrackArtist,
                                        text = track.displayArtist.ifBlank { track.user?.username.orEmpty() },
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (track.user?.verified == true) {
                                        Spacer(Modifier.width(3.dp))
                                        Icon(
                                            Icons.Rounded.Verified,
                                            null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    // ArtifactNet AI-detection badge (issue #41)
                                    com.alananasss.kittytune.ui.player.ai.AiDetectionBadge(
                                        result = vm.uiAiDetectionResult,
                                        showPending = !vm.isRemotePlayback,
                                        textColor = MaterialTheme.colorScheme.onSurface,
                                        onClick = { vm.showAiDetectionSheet = true },
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    com.alananasss.kittytune.ui.player.AudioQualityPill(
                                        viewModel = vm,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                    com.alananasss.kittytune.ui.together.TogetherSyncBadge(Modifier.padding(start = 4.dp, top = 2.dp))
                                }
                            }
                        }
                        if (PlayerPreferences.PLAYER_BAR_BUTTON_LIKE in visibleButtons) {
                            Spacer(Modifier.width(8.dp))
                            IconButton(shapes = iconShapes, onClick = { vm.toggleLike() }) {
                                Icon(
                                    if (vm.uiIsLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = str("player_like"),
                                    tint = if (vm.uiIsLiked) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            if (vm.uiIsYourMixActive) {
                                Spacer(Modifier.width(4.dp))
                                val dislike = com.alananasss.kittytune.ui.common.rememberDislikeFill(vm.uiCurrentTrack?.id)
                                IconButton(
                                    shapes = iconShapes,
                                    onClick = { dislike.press { vm.dislikeCurrentTrackInMix() } }
                                ) {
                                    com.alananasss.kittytune.ui.common.DislikeFillIcon(
                                        fill = dislike,
                                        contentDescription = str("mix_dislike"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fillTint = MaterialTheme.colorScheme.primary,
                                        size = 20.dp,
                                    )
                                }
                            }
                        }
                    }
                }

                // --- center: transport + progress ------------------------------------------
                Column(
                    // The seek bar is thinner than its row, so the pair looks centred a little below its middle.
                    modifier = Modifier.widthIn(min = centerMin, max = maxOf(centerMin, if (isVeryCompact) centerMin else centerMax)).padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                ) {
                    // The floating pill is its own object with air around it, so its buttons get air between them
                    // too: at the docked bar's 6 dp they read as one strip on the pill (round 5).
                    val transportGap = if (isFloating) 12.dp else 6.dp
                    if (PlayerPreferences.PLAYER_BAR_BUTTON_SHUFFLE in visibleButtons) {
                        ExpressiveToggleButton(
                            selected = vm.uiShuffleEnabled,
                            icon = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            onClick = { vm.toggleShuffle() },
                        )
                        Spacer(Modifier.width(transportGap))
                    }

                    val backInteractionSource = remember { MutableInteractionSource() }
                    val nextInteractionSource = remember { MutableInteractionSource() }
                    val playPauseInteractionSource = remember { MutableInteractionSource() }

                    val isPlayPausePressed by playPauseInteractionSource.collectIsPressedAsState()
                    val isBackPressed by backInteractionSource.collectIsPressedAsState()
                    val isNextPressed by nextInteractionSource.collectIsPressedAsState()
                    val isPlayPauseHovered by playPauseInteractionSource.collectIsHoveredAsState()
                    val isBackHovered by backInteractionSource.collectIsHoveredAsState()
                    val isNextHovered by nextInteractionSource.collectIsHoveredAsState()

                    val playPauseWeight by animateFloatAsState(
                        targetValue = when {
                            isPlayPausePressed -> 2.0f
                            isBackPressed || isNextPressed -> 1.1f
                            isPlayPauseHovered -> 1.5f
                            else -> 1.3f
                        },
                        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
                        label = "playPauseWeight"
                    )
                    val backButtonWeight by animateFloatAsState(
                        targetValue = when {
                            isBackPressed -> 0.7f
                            isPlayPausePressed -> 0.3f
                            isBackHovered && !isPlayPauseHovered -> 0.55f
                            else -> 0.45f
                        },
                        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
                        label = "backButtonWeight"
                    )
                    val nextButtonWeight by animateFloatAsState(
                        targetValue = when {
                            isNextPressed -> 0.7f
                            isPlayPausePressed -> 0.3f
                            isNextHovered && !isPlayPauseHovered -> 0.55f
                            else -> 0.45f
                        },
                        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
                        label = "nextButtonWeight"
                    )

                    val sideHoverColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    val sideIdleColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    val playHoverColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)

                    Box(
                        modifier = Modifier
                            .height(42.dp)
                            .weight(backButtonWeight)
                            .clip(RoundedCornerShape(50))
                            .background(if (isBackHovered) sideHoverColor else sideIdleColor)
                            .hoverable(backInteractionSource)
                            .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
                            .clickable(
                                interactionSource = backInteractionSource,
                                indication = ripple()
                            ) { vm.smartPrevious() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, null, modifier = Modifier.size(22.dp))
                    }

                    Spacer(Modifier.width(transportGap))

                    Box(
                        modifier = Modifier
                            .height(42.dp)
                            .weight(playPauseWeight)
                            // The pet walks up to this button and waits by it when the music stops.
                            .onGloballyPositioned { com.alananasss.kittytune.ui.pet.PetBarAnchor.reportPlayButton(it) }
                            .clip(RoundedCornerShape(50))
                            .background(if (isPlayPauseHovered) playHoverColor else MaterialTheme.colorScheme.primary)
                            .hoverable(playPauseInteractionSource)
                            .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
                            .clickable(
                                interactionSource = playPauseInteractionSource,
                                indication = ripple()
                            ) { vm.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (vm.uiIsLoading && vm.uiIsPlaying) {
                            Box(contentAlignment = Alignment.Center) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Icon(
                                    Icons.Rounded.Pause,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else {
                            Icon(
                                if (vm.uiIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }

                    Spacer(Modifier.width(transportGap))

                    Box(
                        modifier = Modifier
                            .height(42.dp)
                            .weight(nextButtonWeight)
                            .clip(RoundedCornerShape(50))
                            .background(if (isNextHovered) sideHoverColor else sideIdleColor)
                            .hoverable(nextInteractionSource)
                            .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
                            .clickable(
                                interactionSource = nextInteractionSource,
                                indication = ripple()
                            ) { vm.playNext() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SkipNext, null, modifier = Modifier.size(22.dp))
                    }

                    if (PlayerPreferences.PLAYER_BAR_BUTTON_REPEAT in visibleButtons) {
                        Spacer(Modifier.width(transportGap))
                        ExpressiveToggleButton(
                            selected = vm.uiRepeatMode != RepeatMode.NONE,
                            icon = if (vm.uiRepeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne
                            else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            onClick = { vm.toggleRepeatMode() },
                        )
                    }
                }

                PlaybackProgressRow(vm)
            }

            val verticalVolumeSlider = rememberVerticalVolumeSlider()

            // --- right: lyrics / effects / queue / volume ------------------------------
            // Narrow, the right side takes only what its buttons need and the title gets the rest, instead of both
            // sides getting an equal share that left the title nothing.
            Row(
                modifier = if (isVeryCompact) Modifier else Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                if (showLyricsButton && PlayerPreferences.PLAYER_BAR_BUTTON_LYRICS in visibleButtons) {
                    IconButton(
                        shapes = iconShapes,
                        onClick = onOpenLyrics,
                    ) {
                        Icon(
                            painter = com.alananasss.kittytune.ui.common.appPainterResource("icons/lyrics.svg"),
                            contentDescription = "Lyrics",
                            // Lit while the lyrics are open, like any toggle, not whenever a track has them.
                            tint = if (vm.showLyricsSheet) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                // Buttons that make way for a narrow window fold away rather than vanishing in one frame, which
                // shoved everything beside them sideways mid-resize (issue #66).
                AnimatedVisibility(
                    visible = !isVeryCompact && PlayerPreferences.PLAYER_BAR_BUTTON_MINIPLAYER in visibleButtons,
                    enter = barButtonEnter,
                    exit = barButtonExit,
                ) {
                    Tip(str("mini_player_title")) {
                        IconButton(
                            shapes = iconShapes,
                            onClick = { vm.toggleMiniPlayer() },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = str("mini_player_title"),
                                tint = if (vm.isMiniPlayerVisible) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = !isVeryCompact && PlayerPreferences.PLAYER_BAR_BUTTON_PET in visibleButtons,
                    enter = barButtonEnter,
                    exit = barButtonExit,
                ) {
                    PetBarButton(shapes = iconShapes)
                }
                if (PlayerPreferences.PLAYER_BAR_BUTTON_PANEL in visibleButtons) {
                    IconButton(
                        shapes = iconShapes,
                        onClick = onToggleNowPlaying,
                    ) {
                        Icon(
                            Icons.Rounded.ViewSidebar,
                            contentDescription = null,
                            tint = if (isNowPlayingOpen) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                // The panel this opens also has a queue tab, so hiding this button costs the queue
                // a click rather than access to it (issue #33).
                AnimatedVisibility(
                    visible = !isCompact && PlayerPreferences.PLAYER_BAR_BUTTON_QUEUE in visibleButtons,
                    enter = barButtonEnter,
                    exit = barButtonExit,
                ) {
                    IconButton(
                        shapes = iconShapes,
                        onClick = onOpenQueue,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = if (isQueueOpen) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !isCompact && PlayerPreferences.PLAYER_BAR_BUTTON_TOGETHER in visibleButtons,
                    enter = barButtonEnter,
                    exit = barButtonExit,
                ) {
                    val activeTogether by com.alananasss.kittytune.data.together.Together.active.collectAsState()
                    Tip(str("together_live_title")) {
                        IconButton(
                            shapes = iconShapes,
                            onClick = { vm.showLiveListenDialog = !vm.showLiveListenDialog },
                        ) {
                            Icon(
                                androidx.compose.material.icons.Icons.Rounded.Podcasts,
                                contentDescription = str("together_live_title"),
                                tint = if (activeTogether != null || vm.showLiveListenDialog) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                if (!isCompact && PlayerPreferences.PLAYER_BAR_BUTTON_TOGETHER_REACTIONS in visibleButtons) {
                    com.alananasss.kittytune.ui.together.TogetherReactionButton()
                }
                AnimatedVisibility(
                    visible = !isCompact && PlayerPreferences.PLAYER_BAR_BUTTON_PRIVATE_SESSION in visibleButtons,
                    enter = barButtonEnter,
                    exit = barButtonExit,
                ) {
                    val privateSession by com.alananasss.kittytune.data.network.SoundCloudTelemetryTracker.privateSession.collectAsState()
                    Tip(str("sc_telemetry_private_title")) {
                        IconButton(
                            shapes = iconShapes,
                            onClick = {
                                com.alananasss.kittytune.data.network.SoundCloudTelemetryTracker.setPrivateSession(!privateSession)
                            },
                        ) {
                            Icon(
                                androidx.compose.material.icons.Icons.Rounded.VisibilityOff,
                                contentDescription = str("sc_telemetry_private_title"),
                                tint = if (privateSession) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = !isCompact && PlayerPreferences.PLAYER_BAR_BUTTON_DISCORD in visibleButtons,
                    enter = barButtonEnter,
                    exit = barButtonExit,
                ) {
                    DiscordBarButton(shapes = iconShapes)
                }
                // Automix: lit while on; opens its window above the bar (tester's list, 75).
                AnimatedVisibility(
                    visible = !isCompact && PlayerPreferences.PLAYER_BAR_BUTTON_AUTOMIX in visibleButtons,
                    enter = barButtonEnter,
                    exit = barButtonExit,
                ) {
                    com.alananasss.kittytune.ui.player.automix.AutomixBarButton(vm, iconShapes)
                }
                AnimatedVisibility(
                    visible = !isCompact && PlayerPreferences.PLAYER_BAR_BUTTON_DEVICES in visibleButtons,
                    enter = barButtonEnter,
                    exit = barButtonExit,
                ) {
                    Tip(str("connect_devices")) {
                        IconButton(
                            shapes = iconShapes,
                            onClick = {
                                if (onOpenDevices != null) onOpenDevices()
                                else showDevicesPopover = true
                            },
                        ) {
                            Icon(
                                Icons.Rounded.Devices,
                                contentDescription = str("connect_devices"),
                                tint = if (showDevicesPopover || isDevicesOpen || vm.isRemotePlayback) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                VolumeControl(
                    volume = vm.uiVolume,
                    preferVertical = verticalVolumeSlider,
                    isPlaying = vm.uiIsPlaying,
                    onVolumeChange = { vm.updateVolume(it) },
                    onVolumeChangeFinished = { vm.persistVolume() },
                    onVolumeScrolled = { vm.updateVolume(it); vm.persistVolumeSoon() },
                    onToggleMute = { vm.toggleMute() },
                    shapes = iconShapes,
                    onSelectDevice = { vm.changeOutputDevice(it) },
                    onOpenSyncSettings = onOpenSyncSettings,
                    externalDeviceMenuExpanded = showDevicesPopover,
                    onDismissExternalDeviceMenu = { showDevicesPopover = false },
                )
            }
        }
    }
    }
    // Above the play button: the transport is centred in the bar, its two sides having equal weight.
    // Keep mounted while a track is active so opening/closing the non-fullscreen lyrics sheet fades smoothly.
    if (track != null) {
        FloatingLyricChip(
            vm = vm,
            visible = oneLineLyrics && !vm.showLyricsSheet,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}
}

@Composable
internal fun DiscordBarButton(shapes: IconButtonShapes = IconButtonDefaults.shapes()) {
    val prefs = remember { PlayerPreferences() }
    val discordEnabled by remember(prefs) { prefs.discordRpcEnabledFlow() }
        .collectAsState(initial = prefs.getDiscordRpcEnabled())
    val label = str(
        if (discordEnabled) "player_button_discord_disable"
        else "player_button_discord_enable"
    )
    Tip(label) {
        IconButton(
            shapes = shapes,
            modifier = Modifier.semantics { selected = discordEnabled },
            onClick = { prefs.setDiscordRpcEnabled(!discordEnabled) },
        ) {
            Icon(
                imageVector = if (discordEnabled) Icons.Rounded.Discord else Icons.Rounded.DiscordOff,
                contentDescription = label,
                tint = if (discordEnabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PetBarButton(shapes: IconButtonShapes) {
    val petShown = PetWindowState.visible
    var showPlacementMenu by remember { mutableStateOf(false) }

    Box {
        Tip(
            text = str(if (petShown) "pet_desk_hide" else "pet_desk_tray_show"),
            enabled = !showPlacementMenu,
        ) {
            IconButton(
                shapes = shapes,
                modifier = Modifier.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) {
                    showPlacementMenu = true
                },
                onClick = PetWindowState::toggle,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Pets,
                    contentDescription = str("pet_settings_title"),
                    tint = if (petShown) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DropdownMenu(
            expanded = showPlacementMenu,
            onDismissRequest = { showPlacementMenu = false },
            shape = RoundedCornerShape(16.dp),
        ) {
            val currentPlacement = PetWindowState.placement
            PetPlacement.entries.forEach { placement ->
                val isCurrent = placement == currentPlacement
                DropdownMenuItem(
                    text = { Text(str(placementTitle(placement))) },
                    leadingIcon = { Icon(placementIcon(placement), contentDescription = null) },
                    trailingIcon = if (isCurrent) {
                        {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else null,
                    modifier = Modifier.semantics { selected = isCurrent },
                    onClick = {
                        showPlacementMenu = false
                        PetWindowState.moveTo(placement)
                    },
                )
            }
        }
    }
}

/** How long the player bar takes to settle into a new width's layout. */
private const val BAR_MORPH_MS = 280

private val barButtonEnter = fadeIn(tween(BAR_MORPH_MS)) + expandHorizontally(tween(BAR_MORPH_MS, easing = FastOutSlowInEasing))
private val barButtonExit = fadeOut(tween(BAR_MORPH_MS / 2)) + shrinkHorizontally(tween(BAR_MORPH_MS, easing = FastOutSlowInEasing))

/** A size that follows the bar's width linearly between two points and holds at either end. */
private fun lerpByWidth(width: Dp, from: Pair<Dp, Dp>, to: Pair<Dp, Dp>): Dp {
    val t = ((width - from.first) / (to.first - from.first)).coerceIn(0f, 1f)
    return from.second + (to.second - from.second) * t
}

/**
 * Elapsed time, seek bar and duration.
 *
 * Its own composable so the position, which changes several times a second, only recomposes this
 * row. Read inline, it used to recompose the whole player bar on every tick.
 */
@Composable
private fun PlaybackProgressRow(vm: PlayerViewModel) {
    PlaybackSeekBar(vm) { position, duration, slider ->
        val showRemaining = rememberShowRemainingTime()
        PlaybackProgressRowContent(
            position = position,
            duration = duration,
            showRemaining = showRemaining,
            onToggleRemaining = { PlayerPreferences().setShowRemainingTime(it) },
            slider = slider,
            // A slider asks for 48 dp. With the 42 dp buttons above, that was taller than the bar itself, and the
            // buttons ended up against its top edge.
            modifier = Modifier.height(28.dp),
        )
    }
}

/**
 * Elapsed time, seek bar and duration/remaining label with symmetric spacing on both sides of the
 * slider and tabular digits so ticks never jitter the track.
 */
@Composable
internal fun PlaybackProgressRowContent(
    position: Long,
    duration: Long,
    showRemaining: Boolean,
    onToggleRemaining: (Boolean) -> Unit,
    slider: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = makeTimeString(position),
            style = timeStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
        slider(Modifier.weight(1f).padding(horizontal = 4.dp))

        Text(
            text = if (showRemaining) "-" + makeTimeString((duration - position).coerceAtLeast(0L)) else makeTimeString(duration),
            style = timeStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { onToggleRemaining(!showRemaining) }
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

/**
 * Shuffle / repeat, in the same language as the transport pills next to them: 42 dp tall,
 * springy, and morphing shape rather than a static circle glued to the end of the row.
 *
 * The shape carries the state as much as the colour does — round when off, noticeably squarer
 * when on — which is the Material 3 Expressive selected-toggle treatment and reads even in a
 * monochrome palette, where a container tint alone was too subtle to tell apart.
 */
@Composable
private fun ExpressiveToggleButton(
    selected: Boolean,
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()

    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 12.dp
            selected -> 14.dp
            else -> 21.dp
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "toggleCorner",
    )
    val width by animateDpAsState(
        targetValue = when {
            pressed -> 40.dp
            hovered -> 48.dp
            else -> 42.dp
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "toggleWidth",
    )

    val container = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer
        hovered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .size(width = width, height = 42.dp)
            .clip(RoundedCornerShape(corner))
            .background(container)
            .hoverable(interaction)
            .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Reactive read of which optional player-bar buttons the user keeps; recomposes on pref changes.
 */
@Composable
private fun rememberPlayerBarStyle(): com.alananasss.kittytune.data.local.PlayerBarStyle {
    val prefsSnapshot by com.alananasss.kittytune.core.Prefs.flow.collectAsState()
    return remember(prefsSnapshot) { PlayerPreferences().getPlayerBarStyle() }
}

@Composable
internal fun rememberFloatingBarLook(): com.alananasss.kittytune.data.local.FloatingBarLook {
    val prefs = remember { PlayerPreferences() }
    val look by remember(prefs) { prefs.floatingBarLookFlow() }
        .collectAsState(initial = remember(prefs) { prefs.getFloatingBarLook() })
    return look
}

@Composable
private fun rememberPlayerBarButtons(): Set<String> {
    val prefsSnapshot by com.alananasss.kittytune.core.Prefs.flow.collectAsState()
    return remember(prefsSnapshot) { PlayerPreferences().getPlayerBarButtons() }
}

/** Reactive read of the lyrics button's own switch, which lives in the lyrics settings. */
@Composable
private fun rememberShowLyricsButton(): Boolean {
    val prefsSnapshot by com.alananasss.kittytune.core.Prefs.flow.collectAsState()
    return remember(prefsSnapshot) { PlayerPreferences().getShowLyricsButtonEnabled() }
}

@Composable
private fun rememberOneLineLyrics(): Boolean {
    val prefsSnapshot by com.alananasss.kittytune.core.Prefs.flow.collectAsState()
    return remember(prefsSnapshot) { PlayerPreferences().getOneLineLyricsEnabled() }
}

/**
 * Reactive read of the "vertical volume slider" setting; recomposes when the pref changes.
 */
@Composable
private fun rememberVerticalVolumeSlider(): Boolean {
    val prefsSnapshot by com.alananasss.kittytune.core.Prefs.flow.collectAsState()
    return remember(prefsSnapshot) {
        com.alananasss.kittytune.data.local.PlayerPreferences().getVerticalVolumeSlider()
    }
}

