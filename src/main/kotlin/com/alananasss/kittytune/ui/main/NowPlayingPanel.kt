@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.alananasss.kittytune.ui.main

import androidx.compose.material3.ButtonDefaults

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import com.alananasss.kittytune.ui.player.lyrics.lyricUnderline
import com.alananasss.kittytune.core.str
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.player.PlayerViewModel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.ui.graphics.Color
import com.alananasss.kittytune.ui.common.pressScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * Right panel — the "Now Playing" column from the reference: big artwork,
 * title/artist and context, with tabs for queue and synced lyrics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingPanel(
    playerViewModel: PlayerViewModel,
    tab: NowPlayingTab,
    onTabChange: (NowPlayingTab) -> Unit,
    onClose: () -> Unit,
    onOpenFullLyrics: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val vm = playerViewModel
    // The panel going away under the pointer sends no Exit; without this the side buttons stay bound to it.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { PanelHistory.pointerInside = false } }
    val track = vm.uiCurrentTrack
    if (track == null && tab != NowPlayingTab.DEVICES) return

    Surface(
        modifier = modifier,
        shape = PanelShape,
        color = com.alananasss.kittytune.ui.theme.panelColor(),
    ) {
        Column(Modifier.fillMaxSize()) {

            val hiddenTabs = rememberHiddenPanelTabs()
            // Falls back to the full row rather than drawing a panel with no way out of itself.
            val tabs = remember(hiddenTabs) {
                NowPlayingTab.entries.filter { it.prefKey !in hiddenTabs }.ifEmpty { NowPlayingTab.entries }
            }
            // The tab we were on can be hidden from the menu below while we are looking at it.
            var previousTabs by remember { mutableStateOf<List<NowPlayingTab>?>(null) }
            LaunchedEffect(tabs) {
                val prev = previousTabs
                previousTabs = tabs
                if (prev != null && prev != tabs && tab !in tabs) {
                    onTabChange(tabs.first())
                }
            }

            // Header: context name + close. Which tabs show is chosen in Appearance > Customize buttons; the gear
            // that also opened that menu here sat right next to the close button (issue #66).
            // The context reads as a link (same hover underline + hand cursor as ArtistLinkText)
            // and routes back to its playlist / artist / tag via navigateToContext.
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val context = vm.uiCurrentContext
                if (tab != NowPlayingTab.DEVICES && context != null && vm.canNavigateToContext()) {
                    val contextInteraction = remember(context.navigationId) { MutableInteractionSource() }
                    val contextHovered by contextInteraction.collectIsHoveredAsState()
                    // Same fix as the lyrics (issue #33): TextDecoration.Underline is drawn
                    // per font run, so Cyrillic / Arabic / CJK falling back to a system
                    // face comes out as a mismatched dashed rule. One hand-drawn rect
                    // per laid-out line via lyricUnderline.
                    var contextLayout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                    val contextStyle = MaterialTheme.typography.titleSmall
                    Text(
                        text = context.displayText,
                        style = contextStyle,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { contextLayout = it },
                        modifier = Modifier.weight(1f)
                            .hoverable(contextInteraction)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(interactionSource = contextInteraction, indication = null) { vm.navigateToContext() }
                            .lyricUnderline(
                                layout = { contextLayout },
                                visible = contextHovered,
                                fontSizeSp = contextStyle.fontSize.value,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                    )
                } else {
                    Text(
                        text = if (tab == NowPlayingTab.DEVICES) panelTabLabel(tab)
                            else context?.displayText ?: track?.title.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                IconButton(shapes = IconButtonDefaults.shapes(), onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            PanelTabRow(tabs = tabs, selected = tab, onTabChange = onTabChange)

            // The pages slide in from the side of the tab they come from, like pages of one strip, instead of
            // swapping in a single frame while only the tab buttons moved (issue #66).
            androidx.compose.animation.AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val forward = tabs.indexOf(targetState) > tabs.indexOf(initialState)
                    val direction = if (forward) 1 else -1
                    (androidx.compose.animation.slideInHorizontally(PAGE_SLIDE) { width -> direction * width / 5 } +
                        fadeIn(tween(PAGE_FADE_MS, delayMillis = PAGE_FADE_MS / 3))) togetherWith
                        (androidx.compose.animation.slideOutHorizontally(PAGE_SLIDE) { width -> -direction * width / 5 } +
                            fadeOut(tween(PAGE_FADE_MS * 2 / 3)))
                },
                modifier = Modifier.fillMaxSize(),
                label = "panelPage",
            ) { page ->
                when (page) {
                    NowPlayingTab.QUEUE -> QueueList(vm)
                    NowPlayingTab.LYRICS -> LyricsPreview(vm, onOpenFullLyrics)
                    NowPlayingTab.EFFECTS -> com.alananasss.kittytune.ui.player.EffectsPanel(vm)
                    NowPlayingTab.DEVICES -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
                        com.alananasss.kittytune.ui.profile.ConnectPanel(
                            onSelectOutputDevice = { vm.changeOutputDevice(it) },
                        )
                    }
                    else -> TrackInfoTab(vm)
                }
            }
        }
    }
}



/**
 * The panel's lyrics tab: a header, and the words underneath (issue #33).
 *
 * ## Why the gear is here too
 *
 * "You can also add the scale + focus mode for lyrics."
 *
 * Both have existed for two releases — [com.alananasss.kittytune.data.local.LyricsDisplayStyle] — and both were
 * unreachable from the one place a desktop listener actually reads along. The full screen has a gear and the full
 * player has a gear; the panel, which is the view that is open all the time, had a fullscreen button and nothing
 * else, so the only route to "scale" or "focus" was the settings page. Asking for a feature that shipped is what
 * a feature with no control in sight looks like from outside.
 *
 * It opens the same dialog as the other two, with `isFullScreen = false`, so it edits the panel's own copy of
 * those settings rather than the full screen's — they are deliberately separate: a 16 sp line in a side panel and
 * a 42 sp headline do not want the same treatment.
 */
@Composable
private fun LyricsPreview(vm: PlayerViewModel, onOpenFullLyrics: () -> Unit) {
    var showQuickSettings by remember { mutableStateOf(false) }

    if (showQuickSettings) {
        com.alananasss.kittytune.ui.player.lyrics.QuickLyricsSettingsDialog(
            viewModel = vm,
            isFullScreen = false,
            isSidebar = true,
            onDismiss = { showQuickSettings = false },
        )
    }

    // The tab already says "Lyrics". Use the header for the current source and the panel's round action buttons.
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val source = vm.currentLyricsSource?.let {
                com.alananasss.kittytune.data.lyrics.providers.PreferredLyricsProvider.fromName(it)?.displayName ?: it
            }
            val nowShowingText = source?.let {
                com.alananasss.kittytune.ui.player.lyrics.formatNowShowingWithSyncMode(
                    str("lyrics_search_now_showing", it),
                    com.alananasss.kittytune.ui.player.lyrics.localizedLyricsSyncLabel(vm.lyricsLines, vm.rawPlainLyrics),
                )
            }.orEmpty()
            Text(
                text = nowShowingText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            PanelToolButton(Icons.Rounded.Search, str("lyrics_manual_search"), onClick = { vm.isSearchingLyrics = true })
            Spacer(Modifier.width(6.dp))
            // The same three as the full screen, in the same order and with the same icons.
            PanelToolButton(Icons.Rounded.Tune, str("pref_lyrics_title"), onClick = { showQuickSettings = true })
            Spacer(Modifier.width(6.dp))
            PanelToolButton(Icons.Rounded.OpenInFull, str("btn_fullscreen"), onClick = onOpenFullLyrics)
        }

        PanelLyrics(vm, Modifier.fillMaxSize())
    }
}


/** A small round action of the panel's own: tonal, with its name in a tooltip. One shape for all of them. */
@Composable
internal fun PanelToolButton(icon: ImageVector, label: String, onClick: () -> Unit, isActive: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Tip(label, instant = true) {
        androidx.compose.material3.FilledTonalIconButton(
            onClick = onClick,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (isActive) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                contentColor = if (isActive) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
            ),
            modifier = Modifier.size(PANEL_TOOL_SIZE),
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
        }
    }
}

internal val PANEL_TOOL_SIZE = 34.dp

private val PAGE_SLIDE = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(
    dampingRatio = 0.9f,
    stiffness = 420f,
)
private const val PAGE_FADE_MS = 240

/**
 * The tab row: one button per tab, drawn like the sidebar's destinations. The open tab has a filled icon on a
 * tonal pill with its name beside it; the others are outlined icons, named by a tooltip when the pointer rests
 * on them (issue #66). Material's tab row had them all in one style with an underline, and its tooltips
 * did not show.
 */
@Composable
private fun PanelTabRow(
    tabs: List<NowPlayingTab>,
    selected: NowPlayingTab,
    onTabChange: (NowPlayingTab) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val isSelected = tab == selected
            val label = panelTabLabel(tab)
            // The row's share moves on a spring, so the open tab grows and the others give way instead of snapping.
            val share by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (isSelected) TAB_SELECTED_WEIGHT else 1f,
                animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f),
                label = "panelTabShare",
            )
            Box(
                modifier = Modifier.weight(share),
                contentAlignment = Alignment.Center,
            ) {
                Tip(label, enabled = !isSelected) {
                    PanelTabButton(tab, label, isSelected, onClick = { onTabChange(tab) })
                }
            }
        }
    }
}

@Composable
private fun PanelTabButton(tab: NowPlayingTab, label: String, isSelected: Boolean, onClick: () -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val hoveredContainer = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isHovered && !isSelected,
        selectedColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        unselectedColor = Color.Transparent,
        animationSpec = tween(TAB_ANIM_MS),
        label = "panelTabHover",
    )
    val container = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isSelected,
        selectedColor = MaterialTheme.colorScheme.secondaryContainer,
        unselectedColor = hoveredContainer,
        animationSpec = tween(TAB_ANIM_MS),
        label = "panelTabContainer",
    )
    val content = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isSelected,
        selectedColor = MaterialTheme.colorScheme.onSecondaryContainer,
        unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(TAB_ANIM_MS),
        label = "panelTabContent",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(TAB_HEIGHT)
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(container)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = label }
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crossfade(isSelected, animationSpec = tween(TAB_ANIM_MS), label = "panelTabIcon") { filled ->
            Icon(panelTabIcon(tab, filled), contentDescription = null, tint = content, modifier = Modifier.size(TAB_ICON_SIZE))
        }
        AnimatedVisibility(
            visible = isSelected,
            enter = fadeIn(tween(TAB_ANIM_MS)) + expandHorizontally(tween(TAB_ANIM_MS)),
            exit = fadeOut(tween(TAB_ANIM_MS / 2)) + shrinkHorizontally(tween(TAB_ANIM_MS)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(TAB_ICON_GAP))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The filled drawing for the open tab, the outlined one for the rest. */
private fun panelTabIcon(tab: NowPlayingTab, filled: Boolean): ImageVector = when (tab) {
    NowPlayingTab.DEVICES -> if (filled) Icons.Filled.Devices else Icons.Outlined.Devices
    NowPlayingTab.TRACK -> if (filled) Icons.Filled.Info else Icons.Outlined.Info
    NowPlayingTab.QUEUE -> if (filled) Icons.AutoMirrored.Filled.QueueMusic else Icons.AutoMirrored.Outlined.QueueMusic
    NowPlayingTab.LYRICS -> if (filled) Icons.Filled.Lyrics else Icons.Outlined.Lyrics
    NowPlayingTab.EFFECTS -> if (filled) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
}

@Composable
private fun panelTabLabel(tab: NowPlayingTab): String = when (tab) {
    NowPlayingTab.DEVICES -> str("connect_devices")
    NowPlayingTab.TRACK -> str("detail_track_title")
    NowPlayingTab.QUEUE -> str("player_queue")
    NowPlayingTab.LYRICS -> str("player_lyrics")
    NowPlayingTab.EFFECTS -> str("player_effects")
}

/** Reactive read of which panel tabs are hidden; recomposes on pref changes. */
@Composable
private fun rememberHiddenPanelTabs(): Set<String> {
    val prefsSnapshot by com.alananasss.kittytune.core.Prefs.flow.collectAsState()
    return remember(prefsSnapshot) {
        com.alananasss.kittytune.data.local.PlayerPreferences().getHiddenPanelTabs()
    }
}

private val TAB_ICON_SIZE = 20.dp
private val TAB_ICON_GAP = 8.dp
private val TAB_HEIGHT = 40.dp
private const val TAB_ANIM_MS = 220

/** How much more of the row the open tab takes, for its name. */
private const val TAB_SELECTED_WEIGHT = 2.6f
