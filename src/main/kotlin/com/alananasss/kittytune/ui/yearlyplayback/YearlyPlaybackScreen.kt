@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)

package com.alananasss.kittytune.ui.yearlyplayback

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alananasss.kittytune.R
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.GlobalShortcutDispatcher
import com.alananasss.kittytune.core.Toaster
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.network.RetrofitClient
import com.alananasss.kittytune.data.network.fetchTrackByIdMobile
import com.alananasss.kittytune.data.yearlyplayback.Block
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackState
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackTarget
import com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackVariant
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.appPainterResource
import com.alananasss.kittytune.ui.player.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val WRAPPED_STORY_KEYS = setOf(
    Key.Spacebar,
    Key.DirectionLeft,
    Key.DirectionRight,
    Key.M,
)

@Composable
fun YearlyPlaybackScreen(
    onClose: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenPassport: () -> Unit,
    onNavigateToPlaylist: (String) -> Unit,
    playerViewModel: PlayerViewModel,
    year: Int = 2026,
    target: YearlyPlaybackTarget = YearlyPlaybackTarget.FAN,
    modifier: Modifier = Modifier,
) {
    val viewModel: YearlyPlaybackViewModel = viewModel(key = "yearly_playback_${year}_${target.name}") {
        YearlyPlaybackViewModel()
    }
    val state by viewModel.state.collectAsState()
    val blocks by viewModel.blocks.collectAsState()
    val imageAssets by viewModel.imageAssets.collectAsState()
    val rivBytes by viewModel.rivBytes.collectAsState()
    val currentIndex by viewModel.currentIndex.collectAsState()
    val isPaused by viewModel.isPaused.collectAsState()
    val isMuted by viewModel.isMuted.collectAsState()
    val displayMode by viewModel.displayMode.collectAsState()
    val slideTiming by viewModel.slideTiming.collectAsState()
    val likedPlaylistUrns by viewModel.likedPlaylistUrns.collectAsState()
    val snippetTrack by viewModel.currentSnippetTrack.collectAsState()
    val isSnippetBuffering by viewModel.isSnippetBuffering.collectAsState()

    val canUseZeroCopyRive = rememberCanUseZeroCopyRive()
    val scope = rememberCoroutineScope()
    var showShareDialog by remember { mutableStateOf(false) }
    var forceComposeFallback by remember { mutableStateOf(false) }
    var nativeSlideCapturer by remember { mutableStateOf<(() -> ByteArray?)?>(null) }
    var capturedShareSlidePng by remember { mutableStateOf<ByteArray?>(null) }
    var capturedShareBlock by remember { mutableStateOf<Block?>(null) }
    var capturedShareWasStory by remember { mutableStateOf(true) }
    val shareActionRef = remember { mutableStateOf<() -> Unit>({}) }

    LaunchedEffect(rivBytes) {
        if (rivBytes != null) forceComposeFallback = false
    }

    val selectedVariant = remember(year) {
        when {
            year >= 2026 -> YearlyPlaybackVariant.CURRENT_YEAR
            year == 2025 -> YearlyPlaybackVariant.PREVIOUS_YEAR
            else -> YearlyPlaybackVariant.MOCK
        }
    }

    LaunchedEffect(year, target) {
        viewModel.loadData(target = target, variant = selectedVariant, year = year)
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event is com.alananasss.kittytune.data.yearlyplayback.YearlyPlaybackEvent.LikePlaylist && event.liked) {
                Toaster.show(str("yearly_playback_playlist_saved"))
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stop(restoreMainIfPaused = true)
        }
    }

    BackHandler(onBack = {
        if (showShareDialog) {
            showShareDialog = false
        } else {
            onClose()
        }
    })

    val onKey by rememberUpdatedState<(Key) -> Unit> { key ->
        when (key) {
            Key.DirectionLeft -> if (displayMode == WrappedDisplayMode.STORY) viewModel.previousBlock()
            Key.DirectionRight -> if (displayMode == WrappedDisplayMode.STORY) viewModel.nextBlock()
            Key.Spacebar -> if (displayMode == WrappedDisplayMode.STORY) viewModel.togglePause()
            Key.M -> viewModel.toggleMute()
            else -> Unit
        }
    }

    DisposableEffect(Unit) {
        val previous = GlobalShortcutDispatcher.interceptor
        GlobalShortcutDispatcher.interceptor = { event ->
            val plain = !event.isShiftPressed && !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
            if (plain && event.key in WRAPPED_STORY_KEYS && !showShareDialog) {
                if (event.type == KeyEventType.KeyDown) onKey(event.key)
                true
            } else {
                previous?.invoke(event) ?: false
            }
        }
        onDispose { GlobalShortcutDispatcher.interceptor = previous }
    }

    val callbacks = remember(viewModel, playerViewModel, onNavigateToPlaylist, onOpenStats, onOpenPassport) {
        WrappedSlideCallbacks(
            onPlayTrack = { title, artist, stub ->
                scope.launch {
                    val domainTrack = withContext(Dispatchers.IO) {
                        val api = RetrofitClient.create()
                        val directId = stub?.numericId?.takeIf { it > 0L }
                        if (directId != null) {
                            runCatching { api.fetchTrackByIdMobile(directId) }.getOrNull()
                                ?: stub.toDomainTrack()
                        } else if (title.isNotBlank()) {
                            val q = if (artist.isNotBlank()) "$title $artist" else title
                            runCatching { api.searchTracks(q, limit = 6).collection }.getOrNull()?.let { candidates ->
                                candidates.firstOrNull {
                                    it.title.equals(title, ignoreCase = true)
                                } ?: candidates.firstOrNull()
                            }
                        } else {
                            null
                        }
                    }
                    if (domainTrack != null) {
                        viewModel.releaseForNavigationHandoff()
                        playerViewModel.playPlaylist(listOf(domainTrack), 0)
                    } else {
                        Toaster.show(str("yearly_playback_error_title"))
                    }
                }
            },
            onOpenArtist = { artistName, stub ->
                viewModel.releaseForNavigationHandoff()
                val directId = stub?.user?.takeIf {
                    it.displayName.equals(artistName, ignoreCase = true) && it.numericId > 0L
                }?.numericId
                if (directId != null) {
                    playerViewModel.navigateToPlaylistId = "profile:$directId"
                } else if (artistName.isNotBlank()) {
                    playerViewModel.resolveAndNavigateToArtist(artistName, null)
                }
            },
            onSavePlaylistToggle = { saveBlock -> viewModel.toggleSavePlaylist(saveBlock) },
            onArtboardAction = { action ->
                viewModel.handleArtboardAction(action) { urn ->
                    viewModel.releaseForNavigationHandoff()
                    onNavigateToPlaylist(urn)
                }
            },
            onOpenPlaylistUrn = { urn ->
                viewModel.releaseForNavigationHandoff()
                onNavigateToPlaylist(urn)
            },
            onOpenStats = {
                viewModel.releaseForNavigationHandoff()
                onOpenStats()
            },
            onOpenPassport = {
                viewModel.releaseForNavigationHandoff()
                onOpenPassport()
            },
            onShare = {
                shareActionRef.value()
            },
        )
    }

    val activeBlock = (state as? YearlyPlaybackState.Display)?.block ?: blocks.getOrNull(currentIndex)
    val scheme = MaterialTheme.colorScheme
    val isStoryDisplay = displayMode == WrappedDisplayMode.STORY
    shareActionRef.value = {
        viewModel.pausePlayback()
        capturedShareWasStory = isStoryDisplay
        capturedShareBlock = activeBlock
        capturedShareSlidePng = if (isStoryDisplay && activeBlock is Block.ArtBoard) {
            nativeSlideCapturer?.invoke()
        } else {
            null
        }
        showShareDialog = true
    }
    val studioAccentTarget = if (isStoryDisplay) {
        slideStudioAccentFor(activeBlock, currentIndex)
    } else {
        scheme.primary
    }
    val studioBaseTarget = if (isStoryDisplay) {
        lerp(Color(0xFF0A0B0F), studioAccentTarget, 0.065f)
    } else {
        scheme.background
    }
    val studioContentTarget = if (isStoryDisplay) Color(0xFFF4F4F7) else scheme.onBackground

    val animatedContainer by animateColorAsState(
        targetValue = if (state is YearlyPlaybackState.Display || state is YearlyPlaybackState.Prepare) {
            if (isStoryDisplay) studioBaseTarget else scheme.background
        } else {
            scheme.background
        },
        animationSpec = tween(480),
        label = "wrappedBg",
    )
    val animatedContent by animateColorAsState(
        targetValue = if (state is YearlyPlaybackState.Display && isStoryDisplay) {
            studioContentTarget
        } else if (state is YearlyPlaybackState.Prepare) {
            Color(0xFFF4F4F7)
        } else {
            scheme.onBackground
        },
        animationSpec = tween(480),
        label = "wrappedFg",
    )
    val animatedAccent by animateColorAsState(
        targetValue = if (state is YearlyPlaybackState.Display || state is YearlyPlaybackState.Prepare) {
            studioAccentTarget
        } else {
            scheme.primary
        },
        animationSpec = tween(480),
        label = "wrappedAccent",
    )

    var stageFirstFrameReady by remember(rivBytes, canUseZeroCopyRive, forceComposeFallback) {
        mutableStateOf(false)
    }
    val showNativeHost = rivBytes != null && canUseZeroCopyRive && !forceComposeFallback
    val showNativeForActive = activeBlock is Block.ArtBoard && showNativeHost

    LaunchedEffect(showNativeForActive) {
        if (!showNativeForActive) stageFirstFrameReady = true
    }

    LaunchedEffect(showNativeForActive, stageFirstFrameReady) {
        viewModel.setStageReady(!showNativeForActive || stageFirstFrameReady)
    }

    val slideProgress = remember { Animatable(0f) }
    LaunchedEffect(slideTiming, displayMode, state, stageFirstFrameReady, showNativeForActive) {
        if (state !is YearlyPlaybackState.Display || displayMode != WrappedDisplayMode.STORY) return@LaunchedEffect
        slideProgress.snapTo(slideTiming.initialProgress.coerceIn(0f, 1f))
        val waitingInitial = showNativeForActive && !stageFirstFrameReady
        if (!slideTiming.isRunning || waitingInitial) return@LaunchedEffect
        val remainingMs = slideTiming.remainingMs.toInt().coerceAtLeast(1)
        slideProgress.animateTo(1f, tween(remainingMs, easing = LinearEasing))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(animatedContainer),
    ) {
        when (val s = state) {
            is YearlyPlaybackState.Prepare -> {
                WrappedPrepareView(
                    year = year,
                    onClose = onClose,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            is YearlyPlaybackState.Empty -> {
                WrappedStatusMessageView(
                    icon = Icons.Rounded.HistoryToggleOff,
                    title = str("yearly_playback_empty_title"),
                    description = str("yearly_playback_empty_desc"),
                    actionLabel = str("btn_close"),
                    onAction = onClose,
                    onClose = onClose,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            is YearlyPlaybackState.Error -> {
                WrappedStatusMessageView(
                    icon = Icons.Rounded.CloudOff,
                    title = str("yearly_playback_error_title"),
                    description = str("yearly_playback_error_desc"),
                    actionLabel = str("yearly_playback_retry"),
                    onAction = { viewModel.loadData(target, selectedVariant, year, force = true) },
                    onClose = onClose,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            is YearlyPlaybackState.Display -> {
                if (displayMode == WrappedDisplayMode.STORY) {
                    WrappedMorphingBackdrop(
                        targetPolygon = slidePolygonFor(s.block, currentIndex),
                        accentColor = animatedAccent,
                    )
                }

                CompositionLocalProvider(
                    LocalContentColor provides animatedContent,
                    LocalWrappedOnAccent provides if (isStoryDisplay) Color(0xFF0A0B0F) else scheme.onPrimary,
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        WrappedTopHeaderBar(
                            year = year,
                            target = target,
                            slideTitle = slideTitleForBlock(s.block, year),
                            totalSteps = s.totalBlocks,
                            currentStep = currentIndex,
                            activeProgress = { slideProgress.value },
                            isStoryMode = isStoryDisplay,
                            onModeChange = { story ->
                                viewModel.setDisplayMode(if (story) WrappedDisplayMode.STORY else WrappedDisplayMode.BENTO)
                            },
                            onSelectStep = { idx -> viewModel.selectBlock(idx) },
                            onShare = callbacks.onShare,
                            onClose = onClose,
                            contentColor = animatedContent,
                            accentColor = animatedAccent,
                            studioDarkChrome = isStoryDisplay,
                        )

                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            // Keep the 9:16 native GPU Rive stage mounted (paused & zero-draw when hidden)
                            // so switching Story -> Vue globale -> Story never destroys/reloads Rive or desyncs frames.
                            WrappedVerticalPhoneStoryStage(
                                state = s,
                                currentIndex = currentIndex,
                                artboardResetKey = slideTiming.generation,
                                isStageVisible = isStoryDisplay,
                                year = year,
                                rivBytes = rivBytes,
                                canUseZeroCopyRive = canUseZeroCopyRive,
                                forceComposeFallback = forceComposeFallback,
                                onRequestFallback = { forceComposeFallback = true },
                                onFirstFrameReady = {
                                    stageFirstFrameReady = true
                                    viewModel.onStageFirstFrameReady()
                                },
                                imageAssets = imageAssets,
                                likedPlaylistUrns = likedPlaylistUrns,
                                isPaused = isPaused || !isStoryDisplay,
                                onRegisterSlideCapture = { capturer -> nativeSlideCapturer = capturer },
                                callbacks = callbacks,
                                contentColor = animatedContent,
                                accentColor = animatedAccent,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = if (isStoryDisplay) 1f else 0f },
                            )

                            if (!isStoryDisplay) {
                                WrappedBentoOverviewBoard(
                                    blocks = blocks,
                                    year = year,
                                    imageAssets = imageAssets,
                                    likedPlaylistUrns = likedPlaylistUrns,
                                    onSelectSlide = { idx -> viewModel.jumpToSlideFromBento(idx) },
                                    callbacks = callbacks,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(animatedContainer),
                                )
                            }
                        }

                        if (isStoryDisplay || (snippetTrack ?: s.block.backgroundTrack) != null) {
                            WrappedFloatingControlPill(
                                isStoryMode = isStoryDisplay,
                                canPrevious = currentIndex > 0,
                                canNext = currentIndex < s.totalBlocks - 1,
                                currentStep = currentIndex,
                                totalSteps = s.totalBlocks,
                                isPaused = isPaused,
                                isMuted = isMuted,
                                snippetTrack = snippetTrack ?: s.block.backgroundTrack,
                                isSnippetBuffering = isSnippetBuffering,
                                accentColor = animatedAccent,
                                studioDarkChrome = isStoryDisplay,
                                onPrevious = { viewModel.previousBlock() },
                                onTogglePause = { viewModel.togglePause() },
                                onNext = { viewModel.nextBlock() },
                                onToggleMute = { viewModel.toggleMute() },
                                onOpenSnippetTrack = {
                                    val stub = snippetTrack ?: s.block.backgroundTrack
                                    if (stub != null) {
                                        callbacks.onPlayTrack(stub.title.orEmpty(), stub.user?.displayName.orEmpty(), stub)
                                    }
                                },
                                modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showShareDialog) {
        val shareBlockForModal = capturedShareBlock ?: activeBlock
        val posterSummary = remember(year, target, blocks, imageAssets, shareBlockForModal) {
            buildWrappedPosterSummary(
                year = year,
                target = target,
                blocks = blocks,
                imageAssets = imageAssets,
                currentUser = playerViewModel.currentUser,
                activeBlock = shareBlockForModal,
            )
        }
        WrappedShareDialog(
            summary = posterSummary,
            capturedStorySlidePng = capturedShareSlidePng,
            isStorySlideMode = capturedShareWasStory,
            activeBlock = shareBlockForModal,
            imageAssets = imageAssets,
            likedPlaylistUrns = likedPlaylistUrns,
            onDismiss = {
                showShareDialog = false
                capturedShareSlidePng = null
                if (displayMode == WrappedDisplayMode.STORY) viewModel.resumePlayback()
            },
        )
    }
}

@Composable
internal fun WrappedVerticalPhoneStoryStage(
    state: YearlyPlaybackState.Display,
    currentIndex: Int,
    artboardResetKey: Int = 0,
    isStageVisible: Boolean = true,
    year: Int,
    rivBytes: ByteArray?,
    canUseZeroCopyRive: Boolean,
    forceComposeFallback: Boolean,
    onRequestFallback: () -> Unit,
    onFirstFrameReady: () -> Unit = {},
    onRegisterSlideCapture: ((() -> ByteArray?)?) -> Unit = {},
    imageAssets: Map<String, String>,
    likedPlaylistUrns: Set<String>,
    isPaused: Boolean,
    callbacks: WrappedSlideCallbacks,
    contentColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val activeBlock = state.block
    val showNativeRiveHost = rivBytes != null && canUseZeroCopyRive && !forceComposeFallback
    val renderNativeForActiveSlide = showNativeRiveHost && activeBlock is Block.ArtBoard
    val fallbackPalette = slidePaletteFor(activeBlock, currentIndex, MaterialTheme.colorScheme)

    val booleanStates = remember(activeBlock, likedPlaylistUrns) {
        if (activeBlock is Block.ArtBoard) {
            buildMap {
                activeBlock.actions.filterIsInstance<com.alananasss.kittytune.data.yearlyplayback.ArtboardAction.TogglePlaylistLike>()
                    .forEach { action ->
                        put(action.stateBinding, likedPlaylistUrns.contains(action.playlistUrn))
                    }
            }
        } else {
            emptyMap()
        }
    }

    BoxWithConstraints(
        modifier = modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val maxPhoneWidth = (maxWidth - 24.dp).coerceIn(220.dp, 540.dp)
        val maxPhoneHeight = (maxHeight - 8.dp).coerceAtLeast(300.dp)
        val phoneWidthByHeight = maxPhoneHeight * (9f / 16f)
        val frameWidth = minOf(maxPhoneWidth, phoneWidthByHeight)
        val frameHeight = frameWidth * (16f / 9f)
        val phoneShape = RoundedCornerShape(24.dp)

        // Subtle studio radial aura around the vertical Rive phone canvas.
        Box(
            modifier = Modifier
                .width(frameWidth + 96.dp)
                .height(frameHeight + 72.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.24f),
                            accentColor.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        // Authentic 9:16 vertical phone stage centered in the studio desktop canvas.
        Box(
            modifier = Modifier
                .width(frameWidth)
                .height(frameHeight)
                .clip(phoneShape)
                .background(if (renderNativeForActiveSlide) Color(0xFF101116) else fallbackPalette.container)
                .border(
                    BorderStroke(
                        1.25.dp,
                        Brush.verticalGradient(
                            listOf(
                                accentColor.copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.14f),
                            ),
                        ),
                    ),
                    phoneShape,
                ),
        ) {
            if (showNativeRiveHost) {
                ZeroCopyNativeRiveView(
                    rivBytes = checkNotNull(rivBytes),
                    artboardName = activeBlock.artboardId,
                    artboardResetKey = artboardResetKey,
                    isArtboardSlide = activeBlock is Block.ArtBoard,
                    isStageVisible = isStageVisible,
                    textRuns = (activeBlock as? Block.ArtBoard)?.textRuns.orEmpty(),
                    booleanStates = booleanStates,
                    imageAssets = imageAssets,
                    isPaused = isPaused || !isStageVisible || !renderNativeForActiveSlide,
                    onTriggerFired = { triggerName ->
                        val artboard = activeBlock as? Block.ArtBoard ?: return@ZeroCopyNativeRiveView
                        val matched = artboard.actions.firstOrNull {
                            it.trigger == triggerName ||
                                it.trigger.equals(triggerName, ignoreCase = true) ||
                                it.trigger.substringAfterLast('.') == triggerName
                        }
                        if (matched != null) {
                            callbacks.onArtboardAction(matched)
                        }
                    },
                    onFirstFrameReady = onFirstFrameReady,
                    onRegisterSlideCapture = onRegisterSlideCapture,
                    onFallback = onRequestFallback,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Interactive Compose stage when a slide isn't a Rive artboard (SavePlaylist / OpenInsights)
            // or on SOFTWARE_COMPAT / headless / offline fallback without `.riv`.
            if (!renderNativeForActiveSlide && isStageVisible) {
                CompositionLocalProvider(LocalContentColor provides fallbackPalette.onContainer) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(fallbackPalette.container),
                    ) {
                        AnimatedContent(
                            targetState = Triple(currentIndex, artboardResetKey, activeBlock),
                            transitionSpec = {
                                val forward = targetState.first >= initialState.first
                                val dir = if (forward) 1 else -1
                                (slideInHorizontally(tween(340)) { w -> dir * (w / 5) } + fadeIn(tween(260))) togetherWith
                                    (slideOutHorizontally(tween(240)) { w -> -dir * (w / 7) } + fadeOut(tween(180)))
                            },
                            contentKey = { (idx, resetKey, block) -> "${idx}_${resetKey}_${block.artboardId}" },
                            label = "wrappedFallbackSlideStage",
                            modifier = Modifier.fillMaxSize(),
                        ) { (_, _, block) ->
                            WrappedDesktopSlideStage(
                                block = block,
                                year = year,
                                imageAssets = imageAssets,
                                likedPlaylistUrns = likedPlaylistUrns,
                                callbacks = callbacks,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WrappedTopHeaderBar(
    year: Int,
    target: YearlyPlaybackTarget,
    slideTitle: String,
    totalSteps: Int,
    currentStep: Int,
    activeProgress: () -> Float,
    isStoryMode: Boolean,
    onModeChange: (Boolean) -> Unit,
    onSelectStep: (Int) -> Unit,
    onShare: () -> Unit,
    onClose: () -> Unit,
    contentColor: Color,
    accentColor: Color,
    studioDarkChrome: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (isStoryMode && totalSteps > 0) {
            Row(
                modifier = Modifier.fillMaxWidth().height(3.5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(totalSteps) { i ->
                    val fill = when {
                        i < currentStep -> 1f
                        i == currentStep -> activeProgress().coerceIn(0f, 1f)
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(contentColor.copy(alpha = 0.18f))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onSelectStep(i) },
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fill)
                                .clip(CircleShape)
                                .background(if (i == currentStep) accentColor else contentColor.copy(alpha = 0.85f))
                        )
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val showContextChip = maxWidth >= 700.dp
            val showPartnerMarks = maxWidth >= 460.dp
            val actionBg = if (studioDarkChrome) Color(0xFF1A1C26) else scheme.surfaceContainerHigh
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp),
                ) {
                    if (showPartnerMarks) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Image(
                                painter = appPainterResource(R.drawable.ic_logo_soundcloud_light),
                                contentDescription = "SoundCloud",
                                contentScale = ContentScale.Fit,
                                colorFilter = ColorFilter.tint(contentColor),
                                modifier = Modifier.height(14.dp),
                            )
                            Text(
                                text = "×",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = contentColor.copy(alpha = 0.72f),
                            )
                            Image(
                                painter = appPainterResource(R.drawable.ic_kittytune_logo_tight),
                                contentDescription = "KittyTune",
                                contentScale = ContentScale.Fit,
                                colorFilter = ColorFilter.tint(contentColor),
                                modifier = Modifier.height(17.dp),
                            )
                        }
                    }

                    if (showContextChip) {
                        Surface(
                            shape = CircleShape,
                            color = if (studioDarkChrome) Color.White.copy(alpha = 0.10f) else scheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = "$slideTitle · ${year}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor.copy(alpha = 0.86f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            )
                        }
                    } else if (!showPartnerMarks) {
                        Text(
                            text = slideTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WrappedModeSwitcherPill(
                        isStoryMode = isStoryMode,
                        studioDarkChrome = studioDarkChrome,
                        accentColor = accentColor,
                        onModeChange = onModeChange,
                    )

                    Tip(str("recap_share")) {
                        FilledTonalIconButton(
                            onClick = onShare,
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = actionBg,
                                contentColor = contentColor,
                            ),
                            modifier = Modifier.size(38.dp).pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Image(
                                painter = appPainterResource(R.drawable.ic_actions_share_light),
                                contentDescription = str("recap_share"),
                                colorFilter = ColorFilter.tint(contentColor),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Tip(str("btn_close")) {
                        FilledTonalIconButton(
                            onClick = onClose,
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = actionBg,
                                contentColor = contentColor,
                            ),
                            modifier = Modifier.size(38.dp).pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Image(
                                painter = appPainterResource(R.drawable.ic_actions_close_light),
                                contentDescription = str("btn_close"),
                                colorFilter = ColorFilter.tint(contentColor),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedPrepareView(
    year: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .background(Color(0xFF0A0B0F))
            .padding(24.dp),
    ) {
        FilledTonalIconButton(
            onClick = onClose,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = Color(0xFF171822),
                contentColor = Color(0xFFF4F4F7),
            ),
            modifier = Modifier.align(Alignment.TopEnd).size(38.dp).pointerHoverIcon(PointerIcon.Hand),
        ) {
            Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ContainedLoadingIndicator(modifier = Modifier.size(72.dp))
            Text(
                text = str("yearly_playback_loading_title"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = Color(0xFFF4F4F7),
            )
            Text(
                text = "${str("yearly_playback_loading_desc")} ($year)",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFA8AAB8),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun WrappedStatusMessageView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.padding(24.dp)) {
        FilledTonalIconButton(
            onClick = onClose,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.align(Alignment.TopEnd).pointerHoverIcon(PointerIcon.Hand),
        ) {
            Icon(Icons.Rounded.Close, contentDescription = str("btn_close"))
        }

        Column(
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WrappedScallopedBadge(
                spec = WrappedWaveSpec.Cookie12,
                containerColor = scheme.surfaceContainerHigh,
                modifier = Modifier.size(96.dp),
            ) {
                Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(40.dp))
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onAction,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(actionLabel)
            }
        }
    }
}
