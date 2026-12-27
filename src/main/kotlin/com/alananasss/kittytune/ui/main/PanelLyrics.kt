@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import com.alananasss.kittytune.ui.player.lyrics.lyricHoverHighlight
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import com.alananasss.kittytune.data.playbackKey
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.lyrics.FollowActiveLine
import com.alananasss.kittytune.ui.player.lyrics.lyricsSwitchTransitionSpec
import com.alananasss.kittytune.ui.player.lyrics.rememberFocusLine
import com.alananasss.kittytune.ui.player.lyrics.rememberSettledLyricsSnapshot
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.LyricSinger
import com.alananasss.kittytune.ui.player.lyrics.LyricLineStyling
import com.alananasss.kittytune.ui.player.lyrics.LyricLineText
import com.alananasss.kittytune.ui.player.lyrics.rememberSmoothPosition
import com.alananasss.kittytune.ui.player.lyrics.FollowPlainLyrics
import com.alananasss.kittytune.ui.player.lyrics.revealWhenPlaced
import com.alananasss.kittytune.ui.player.lyrics.stopAtLastLine
import com.alananasss.kittytune.ui.player.lyrics.lyricsWheel
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import com.alananasss.kittytune.ui.player.lyrics.effectiveDuetSinger
import com.alananasss.kittytune.ui.player.lyrics.hasDuetSecondSinger
import kotlinx.coroutines.isActive

/**
 * The lyrics as the right-hand panel shows them (issue #33).
 *
 * The panel's copy used to be a plain list that never moved: every line already sung was
 * highlighted rather than only the current one, nothing scrolled, and text with no timings sat
 * still. Anybody who preferred the panel to the full screen had to follow along by hand.
 *
 * It now behaves like the full screen — same follow rule, same auto-scroll for untimed text, same
 * hand-back on a wheel or a drag — at panel size. Used both by the panel's own Lyrics tab and by
 * the lyrics half of the info tab, so the two cannot drift apart.
 */
@Composable
fun PanelLyrics(
    vm: PlayerViewModel,
    modifier: Modifier = Modifier,
    /** How much room the words get around themselves. See [PanelLyricsStyle]. */
    style: PanelLyricsStyle = PanelLyricsStyle.Panel,
) {
    val snapshot = rememberSettledLyricsSnapshot(
        trackKey = vm.uiCurrentTrack?.playbackKey()?.toString(),
        lines = vm.lyricsLines.toList(),
        plainText = vm.rawPlainLyrics,
        isLoading = vm.isLyricsLoading,
        revision = vm.lyricsRevision,
    )
    val isFullScreen = style.isFullScreen
    val isSidebar = !style.isFullScreen
    val effectiveFontSize = vm.fontSizeFor(isFullScreen, isSidebar)
    val modeSpacing = vm.lineSpacingFor(isFullScreen, isSidebar)
    val effectiveSpacingOverride = when {
        modeSpacing > 0f -> modeSpacing.dp
        style.lineSpacing > 0.dp -> style.lineSpacing
        else -> null
    }
    val textColor = MaterialTheme.colorScheme.onSurface
    AnimatedContent(
        targetState = snapshot,
        transitionSpec = { lyricsSwitchTransitionSpec() },
        contentKey = { "${it.trackKey}_${it.hasContent}_${it.isLoading}_${it.revision}" },
        label = "panelLyricsSwitch",
        modifier = modifier,
    ) { snap ->
        when {
            snap.lines.isNotEmpty() -> {
                com.alananasss.kittytune.ui.player.lyrics.LyricsEnhanced(
                    viewModel = vm,
                    modifier = Modifier.fillMaxSize(),
                    textColorOverride = textColor,
                    fontSizeOverride = effectiveFontSize,
                    lineSpacingOverride = effectiveSpacingOverride,
                    isFullScreen = isFullScreen,
                    isSidebar = isSidebar,
                    linesOverride = snap.lines,
                    plainTextOverride = snap.plainText,
                    trackKeyOverride = snap.trackKey,
                )
            }
            !snap.plainText.isNullOrBlank() -> PanelPlainLyrics(vm, Modifier.fillMaxSize(), style, snap.plainText)
            snap.isLoading -> com.alananasss.kittytune.ui.player.lyrics.LyricsSearchingIndicator(
                fontFamily = com.alananasss.kittytune.ui.theme.rememberLyricsFontFamily(vm.lyricsFontFor(isFullScreen, isSidebar)),
                modifier = Modifier.fillMaxSize(),
                large = style.isFullScreen,
            )
            else -> Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                Text(
                    text = str("lyrics_no_data"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.Button(
                    onClick = { vm.isSearchingLyrics = true },
                    shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = str("lyrics_manual_search"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelSyncedLyrics(
    vm: PlayerViewModel,
    lines: List<LyricLine>,
    modifier: Modifier,
    style: PanelLyricsStyle,
) {
    com.alananasss.kittytune.core.MovesSmoothly()
    // Starts on the line being sung, so the first frame is not the top of the song (issue #33, round 5).
    val listState = key(vm.uiCurrentTrack?.id) {
        rememberLazyListState(
            initialFirstVisibleItemIndex = LyricsUtils.activeLineIndex(lines, vm.uiCurrentPosition + vm.lyricsOffset).coerceAtLeast(0)
        )
    }
    // Interpolated between the player's four-per-second reports, so the word fill in the panel is as
    // smooth as it is on the full screen instead of stepping (issue #33). The State is read inside
    // the line's draw phase and in the derived active index — never here, where reading it would
    // recompose the whole panel at the frame rate.
    val smoothPosition = rememberSmoothPosition(
        positionMs = { vm.uiCurrentPosition },
        isPlaying = vm.uiIsPlaying,
        speed = vm.effectsState.speed,
    )
    // Derived rather than read straight from the position, so the lines recompose when the line
    // changes and not on every progress tick. From the same smooth position the fill draws with: off the
    // raw position, reported every 250 ms, a line lit up to a quarter of a second late, by which time the
    // fill was already past its first short words and they appeared fully white at once.
    val activeIndex by remember {
        derivedStateOf { LyricsUtils.activeLineIndex(vm.lyricsLines, (smoothPosition.value + vm.lyricsOffset).toLong()) }
    }
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        // Both callers give this a bounded height, but a caller inside a scrolling column would hand it
        // `Dp.Infinity` — and an infinite anchor becomes `Int.MAX_VALUE` scroll offset and an infinite
        // padding, neither of which fails in a way anyone could diagnose from the symptom.
        val viewportHeight = if (maxHeight.isSpecified && maxHeight.value.isFinite()) maxHeight else 320.dp
        val viewportPx = with(density) { viewportHeight.toPx() }

        // The active line settles about a third of the way down, and it gets there by *scrolling* to that
        // spot rather than by padding a third of the panel away.
        //
        // It used to be padding: a third of the panel's height above the first line and half of it below the
        // last. On a full screen that reads as breathing room; in a panel it was most of the panel, so a song
        // opened on a large empty rectangle with the lyrics below it, and ended on the same rectangle upside
        // down. Anchoring with a scroll offset costs nothing when there is content above the line, and when
        // there is not, the first line simply sits at the top where it belongs (issue #33).
        // The inset counts towards the anchor rather than adding to it. A list applies its scroll offset
        // inside its content padding, so asking for 30% on top of a 36% inset put the current line at two
        // thirds of the way down the screen — "quand on zoome, les lyrics se retrouvent en bas" (issue #33).
        val effectiveStyle = if (viewportHeight < 360.dp && !style.isFullScreen) {
            PanelLyricsStyle.Compact.copy(
                startPadding = style.startPadding,
                endPadding = style.endPadding
            )
        } else {
            style
        }

        val anchorPx =
            (viewportPx * (effectiveStyle.anchorFraction - effectiveStyle.topInsetFraction).coerceAtLeast(0f)).toInt()

        val readingByHand = FollowActiveLine(listState, activeIndex, anchorPx, contentKey = lines.size to lines.firstOrNull()?.startTime)
        val focusIndex = rememberFocusLine(listState, activeIndex, readingByHand)

        val isDuetActive = vm.isDuetActiveForTrack(vm.uiCurrentTrack, isFullScreen = effectiveStyle.isFullScreen, isSidebar = !effectiveStyle.isFullScreen)
        val hasDuetLayout by remember(lines, isDuetActive) {
            derivedStateOf { isDuetActive && hasDuetSecondSinger(lines) }
        }

        LazyColumn(
            Modifier.fillMaxSize().revealWhenPlaced(listState, activeIndex, contentKey = lines.size to lines.firstOrNull()?.startTime).stopAtLastLine(listState),
            state = listState,
            contentPadding = PaddingValues(
                start = effectiveStyle.startPadding,
                end = effectiveStyle.endPadding,
                top = viewportHeight * effectiveStyle.topInsetFraction,
                bottom = viewportHeight * effectiveStyle.tailFraction,
            ),
        ) {
            items(lines.size) { index ->
                val line = lines[index]
                PanelLyricLine(
                    vm = vm,
                    line = line,
                    style = effectiveStyle,
                    hasDuetLayout = hasDuetLayout,
                    // Negative for lines already sung. Before the first line starts there is no current
                    // line, and treating every line as "far away" would shrink the whole panel — so the
                    // distance is zero for all of them until the song reaches the words.
                    distance = if (focusIndex < 0) 0 else index - focusIndex,
                    isSung = index == activeIndex,
                    isReadingByHand = readingByHand,
                    positionMs = { smoothPosition.value + vm.lyricsOffset },
                    // Shared with the full screen, which had its own copy of this and got it
                    // differently wrong — see [LyricsUtils.seekTargetFor] for what the clamp does
                    // with a duration that is not known yet and with a line past the end.
                    onClick = {
                        LyricsUtils.seekTargetFor(
                            line = line,
                            lyricsOffsetMs = vm.lyricsOffsetAtLyricTime(line.startTime),
                            durationMs = vm.uiDuration,
                        )?.let(vm::seekTo)
                    },
                )
            }
        }
    }
}

/**
 * One line, drawn with the shared treatment and the shared renderer.
 *
 * Nothing about the look is decided here any more. The panel used to have its own reading of every setting —
 * it grew the current line where the full screen shrank the others, it never blurred under "focus", and it
 * ignored word-by-word entirely — so the same three switches produced different results depending on which
 * view you happened to be looking at (issue #33). Typography and spacing are still the panel's own, because
 * a side panel is not a full screen; the treatment and the words are not.
 */
@Composable
private fun PanelLyricLine(
    vm: PlayerViewModel,
    line: LyricLine,
    style: PanelLyricsStyle,
    hasDuetLayout: Boolean,
    distance: Int,
    isSung: Boolean,
    isReadingByHand: Boolean,
    positionMs: () -> Float,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isActive = isSung
    val displayStyle = if (style.isFullScreen) vm.lyricsFullScreenDisplayStyle else vm.lyricsDisplayStyle

    val treatment = LyricLineStyling.treatmentFor(
        style = displayStyle,
        distance = distance,
        // Softer than the full screen's: this text is a third of the size, and the radius that reads as
        // depth behind a headline turns a panel line into a smudge.
        focusBlur = if (style.isFullScreen) 3.dp else 1.dp,
        // Off while reading by hand, so the lines scrolled to can be read; see the full screen's copy.
        blurEnabled = !isReadingByHand &&
            if (style.isFullScreen) vm.lyricsFullScreenLineBlurEnabled else vm.lyricsSidebarLineBlurEnabled,
    )

    val scale by animateFloatAsState(treatment.scale, tween(260), label = "panelLyricScale")
    val alpha by animateFloatAsState(treatment.alpha, tween(260), label = "panelLyricAlpha")
    val blur by animateDpAsState(treatment.blur, tween(260), label = "panelLyricBlur")

    // The same weights the lyrics screen uses. "En plein écran ça doit être aussi des lignes comme dans le
    // lyricsscreen" — and the pair is half of what makes a line read as a line: ExtraBold against Bold is a
    // difference you feel without being able to name, where Bold against SemiBold at this size reads as one
    // heavy block with a heavier bit in it (issue #33).
    val isCompact = style.anchorFraction == 0.50f && !style.isFullScreen
    val lyricsFontFamily = com.alananasss.kittytune.ui.theme.rememberLyricsFontFamily(
        vm.lyricsFontFor(isFullScreen = style.isFullScreen, isSidebar = !style.isFullScreen)
    )
    val panelSize = vm.fontSizeFor(isFullScreen = style.isFullScreen, isSidebar = !style.isFullScreen).sp
    val base = (if (isCompact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium).copy(
        fontFamily = lyricsFontFamily,
        fontSize = panelSize,
        lineHeight = panelSize * 1.35f,
    )
    val activeStyle = base.copy(fontWeight = FontWeight.ExtraBold, lineHeight = base.fontSize * 1.35f)
    // The same weight as the sung line: switching weight as a line came up shifted its words, and could re-wrap it.
    val inactiveStyle = base.copy(fontWeight = FontWeight.ExtraBold, lineHeight = base.fontSize * 1.35f)

    // The reader's own alignment, which this view used to ignore: "ça doit prendre en compte les paramètres
    // lyrics, si on met centré ça met centré" (issue #33). The full screen honoured it and the panel did not,
    // which is the same class of bug as every other one where these two disagreed.
    val defaultTextAlign = alignmentOf(vm, style)

    val lineSinger = line.effectiveDuetSinger(hasDuetLayout)
    val textAlign = when (lineSinger) {
        LyricSinger.SINGER_1 -> TextAlign.Start
        LyricSinger.SINGER_2 -> TextAlign.End
        LyricSinger.BOTH -> TextAlign.Center
        else -> defaultTextAlign
    }
    val duetPadding = if (style.isFullScreen) 100.dp else 40.dp
    // Glides to a singer's side when the voices arrive after the words are already up.
    val placement = com.alananasss.kittytune.ui.player.lyrics.animateLinePlacement(
        textAlign = textAlign,
        start = if (lineSinger == LyricSinger.SINGER_2) duetPadding else 0.dp,
        end = if (lineSinger == LyricSinger.SINGER_1) duetPadding else 0.dp,
    )

    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()

    Column(
        horizontalAlignment = placement.alignment,
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(interaction)
            // No ripple: across a full-screen line of 34 sp type it is the "gros truc en surbrillance moche"
            // (issue #33). The hover shows as a soft box instead, as in the karaoke view.
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .lyricHoverHighlight(isHovered, scheme.onSurface.copy(alpha = 0.07f))
            .padding(vertical = style.lineSpacing)
            .padding(start = placement.start, end = placement.end)
            .graphicsLayer {
                // Scaled about whichever edge the text is aligned to, so a shrinking line does not drift away
                // from its own margin. Centred text scales about its centre, which is what the lyrics screen
                // does for every alignment because its own text is always centred in its column.
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(
                    pivotFractionX = placement.pivotX,
                    pivotFractionY = 0.5f,
                )
            }
            .alpha(alpha)
            // Only when there is something to blur: the modifier forces the line into its own layer,
            // which is not worth paying for at 0.dp.
            .then(if (blur > 0.dp) Modifier.blur(blur) else Modifier)
    ) {
        // Backing vocals on a smaller line under the words, as in the karaoke view, instead of in brackets inside
        // them (issue #66).
        val isFS = style.isFullScreen
        val isSB = !style.isFullScreen
        val splitBacking = vm.splitBackingVocalsFor(isFS, isSB)
        val wordSyncEnabled = vm.wordSyncEnabledFor(isFS, isSB)
        val appleEffectEnabled = vm.appleMusicEffectEnabledFor(isFS, isSB)
        val (mainLine, backingLine) = remember(line, splitBacking) {
            if (splitBacking || line.words.any { it.isBackground }) {
                com.alananasss.kittytune.ui.player.lyrics.separateBackingVocals(line)
            } else line to null
        }
        LyricLineText(
            line = mainLine,
            isActive = isActive,
            positionMs = positionMs,
            wordSync = wordSyncEnabled,
            fillEffect = appleEffectEnabled,
            activeStyle = activeStyle,
            inactiveStyle = inactiveStyle,
            activeColor = scheme.onSurface,
            inactiveColor = scheme.onSurfaceVariant,
            unsungColor = scheme.onSurfaceVariant.copy(alpha = 0.5f),
            textAlign = textAlign,
            // As wide as its words, so the column can slide it to a singer's side.
            fillWidth = false,
        )
        if (backingLine?.words?.isNotEmpty() == true) {
            com.alananasss.kittytune.ui.player.lyrics.accompanist.TimedBackingVocalText(
                line = line,
                currentTimeProvider = { positionMs().toInt() },
                textStyle = inactiveStyle.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = inactiveStyle.fontSize * BACKING_SCALE,
                    lineHeight = inactiveStyle.lineHeight * BACKING_SCALE,
                ),
                activeColor = scheme.onSurface,
                textAlign = textAlign,
            )
        } else if (backingLine != null) {
          // Slides out under the line while it is sung and folds away after, as in the karaoke view, rather than
          // standing under every line all the time.
          androidx.compose.animation.AnimatedVisibility(
            visible = isActive,
            enter = androidx.compose.animation.fadeIn(tween(BACKING_ANIM_MS)) +
                androidx.compose.animation.expandVertically(tween(BACKING_ANIM_MS), expandFrom = Alignment.Top) +
                androidx.compose.animation.slideInVertically(tween(BACKING_ANIM_MS)) { -it / 3 },
            exit = androidx.compose.animation.fadeOut(tween(BACKING_ANIM_MS)) +
                androidx.compose.animation.shrinkVertically(tween(BACKING_ANIM_MS), shrinkTowards = Alignment.Top),
          ) {
            val backingStyle = { style: androidx.compose.ui.text.TextStyle ->
                // Lighter than the words they back, as they were before the main lines took one weight.
                style.copy(fontWeight = FontWeight.Bold, fontSize = style.fontSize * BACKING_SCALE, lineHeight = style.lineHeight * BACKING_SCALE)
            }
            LyricLineText(
                line = backingLine,
                isActive = isActive,
                positionMs = positionMs,
                wordSync = wordSyncEnabled,
                fillEffect = appleEffectEnabled,
                activeStyle = backingStyle(inactiveStyle),
                inactiveStyle = backingStyle(inactiveStyle),
                activeColor = scheme.onSurface.copy(alpha = 0.8f),
                inactiveColor = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                unsungColor = scheme.onSurfaceVariant.copy(alpha = 0.4f),
                textAlign = textAlign,
            )
          }
        }
        // Gated on the switches, which it was not: a fetched translation stayed in the line, so turning the
        // setting *off* left it on screen until the track changed. "Quand on active la traduction,
        // romanization il faut que ça se fasse direct en updatant l'écran avec anim" — direct in both
        // directions, and animated in both (issue #33).
        val secondary = when {
            vm.translationEnabledFor(isFS, isSB) -> (line.translation?.takeUnless { com.alananasss.kittytune.ui.player.lyrics.LyricsUtils.isDuplicateTranslation(line.text, it) }) ?: line.romanization
            vm.romanizationEnabledFor(isFS, isSB) -> line.romanization
            else -> null
        }
        // Held past its own disappearance, so the line does not lose its words a frame before it loses the
        // height they were sitting in.
        var lastShown by remember { mutableStateOf("") }
        if (!secondary.isNullOrBlank()) lastShown = secondary
        androidx.compose.animation.AnimatedVisibility(
            visible = !secondary.isNullOrBlank(),
            enter = androidx.compose.animation.fadeIn(tween(SECONDARY_FADE_MS)) +
                androidx.compose.animation.expandVertically(tween(SECONDARY_FADE_MS)),
            exit = androidx.compose.animation.fadeOut(tween(SECONDARY_FADE_MS)) +
                androidx.compose.animation.shrinkVertically(tween(SECONDARY_FADE_MS)),
        ) {
            Text(
                text = lastShown,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Text with no timings.
 *
 * There is nothing to follow, so where it sits is worked out from the playback position instead — see
 * [FollowPlainLyrics], which is also what the full screen uses, so the two cannot disagree about what
 * a given speed means.
 */
@Composable
private fun PanelPlainLyrics(
    vm: PlayerViewModel,
    modifier: Modifier,
    style: PanelLyricsStyle,
    plainTextOverride: String? = vm.rawPlainLyrics,
) {
    val rawText = plainTextOverride.orEmpty()
    val hideSectionTags = vm.hidePlainSectionTags
    val text = remember(rawText, hideSectionTags) {
        LyricsUtils.formatPlainLyricsForDisplay(rawText, hideSectionTags)
    }
    val lines = remember(text) { text.split("\n") }
    val listState = key(vm.uiCurrentTrack?.id) { rememberLazyListState() }
    val scope = rememberCoroutineScope()

    // Wheel and drag always win: the reader is following the words, and having the view creep out
    // from under them would be worse than no auto-scroll at all.
    var lastUserScrollMs by remember { mutableStateOf(0L) }

    FollowPlainLyrics(
        listState = listState,
        enabled = vm.isPlainAutoScrollEnabled,
        speed = vm.effectivePlainAutoScrollSpeed,
        lineCount = lines.size,
        positionMs = { vm.uiCurrentPosition },
        isPlaying = { vm.uiIsPlaying },
        playbackSpeed = { vm.effectsState.speed },
        lastManualScrollMs = { lastUserScrollMs },
    )

    val lyricsFontFamily = com.alananasss.kittytune.ui.theme.rememberLyricsFontFamily(
        vm.lyricsFontFor(isFullScreen = style.isFullScreen, isSidebar = !style.isFullScreen)
    )
    val panelSize = vm.fontSizeFor(isFullScreen = style.isFullScreen, isSidebar = !style.isFullScreen).sp
    val plainStyle = MaterialTheme.typography.titleMedium.copy(
        fontFamily = lyricsFontFamily,
        fontSize = panelSize,
        lineHeight = panelSize * 1.35f,
    )

    BoxWithConstraints(modifier) {
        val viewportHeight = if (maxHeight.isSpecified && maxHeight.value.isFinite()) maxHeight else 320.dp

        LazyColumn(
            Modifier
                .fillMaxSize()
                .revealWhenPlaced(listState, activeIndex = -1, contentKey = text)
                .lyricsWheel(
                    listState = listState,
                    scope = scope,
                    lines = { vm.lyricsWheelLines },
                    onManualScroll = { lastUserScrollMs = System.currentTimeMillis() },
                ),
            state = listState,
            contentPadding = PaddingValues(
                start = style.startPadding,
                end = style.endPadding,
                top = viewportHeight * style.topInsetFraction,
                bottom = viewportHeight * style.tailFraction,
            ),
        ) {
            items(lines) { line ->
                if (line.isBlank()) {
                    Spacer(Modifier.height(style.lineSpacing * 2))
                } else {
                    Text(
                        text = line,
                        style = plainStyle,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = alignmentOf(vm, style),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = style.lineSpacing),
                    )
                    com.alananasss.kittytune.ui.player.lyrics.PlainLineTranslation(
                        vm, line, style.isFullScreen, !style.isFullScreen, panelSize.value, lyricsFontFamily, alignmentOf(vm, style),
                        Modifier.fillMaxWidth().padding(bottom = style.lineSpacing),
                    )
                }
            }
        }
    }
}

/** The reader's chosen alignment, in the one place both halves of this file read it from. */
@Composable
private fun alignmentOf(vm: PlayerViewModel, style: PanelLyricsStyle): TextAlign {
    val align = if (style.isFullScreen) vm.lyricsFullScreenAlignment else vm.lyricsSidebarAlignment
    return when (align) {
        com.alananasss.kittytune.data.local.LyricsAlignment.LEFT -> TextAlign.Start
        com.alananasss.kittytune.data.local.LyricsAlignment.CENTER -> TextAlign.Center
        com.alananasss.kittytune.data.local.LyricsAlignment.RIGHT -> TextAlign.End
    }
}

/** Long enough to read as the line growing a second half, short enough not to lag behind the switch. */
private const val SECONDARY_FADE_MS = 220

/**
 * The room the words get around themselves, which is the whole of what differs between reading them in a
 * side panel and reading them on a full screen (issue #33).
 *
 * A bundle rather than four parameters, because they only ever change together: every one of them is a
 * consequence of how big the type is, and a caller that got three of the four right would look worse than one
 * that took the wrong preset entirely.
 *
 * @param startPadding inset for the text's leading edge.
 * @param endPadding inset for its trailing edge. Deliberately larger than [startPadding] on the full screen:
 *   the list runs to the window edge so the scrollbar can sit against it — "met la barre de slide tout à
 *   droite" — which means the text needs room not to run underneath it.
 * @param topInsetFraction where the first line sits before the song has reached the words, as a fraction of
 *   the viewport. A list with nothing to scroll to sits at its top inset, so this is what puts the opening
 *   line in the middle of the page rather than against the ceiling.
 * @param tailFraction how much room the closing lines get to rise into.
 * @param anchorFraction how far down the current line settles once the song is following. Measured from the
 *   top of the viewport, and [topInsetFraction] counts towards it: a list's scroll offset is applied inside
 *   the content padding, so an inset of 0.36 and an anchor of 0.30 put the line at 0.66 rather than 0.30 —
 *   which is what sent the current line to the bottom of the screen as soon as the type got large enough for
 *   the inset to matter (issue #33).
 * @param lineSpacing air between one line and the next. Part of the preset rather than a setting: it is a
 *   consequence of how big the type is, and the type is what the reader actually adjusts.
 * @param isFullScreen whether this is rendered in full-window lyrics mode.
 */
data class PanelLyricsStyle(
    val startPadding: Dp,
    val endPadding: Dp,
    val topInsetFraction: Float,
    val tailFraction: Float,
    val anchorFraction: Float,
    val lineSpacing: Dp,
    val isFullScreen: Boolean = false,
) {
    companion object {
        /**
         * A side panel, where the height is what is in shortest supply.
         *
         * A third of a panel of air above the first line reads as most of the panel being empty, which is why
         * the inset here is a token one and the anchoring does the work instead.
         */
        val Panel = PanelLyricsStyle(
            startPadding = 16.dp,
            endPadding = 16.dp,
            topInsetFraction = 0.03f,
            tailFraction = 0.58f,
            anchorFraction = 0.42f,
            lineSpacing = 6.dp,
            isFullScreen = false,
        )

        /**
         * Compact style for constrained height / zoomed-out side panel:
         * Centers the active line in the exact middle (0.50f anchor) and balances
         * insets and spacing so 5 lines are visible: 2 above, 1 active in middle, 2 below.
         */
        val Compact = PanelLyricsStyle(
            startPadding = 16.dp,
            endPadding = 16.dp,
            topInsetFraction = 0.03f,
            tailFraction = 0.50f,
            anchorFraction = 0.50f,
            lineSpacing = 4.dp,
            isFullScreen = false,
        )

        /** A full screen, where the same air is the point of the thing. */
        val FullScreen = PanelLyricsStyle(
            startPadding = 24.dp,
            endPadding = 48.dp,
            // Starts at the top like the side panel and settles in the middle once the song has got that far,
            // instead of an empty third of the screen above the first line.
            topInsetFraction = 0.03f,
            tailFraction = 0.55f,
            anchorFraction = 0.42f,
            // Overwritten by the caller, which scales it to whatever size the reader has chosen.
            lineSpacing = 14.dp,
            isFullScreen = true,
        )
    }
}

/** How large a backing-vocal line is drawn against the line it is sung under. */
private const val BACKING_SCALE = 0.72f

/** How long a backing line takes to slide out and fold away. */
private const val BACKING_ANIM_MS = 420
