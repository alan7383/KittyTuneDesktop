package com.alananasss.kittytune.ui.player.lyrics.accompanist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastRoundToInt
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.absoluteValue
import com.alananasss.kittytune.ui.player.lyrics.revealWhenPlaced
import com.alananasss.kittytune.ui.player.lyrics.returnToLine
import com.alananasss.kittytune.ui.player.lyrics.LyricsScrolling
import com.alananasss.kittytune.ui.player.lyrics.glideToLine
import kotlinx.coroutines.delay

internal data class FocusState(
    val firstIndex: Int,
    val allIndices: List<Int>,
    val activeInterludeIndex: Int?,
    val activeIntro: Boolean
)

/**
 * A comprehensive lyrics view that supports Karaoke and Synced lyrics with advanced rendering.
 *
 * This composable handles:
 * - Scrolling and auto-scrolling to the current line
 * - Rendering karaoke lines with syllable-level timing and animations
 * - Rendering synced lines
 * - Displaying breathing dots during instrumental interludes
 * - Determining active and accompaniment lines
 *
 * @param listState The scroll state for the lazy list.
 * @param lyrics The lyrics data to display.
 * @param currentPosition A lambda returning the current playback position in milliseconds.
 * @param onLineClicked Callback when a line is clicked (seek to position).
 * @param onLinePressed Callback when a line is long-pressed (share/menu).
 * @param modifier The modifier to apply to the layout.
 * @param normalLineTextStyle The style for normal text lines.
 * @param accompanimentLineTextStyle The style for accompaniment/background vocals lines.
 * @param textColor The primary text color.
 * @param breathingDotsDefaults Styling defaults for the breathing dots.
 * @param blendMode The blend mode used for rendering text (e.g., [BlendMode.Plus] for glowing effects).
 * @param useBlurEffect Whether to apply blur effect to non-active lines.
 * @param offset The vertical padding/offset at the start and end of the list.
 * @param showDebugRectangles Debug flag to draw bounding boxes around glyphs.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun KaraokeLyricsView(
    listState: LazyListState,
    lyrics: SyncedLyrics,
    currentPosition: () -> Int,
    onLineClicked: (ISyncedLine) -> Unit,
    onLinePressed: (ISyncedLine) -> Unit,
    modifier: Modifier = Modifier,
    normalLineTextStyle: TextStyle = LocalTextStyle.current.copy(
        fontSize = 34.sp,
        fontWeight = FontWeight.Bold,
        textMotion = TextMotion.Animated,
    ),
    accompanimentLineTextStyle: TextStyle = LocalTextStyle.current.copy(
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        textMotion = TextMotion.Animated,
    ),
    textColor: Color = Color.White,
    breathingDotsDefaults: KaraokeBreathingDotsDefaults = KaraokeBreathingDotsDefaults(),
    phoneticTextStyle: TextStyle = normalLineTextStyle.copy(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
    ),
//    TODO: expose it
//    verticalFadeBrush: Brush = Brush.verticalGradient(
//        0f to Color.White.copy(0f),
//        0.05f to Color.White,
//        0.6f to Color.White,
//        1f to Color.White.copy(0f)
//    ),
    blendMode: BlendMode = BlendMode.Plus,
    useBlurEffect: Boolean = true,
    showTranslation: Boolean = true,
    showPhonetic: Boolean = true,
    offset: Dp = 32.dp,
    /**
     * The first line starts at the top instead of at [offset], and the list only starts moving once the sung line
     * gets that far down. For the side panel: a song began there on a third of the panel left empty (issue #66).
     */
    startsAtTop: Boolean = false,
    keepAliveZone: Dp = 100.dp,
    blurDelta: Float = 3f,
    isScrubbing: Boolean = false,
    showDebugRectangles: Boolean = false,
    userAlignment: com.alananasss.kittytune.data.local.LyricsAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.LEFT,
    contentPosition: com.alananasss.kittytune.data.local.LyricsAlignment = com.alananasss.kittytune.data.local.LyricsAlignment.LEFT,
    motion: KaraokeMotion = KaraokeMotion(),
    translationTextStyle: TextStyle = LocalTextStyle.current,
    lineSpacing: Dp = 0.dp,
    horizontalMargin: Dp = 0.dp,
    activeScale: Float = 1.00f,
    // The top-to-bottom sweep for line-timed lines; ignored for word-timed karaoke lines.
    lineSweepEnabled: Boolean = false,
    // What to draw over long instrumental gaps (dots / circle / note / nothing).
    interludeIndicatorStyle: com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle =
        com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle.DOTS
) {
    com.alananasss.kittytune.core.MovesSmoothly()
    val density = LocalDensity.current
    val stableNormalTextStyle = remember(normalLineTextStyle) { normalLineTextStyle }
    val stableAccompanimentTextStyle =
        remember(accompanimentLineTextStyle) { accompanimentLineTextStyle }
    val stablePhoneticTextStyle = remember(phoneticTextStyle) { phoneticTextStyle }
    val stableOffset = remember(offset) { offset }
    val stableOffsetPx =
        remember(stableOffset) { with(density) { stableOffset.toPx().fastRoundToInt() } }
    val keepAliveZonePx = with(density) { keepAliveZone.toPx() }
    val stableBlendMode = remember(blendMode) { blendMode }

    val textMeasurer = rememberTextMeasurer()
    val layoutCache = remember { mutableStateMapOf<Int, List<SyllableLayout>>() }

    LaunchedEffect(
        lyrics,
        stableNormalTextStyle,
        stableAccompanimentTextStyle,
        stablePhoneticTextStyle
    ) {
        layoutCache.clear()
        // On the UI thread: Skia shares one font collection between everything that lays out text, and it crashed the
        // app when another thread used it at the same time. A few lines a frame, so nothing stutters; a line that
        // shows up before its turn measures itself.
        var sliceStart = System.nanoTime()
        val normalStyle = stableNormalTextStyle.copy(textDirection = TextDirection.Content)
        val accompanimentStyle =
            stableAccompanimentTextStyle.copy(textDirection = TextDirection.Content)
        val phoneticStyle = stablePhoneticTextStyle.copy(textDirection = TextDirection.Content)

        val normalSpaceWidth = textMeasurer.measure(" ", normalStyle).size.width.toFloat()
        val accompanimentSpaceWidth =
            textMeasurer.measure(" ", accompanimentStyle).size.width.toFloat()

        lyrics.lines.forEachIndexed { index, line ->
            if (line is KaraokeLine) {
                val style =
                    if (line is KaraokeLine.AccompanimentKaraokeLine) accompanimentStyle else normalStyle
                val spaceWidth =
                    if (line is KaraokeLine.AccompanimentKaraokeLine) accompanimentSpaceWidth else normalSpaceWidth

                val processedSyllables = if (line.alignment == KaraokeAlignment.End) {
                    line.syllables.dropLastWhile { it.content.isBlank() }
                } else {
                    line.syllables
                }

                val layout = measureSyllablesAndDetermineAnimation(
                    syllables = processedSyllables,
                    textMeasurer = textMeasurer,
                    style = style,
                    phoneticStyle = phoneticStyle,
                    isAccompanimentLine = line is KaraokeLine.AccompanimentKaraokeLine,
                    spaceWidth = spaceWidth
                )

                layoutCache[index] = layout
                if (System.nanoTime() - sliceStart > MEASURE_SLICE_NANOS) {
                    withFrameNanos { }
                    sliceStart = System.nanoTime()
                }
            }
        }
    }

    // The lyrics can stay the same when playback moves to another renderer.
    val latestPosition by rememberUpdatedState(currentPosition)
    val latestScrubbing by rememberUpdatedState(isScrubbing)

    val timeProvider: () -> Int = { latestPosition() }

    val accompanimentToMainMap = remember(lyrics.lines) {
        val map = mutableMapOf<Int, Int>()
        val mainLinesIndices = lyrics.lines.indices.filter { index ->
            val line = lyrics.lines[index]
            line !is KaraokeLine || line !is KaraokeLine.AccompanimentKaraokeLine
        }
        if (mainLinesIndices.isNotEmpty()) {
            lyrics.lines.forEachIndexed { index, line ->
                if (line is KaraokeLine && line is KaraokeLine.AccompanimentKaraokeLine) {
                    // Find the main line that is closest in time (either the one just before or just after)
                    val beforeIdx = mainLinesIndices.findLast { it <= index }
                    val afterIdx = mainLinesIndices.find { it >= index }

                    val anchorIndex = when {
                        beforeIdx != null && afterIdx != null -> {
                            val distBefore =
                                (line.start - lyrics.lines[beforeIdx].start).absoluteValue
                            val distAfter =
                                (lyrics.lines[afterIdx].start - line.start).absoluteValue
                            if (distBefore <= distAfter) beforeIdx else afterIdx
                        }

                        beforeIdx != null -> beforeIdx
                        afterIdx != null -> afterIdx
                        else -> mainLinesIndices.first()
                    }
                    map[index] = anchorIndex
                }
            }
        }
        map
    }
    val effectiveEndTimes = remember(lyrics.lines) {
        IntArray(lyrics.lines.size) { index ->
            val line = lyrics.lines[index]
            var maxEnd = line.end

            if (line is KaraokeLine.MainKaraokeLine) {
                line.accompanimentLines?.forEach { acc ->
                    if (acc.end > maxEnd) maxEnd = acc.end
                }
            }
            maxEnd
        }
    }

    val focusStarts = remember(lyrics.lines, effectiveEndTimes, motion.anticipates) {
        focusStarts(IntArray(lyrics.lines.size) { lyrics.lines[it].start }, effectiveEndTimes, motion.anticipates)
    }

    val firstLine = lyrics.lines.firstOrNull()

    val haveDotsIntro by remember(firstLine) {
        derivedStateOf {
            if (firstLine == null) false
            else (firstLine.start > 5000)
        }
    }

    val lyricsFocusState by remember(lyrics, effectiveEndTimes, focusStarts, accompanimentToMainMap, haveDotsIntro) {
        derivedStateOf {
            val time = latestPosition()
            // The newest line that has started, not the oldest still sounding: a line whose last word (or
            // backing vocal) rings on under the next one held the view on it, so the next line could not
            // start until the previous one was over (issue #66). Both stay lit while they overlap.
            val activeIndex = lyrics.lines.indices.findLast { idx ->
                time >= focusStarts[idx] && time < effectiveEndTimes[idx]
            }

            val first = if (activeIndex != null) {
                activeIndex
            } else {
                val nextIdx = focusStarts.indexOfFirst { it > time }
                if (nextIdx != -1) nextIdx else lyrics.lines.lastIndex
            }

            val base = lyrics.lines.indices.filter { index ->
                time >= focusStarts[index] && time < effectiveEndTimes[index]
            }
            val result = base.toMutableSet()
            base.forEach { index ->
                val line = lyrics.lines.getOrNull(index)
                if (line is KaraokeLine && line is KaraokeLine.AccompanimentKaraokeLine) {
                    accompanimentToMainMap[index]?.let { result.add(it) }
                }
            }

            val activeInterludeIndex = lyrics.lines.indices.find { index ->
                val line = lyrics.lines[index]
                val previousLine = lyrics.lines.getOrNull(index - 1)
                // Closed once the indicator is gone, a second before the vocal, so the row folds away in the quiet
                // instead of under the line that is starting (tester round, item 4).
                previousLine != null && (line.start - previousLine.end > 5000) &&
                    time >= previousLine.end &&
                    time < com.alananasss.kittytune.ui.player.lyrics.GapEnvelope(previousLine.end.toLong(), line.start.toLong()).goneAtMs
            }
            val activeIntro = haveDotsIntro && firstLine != null &&
                time < com.alananasss.kittytune.ui.player.lyrics.GapEnvelope(0L, firstLine.start.toLong()).goneAtMs

            FocusState(first, result.toList().sorted(), activeInterludeIndex, activeIntro)
        }
    }

    val scrollInCode = remember { mutableStateOf(false) }
    val isSnapScroll = remember { mutableStateOf(false) }
    var lastScrollTime by remember { mutableLongStateOf(0L) }
    var lastFocusedIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(lyrics) {
        lastFocusedIndex = -1
        lastScrollTime = 0L
    }

    /** The list is sliding back to the sung line after the reader scrolled away; see [returnToLine]. */
    val isReturning = remember { mutableStateOf(false) }

    // Lines spring into place only while the song moves them. While the reader scrolls, on a jump, and on the
    // way back from a manual scroll, the list moves as one block: springing each line there made the words
    // fly in on the way back (issue #66).
    val isManualScrolling by remember {
        derivedStateOf {
            (listState.isScrollInProgress && !scrollInCode.value) || isSnapScroll.value || latestScrubbing || isReturning.value
        }
    }

    // The blur stays off for as long as the reader is reading by hand, not only while the wheel turns: it
    // came back the moment the scroll stopped, over the very lines just scrolled to (issue #66). It returns
    // after the same grace the other views give before following the song again.
    val isUserScrolling by remember { derivedStateOf { listState.isScrollInProgress && !scrollInCode.value } }
    var isReadingByHand by remember { mutableStateOf(false) }
    LaunchedEffect(isUserScrolling) {
        if (isUserScrolling) {
            isReadingByHand = true
        } else if (isReadingByHand) {
            delay(LyricsScrolling.MANUAL_GRACE_MS)
            // And back to the line being sung, sliding, rather than waiting for the next line to start: on a
            // pause that never happened, and the view stayed where the reader had left it (issue #66). Done
            // before following resumes, so the follow below finds the list already there and does not jump.
            val focus = lyricsFocusState.firstIndex
            if (focus in lyrics.lines.indices) {
                scrollInCode.value = true
                isReturning.value = true
                try {
                    // Track the live active line during return so advancing a line mid-glide
                    // does not settle on a stale line and trigger a second jump before blurring.
                    listState.returnToLine(
                        index = focus,
                        targetIndex = { lyricsFocusState.firstIndex },
                    ) { -followTopPx(listState, stableOffsetPx, keepAliveZonePx) }
                    val settledFocus = lyricsFocusState.firstIndex
                    if (settledFocus in lyrics.lines.indices) {
                        lastFocusedIndex = settledFocus
                    }
                } finally {
                    isReturning.value = false
                    scrollInCode.value = false
                }
            }
            isReadingByHand = false
        }
    }

    LaunchedEffect(
        lyrics,
        stableOffsetPx,
    ) {
        androidx.compose.runtime.snapshotFlow {
            Triple(lyricsFocusState.firstIndex, latestScrubbing, isReadingByHand)
        }.collectLatest { (firstIndex, scrubbing, readingByHand) ->
            // Left alone while the reader is reading by hand: following on every new line pulled the list out
            // from under a scroll in progress (issue #66). The way back is the reader's grace running out above.
            if (readingByHand && !scrubbing) return@collectLatest
            if (firstIndex in lyrics.lines.indices) {
                // The first placement can be asked for before the list has been laid out, when it does not know its own
                // edges yet: the place worked out from them was wrong and the view opened on line one.
                if (lastFocusedIndex < 0) {
                    androidx.compose.runtime.snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
                    withFrameNanos { }
                }
                val now = System.currentTimeMillis()
                val timeDelta = now - lastScrollTime
                // The first placement is a jump, never a glide down from line one: there is no reader
                // following a line yet, and the glide is what drew lines arriving one under another.
                val isFirstPlacement = lastFocusedIndex < 0
                val indexDelta = if (lastFocusedIndex >= 0) kotlin.math.abs(firstIndex - lastFocusedIndex) else 0
                lastFocusedIndex = firstIndex

                val items = listState.layoutInfo.visibleItemsInfo
                val targetItem = items.firstOrNull { it.index == firstIndex }
                val isRapidClick = timeDelta < 280L
                val isLargeJump = indexDelta > 3 || isFirstPlacement
                val shouldSnap = scrubbing || isRapidClick || isLargeJump

                lastScrollTime = now

                try {
                    scrollInCode.value = true
                    if (shouldSnap) {
                        isSnapScroll.value = true
                    }

                    val desiredOffset = followTopPx(listState, stableOffsetPx, keepAliveZonePx)

                    if (targetItem != null && !isLargeJump) {
                        val scrollOffset = targetItem.offset - desiredOffset
                        if (kotlin.math.abs(scrollOffset) > 4) {
                            listState.animateScrollBy(
                                scrollOffset.toFloat(),
                                animationSpec = tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)
                            )
                        }
                    } else if (!isLargeJump && !scrubbing && !isRapidClick) {
                        listState.animateScrollToItem(firstIndex, -desiredOffset)
                    } else {
                        listState.scrollToItem(firstIndex)
                        val refreshed = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstIndex }
                        if (refreshed != null) {
                            val correction = refreshed.offset - desiredOffset
                            if (kotlin.math.abs(correction) > 1) {
                                listState.scrollBy(correction.toFloat())
                            }
                        }
                    }

                    if (shouldSnap) {
                        withFrameNanos { }
                    }
                } catch (_: Exception) {
                } finally {
                    isSnapScroll.value = false
                    scrollInCode.value = false
                }
            }
        }
    }
    LookaheadScope {
        Box(modifier = modifier.clipToBounds()) {
            LazyColumn(
                state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .revealWhenPlaced(listState, lyricsFocusState.firstIndex, contentKey = lyrics.lines.size to lyrics.lines.firstOrNull()?.start)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithCache {
                            onDrawWithContent {
                                drawContent()
                                val height = size.height.coerceAtLeast(1f)
                                val maxTopFadePx = 20.dp.toPx()
                                val topFadePx = if (startsAtTop && listState.firstVisibleItemIndex == 0) {
                                    listState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, maxTopFadePx)
                                } else {
                                    maxTopFadePx
                                }
                                val topFade = (topFadePx / height).coerceIn(0f, 0.49f)
                                val bottomFade = (100.dp.toPx() / height).coerceIn(0f, 0.49f)
                                val brush = if (topFade > 0.001f) {
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        topFade to Color.Black,
                                        1f - bottomFade to Color.Black,
                                        1f to Color.Transparent
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        0f to Color.Black,
                                        1f - bottomFade to Color.Black,
                                        1f to Color.Transparent
                                    )
                                }
                                drawRect(
                                    brush = brush,
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                        .layout { measurable, constraints ->
                            val extraHeightPx = (keepAliveZone * 2).roundToPx()

                            val placeable = measurable.measure(
                                constraints.copy(
                                    maxHeight = constraints.maxHeight + extraHeightPx
                                )
                            )

                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place(0, -(keepAliveZone.roundToPx()))
                            }
                        },
                    contentPadding = PaddingValues(
                        start = horizontalMargin,
                        end = horizontalMargin,
                        top = if (startsAtTop) keepAliveZone + TOP_START_GAP else stableOffset + keepAliveZone,
                        bottom = stableOffset + keepAliveZone,
                    ),
                    verticalArrangement = Arrangement.spacedBy(lineSpacing)
                ) {
                    itemsIndexed(
                        items = lyrics.lines,
                        key = { index, line -> "${line.start}-${line.end}-$index" }
                    ) { index, line ->
                        val isCurrentFocusLine = index in lyricsFocusState.allIndices
                        val isLineRtl =
                            when (line) {
                                is KaraokeLine -> {
                                    remember(line.syllables) { line.syllables.any { it.content.isRtl() } }
                                }

                                else -> false
                            }
                        val isLineCenterAligned = when (line) {
                            is KaraokeLine -> {
                                remember(line.alignment) { line.alignment == KaraokeAlignment.Unspecified }
                            }
                            is SyncedLine -> {
                                remember(userAlignment) { userAlignment == com.alananasss.kittytune.data.local.LyricsAlignment.CENTER }
                            }
                            else -> false
                        }
                        val isLineRightAligned = when (line) {
                            is KaraokeLine -> {
                                remember(line.alignment) { line.alignment == KaraokeAlignment.End }
                            }
                            is SyncedLine -> {
                                remember(userAlignment) { userAlignment == com.alananasss.kittytune.data.local.LyricsAlignment.RIGHT }
                            }
                            else -> false
                        }
                        val isVisualCenterAligned = isLineCenterAligned
                        val isVisualRightAligned = remember(isLineRightAligned, isVisualCenterAligned, isLineRtl) {
                            if (isVisualCenterAligned) false
                            else if (isLineRightAligned) !isLineRtl
                            else isLineRtl
                        }

                        val distanceWeightState = remember(useBlurEffect, lyricsFocusState) {
                            derivedStateOf {
                                val start = lyricsFocusState.allIndices.firstOrNull() ?: lyricsFocusState.firstIndex
                                val end = lyricsFocusState.allIndices.lastOrNull() ?: lyricsFocusState.firstIndex
                                // A line already sung goes one step further back than one still to come.
                                maxOf(0, if (index < start) start - index + 1 else 0, index - end)
                            }
                        }

                        // Each line follows a little later than the one nearer the sung line, so the move reads
                        // as a wave. It used to take most of a second to settle, which made the whole view feel
                        // a beat behind the song (issue #66).
                        val dynamicStiffness by remember(distanceWeightState.value) {
                            derivedStateOf {
                                (LINE_STIFFNESS - distanceWeightState.value * LINE_STIFFNESS_STEP).coerceAtLeast(LINE_STIFFNESS_MIN) * motion.springSpeed
                            }
                        }

                        // And the lines still to come set off one after another, down the page.
                        val cascadeMs by remember(lyricsFocusState, motion.cascade) {
                            derivedStateOf {
                                val below = index - lyricsFocusState.firstIndex
                                if (below <= 0) 0L
                                else (below * CASCADE_STEP_MS * motion.cascade).toLong().coerceAtMost((CASCADE_MAX_MS * motion.cascade).toLong())
                            }
                        }
                        val isPassed = motion.hidesPassed && !isReadingByHand && index < lyricsFocusState.firstIndex && !isCurrentFocusLine

                        val itemHorizontalAlignment = when {
                            isVisualCenterAligned -> Alignment.CenterHorizontally
                            isVisualRightAligned -> Alignment.End
                            else -> Alignment.Start
                        }
                        val rowContentAlignment = when (contentPosition) {
                            com.alananasss.kittytune.data.local.LyricsAlignment.CENTER -> Alignment.Center
                            com.alananasss.kittytune.data.local.LyricsAlignment.RIGHT -> Alignment.CenterEnd
                            com.alananasss.kittytune.data.local.LyricsAlignment.LEFT -> Alignment.CenterStart
                        }
                        val rowContentMaxWidth = if (contentPosition == com.alananasss.kittytune.data.local.LyricsAlignment.LEFT) {
                            androidx.compose.ui.unit.Dp.Unspecified
                        } else {
                            760.dp
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .springPlacement(
                                    this@LookaheadScope,
                                    "${line.start}-${line.end}-$index",
                                    isManualScrolling,
                                    stiffness = dynamicStiffness,
                                    delayMs = cascadeMs,
                                ),
                            horizontalAlignment = itemHorizontalAlignment
                        ) {
                            val animDuration = 600

                            val previousLine = lyrics.lines.getOrNull(index - 1)

                            val showDotsInterlude = lyricsFocusState.activeInterludeIndex == index
                            val showDotsIntro = lyricsFocusState.activeIntro && index == 0

                            AnimatedVisibility(showDotsInterlude || showDotsIntro) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .align(rowContentAlignment)
                                            .then(
                                                if (rowContentMaxWidth != androidx.compose.ui.unit.Dp.Unspecified) {
                                                    Modifier.widthIn(max = rowContentMaxWidth)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .fillMaxWidth()
                                    ) {
                                        when (interludeIndicatorStyle) {
                                            com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle.OFF -> Unit
                                            com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle.DOTS -> KaraokeBreathingDots(
                                                alignment = when (val line = previousLine ?: firstLine) {
                                                    is KaraokeLine -> line.alignment
                                                    is SyncedLine -> when {
                                                        isVisualCenterAligned -> KaraokeAlignment.Unspecified
                                                        isVisualRightAligned -> KaraokeAlignment.End
                                                        line.content.isRtl() -> KaraokeAlignment.End
                                                        else -> KaraokeAlignment.Start
                                                    }
                                                    else -> KaraokeAlignment.Start
                                                },
                                                startTimeMs = previousLine?.end ?: 0,
                                                endTimeMs = if (showDotsIntro) firstLine!!.start else line.start,
                                                currentTimeProvider = timeProvider,
                                                defaults = breathingDotsDefaults,
                                                modifier = Modifier.padding(vertical = 12.dp)
                                            )
                                            // The circle and note indicators take the dots' place over the gap.
                                            else -> com.alananasss.kittytune.ui.player.lyrics.InstrumentalGapIndicator(
                                                kind = if (interludeIndicatorStyle == com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle.CIRCLE)
                                                    com.alananasss.kittytune.ui.player.lyrics.InstrumentalIndicatorStyleKind.CIRCLE
                                                else com.alananasss.kittytune.ui.player.lyrics.InstrumentalIndicatorStyleKind.NOTE,
                                                startMs = (previousLine?.end ?: 0).toLong(),
                                                endMs = (if (showDotsIntro) firstLine!!.start else line.start).toLong(),
                                                positionProvider = { timeProvider().toLong() },
                                                accentColor = textColor,
                                                contentColor = textColor.copy(alpha = textColor.alpha * 0.45f),
                                                modifier = if (interludeIndicatorStyle == com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle.NOTE_WAVE) {
                                                    Modifier.align(itemHorizontalAlignment + Alignment.Top)
                                                } else {
                                                    Modifier.padding(vertical = 12.dp)
                                                }
                                            )
                                        }
                                    }
                                }
                            }


                            val blurRadiusState = animateFloatAsState(
                                targetValue = (
                                        if (!useBlurEffect || isReadingByHand) 0f
                                        else if (distanceWeightState.value > 0) {
                                            distanceWeightState.value * blurDelta * motion.blurStrength
                                        } else 0f),
                                animationSpec = tween(
                                    durationMillis = if (isReadingByHand) 250 else 600,
                                    easing = FastOutSlowInEasing,
                                ),
                            )

                            when (line) {
                                is KaraokeLine -> {
                                    if (line is KaraokeLine.MainKaraokeLine) {
                                        // A line-timed line drawn as syllables (all of them light when the line starts,
                                        // e.g. one with its backing vocals split off under it) sweeps like a plain line.
                                        val instantLine = remember(line) { line.isInstantlyLit() }
                                        val karaokeSweepSpec = if (lineSweepEnabled && instantLine) KaraokeSweepSpec(
                                            brightColor = textColor,
                                            dimColor = textColor.copy(alpha = textColor.alpha * 0.45f),
                                            progress = {
                                                val start = line.start.toFloat()
                                                val end = line.end.toFloat().coerceAtLeast(start + 1f)
                                                ((timeProvider() - start) / (end - start)).coerceIn(0f, 1f)
                                            }
                                        ) else null
                                        // Only the line being sung reads the clock here.
                                        val currentKaraokeSweep = if (karaokeSweepSpec != null && isCurrentFocusLine) {
                                            val now = timeProvider()
                                            now >= line.start && now < line.end
                                        } else false
                                        // The line as a whole dims at rest, and its unsung words dim again inside it:
                                        // together they left the next lines fainter than their own translation. So
                                        // the words give up their share while the line rests.
                                        val unsungAlpha = animateFloatAsState(
                                            if (isCurrentFocusLine) UNSUNG_ALPHA else UNSUNG_ALPHA_AT_REST,
                                            tween(400),
                                            label = "unsung",
                                        )
                                        LyricsLineItem(
                                            isFocused = isCurrentFocusLine,
                                            isRightAligned = isVisualRightAligned,
                                            isCenterAligned = isVisualCenterAligned,
                                            onLineClicked = { onLineClicked(line) },
                                            onLinePressed = { onLinePressed(line) },
                                            blurRadius = { blurRadiusState.value },
                                            blendMode = stableBlendMode,
                                            activeScale = activeScale,
                                            contentAlignment = rowContentAlignment,
                                            contentMaxWidth = rowContentMaxWidth,
                                            inactiveAlpha = motion.restingOpacity,
                                            bounce = if (instantLine && motion.bouncesPlainLines) motion.bounce else 0f,
                                            isHidden = isPassed,
                                        ) {
                                            KaraokeLineText(
                                                motion = motion,
                                                unsungAlpha = { unsungAlpha.value },
                                                translationTextStyle = translationTextStyle,
                                                line = line,
                                                currentTimeProvider = timeProvider,
                                                normalLineTextStyle = stableNormalTextStyle,
                                                accompanimentLineTextStyle = stableAccompanimentTextStyle,
                                                phoneticTextStyle = stablePhoneticTextStyle,
                                                activeColor = textColor,
                                                blendMode = stableBlendMode,
                                                showDebugRectangles = showDebugRectangles,
                                                showTranslation = showTranslation,
                                                showPhonetic = showPhonetic,
                                                precalculatedLayouts = layoutCache[index],
                                                activeScale = activeScale,
                                                sweep = if (currentKaraokeSweep) karaokeSweepSpec else null
                                            )
                                        }
                                    }
                                }

                                is SyncedLine -> {
                                    val isLineRtl = remember(line.content) { line.content.isRtl() }
                                    // The current plain line sweeps top-to-bottom when the Sweep animation is chosen.
                                    val sweepSpec = if (lineSweepEnabled) KaraokeSweepSpec(
                                        brightColor = textColor,
                                        dimColor = textColor.copy(alpha = textColor.alpha * 0.45f),
                                        progress = {
                                            val start = line.start.toFloat()
                                            val end = line.end.toFloat().coerceAtLeast(start + 1f)
                                            ((timeProvider() - start) / (end - start)).coerceIn(0f, 1f)
                                        }
                                    ) else null
                                    val currentSweep = if (sweepSpec != null) {
                                        val now = timeProvider()
                                        now >= line.start && now < line.end
                                    } else false
                                    LyricsLineItem(
                                        isFocused = isCurrentFocusLine,
                                        isRightAligned = isVisualRightAligned,
                                        isCenterAligned = isVisualCenterAligned,
                                        onLineClicked = { onLineClicked(line) },
                                        onLinePressed = { onLinePressed(line) },
                                        blurRadius = { blurRadiusState.value },
                                        blendMode = stableBlendMode,
                                        activeScale = activeScale,
                                        contentAlignment = rowContentAlignment,
                                        contentMaxWidth = rowContentMaxWidth,
                                        inactiveAlpha = motion.restingOpacity,
                                        bounce = if (motion.bouncesPlainLines) motion.bounce else 0f,
                                        isHidden = isPassed,
                                    ) {
                                        SyncedLineText(
                                            glow = motion.glow,
                                            translationTextStyle = translationTextStyle,
                                            line = line,
                                            isLineRtl = isLineRtl,
                                            isRightAligned = isVisualRightAligned,
                                            isCenterAligned = isVisualCenterAligned,
                                            textStyle = stableNormalTextStyle.copy(lineHeight = 1.2.em),
                                            textColor = textColor,
                                            showTranslation = showTranslation,
                                            activeScale = activeScale,
                                            sweep = if (currentSweep) sweepSpec else null,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item("BottomSpacing") {
                        Spacer(
                            modifier = Modifier.fillMaxWidth().height(2000.dp)
                        )
                    }
                }
            }
        }
    }

/** Room above the first line when the lyrics start at the top; the fade at the top edge needs a little. */
private val TOP_START_GAP = 12.dp

/** How stiffly the sung line springs into place; the lines around it are a little softer. */
// Whether every syllable of the line lights the moment the line starts: a line-timed line converted to
// syllables, as opposed to a word-timed line whose syllables are staggered across its duration.
private fun KaraokeLine.isInstantlyLit(): Boolean =
    syllables.isNotEmpty() && syllables.all { it.start == start && it.end - it.start <= 1 }

private const val LINE_STIFFNESS = 300f

private const val UNSUNG_ALPHA = 0.3f
private const val UNSUNG_ALPHA_AT_REST = 0.8f

private const val LINE_STIFFNESS_STEP = 18f
private const val LINE_STIFFNESS_MIN = 190f

/** What each line below the sung one waits before it moves, and the most any of them waits. */
private const val CASCADE_STEP_MS = 22f
private const val CASCADE_MAX_MS = 150f

/**
 * Where the sung line's top settles, as a [androidx.compose.foundation.lazy.LazyListItemInfo.offset]: the same
 * for the follow and for the way back after a manual scroll, so one never undoes the other.
 */
private fun followTopPx(listState: LazyListState, stableOffsetPx: Int, keepAliveZonePx: Float): Int =
    (listState.layoutInfo.viewportStartOffset + stableOffsetPx + keepAliveZonePx).toInt()

/** How long the lines are measured for in each frame, which at 240 Hz has 4 ms for everything. */
private const val MEASURE_SLICE_NANOS = 2_000_000L
