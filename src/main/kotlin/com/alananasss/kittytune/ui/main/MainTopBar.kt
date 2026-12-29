package com.alananasss.kittytune.ui.main

import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import com.alananasss.kittytune.ui.common.escapeDismisses
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material3.ButtonDefaults

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.savedstate.read
import com.alananasss.kittytune.ui.modifiers.squish
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.ui.home.HomeViewModel
import com.alananasss.kittytune.ui.player.PlayerViewModel

import com.alananasss.kittytune.ui.common.Tip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember

/**
 * Top bar of the content panel: back/forward navigation, centered search field
 * (embedded Home search, same as the Android app), right panel toggle arrow on the right.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainTopBar(
    navController: NavController,
    homeViewModel: HomeViewModel,
    playerViewModel: PlayerViewModel,
    historyNavigator: HistoryNavigator? = null,
    isRightPanelOpen: Boolean = false,
    onToggleRightPanel: () -> Unit = {},
) {
    val vm = homeViewModel
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        val barWidth = maxWidth
        val showGraphicEq = barWidth >= 420.dp
        val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // --- Left: Navigation (Back, Forward) ---
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val canGoBack = historyNavigator?.canGoBack ?: (navController.previousBackStackEntry != null)
                val backInteractionSource = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    enabled = canGoBack,
                    interactionSource = backInteractionSource,
                    onClick = {
                        if (historyNavigator != null) {
                            historyNavigator.back()
                        } else {
                            navController.popBackStack()
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = str("btn_back"))
                }

                Spacer(Modifier.width(8.dp))

                val canGoForward = historyNavigator?.canGoForward ?: false
                val forwardInteractionSource = remember { MutableInteractionSource() }
                FilledTonalIconButton(
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    enabled = canGoForward,
                    interactionSource = forwardInteractionSource,
                    onClick = {
                        historyNavigator?.forward()
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
                }
            }

            // --- Center: Search field + GraphicEq ---
            // Having weight(1f) ensures this section only consumes the available space
            // between the left navigation buttons and the right toggle button.
            // It will NEVER push the right toggle button off-screen.
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                com.alananasss.kittytune.ui.common.AppSearchField(
                    query = vm.searchQuery,
                    onQueryChange = {
                        vm.onSearchQueryChanged(it)
                        if (it.isNotBlank()) {
                            vm.isSearching = true
                            if (currentRoute != "home") {
                                navController.navigate("home") {
                                    launchSingleTop = true
                                }
                            }
                        }
                    },
                    placeholder = str("search_hint"),
                    // Enter takes what the arrow keys are on, and settles the words otherwise.
                    onSearch = {
                        val suggester = vm.suggester
                        val hit = suggester.hits.getOrNull(suggester.selected)
                        val proposal = suggester.proposals.getOrNull(suggester.selected - suggester.hits.size)
                        when {
                            hit != null -> com.alananasss.kittytune.ui.home.openLibraryHit(hit, vm, playerViewModel)
                            proposal != null -> vm.runRecentSearch(proposal)
                            else -> suggester.close()
                        }
                        focusManager.clearFocus()
                    },
                    onEscape = {
                        vm.clearSearch()
                        vm.isSearching = false
                        focusManager.clearFocus()
                    },
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(min = 90.dp, max = 480.dp)
                        .onPreviewKeyEvent { event ->
                            val step = when (event.key) {
                                androidx.compose.ui.input.key.Key.DirectionDown -> 1
                                androidx.compose.ui.input.key.Key.DirectionUp -> -1
                                else -> 0
                            }
                            step != 0 && event.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && vm.suggester.move(step)
                        }
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                vm.isSearching = true
                                if (currentRoute != "home") {
                                    navController.navigate("home") {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        },
                )

                if (showGraphicEq) {
                    Spacer(Modifier.width(8.dp))
                    RecognitionButton(navController, playerViewModel, isPageOpen = currentRoute == "recognition")
                }
            }

            // --- Right: Toggle right panel ---
            // Permanent icon on the right panel when open to collapse it, and when closed to open it (issue #33).
            // Pinned at the right end of the outer Row, guaranteed visible and clickable regardless of window size.
            Tip(if (isRightPanelOpen) str("panel_collapse") else str("panel_expand")) {
                FilledTonalIconButton(
                    shapes = IconButtonDefaults.shapes(),
                    colors = cornerButtonColors(isActive = isRightPanelOpen),
                    onClick = onToggleRightPanel
                ) {
                    RightPanelToggleIcon(isOpen = isRightPanelOpen)
                }
            }
        }
    }
}

/** The top bar's round buttons: quiet, or in the accent's container while what they open is open. */
@Composable
private fun cornerButtonColors(isActive: Boolean): androidx.compose.material3.IconButtonColors {
    val scheme = MaterialTheme.colorScheme
    val container = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isActive,
        selectedColor = scheme.primaryContainer,
        unselectedColor = scheme.surfaceVariant.copy(alpha = 0.6f),
        label = "cornerContainer",
    )
    val content = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isActive,
        selectedColor = scheme.onPrimaryContainer,
        unselectedColor = scheme.onSurfaceVariant,
        label = "cornerContent",
    )
    return IconButtonDefaults.filledTonalIconButtonColors(containerColor = container, contentColor = content)
}

/**
 * Custom sidebar toggle icon matching the user interface specifications (issue #33).
 * Draws a panel layout icon with an integrated collapse/expand indicator.
 */
@Composable
fun RightPanelToggleIcon(
    isOpen: Boolean,
    modifier: Modifier = Modifier.size(19.dp),
    tint: androidx.compose.ui.graphics.Color = androidx.compose.material3.LocalContentColor.current
) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val strokeWidth = 1.65.dp.toPx()
        val cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx())
        val padding = 1.5.dp.toPx()
        val rectLeft = padding
        val rectTop = padding
        val rectRight = size.width - padding
        val rectBottom = size.height - padding
        val rectWidth = rectRight - rectLeft
        val rectHeight = rectBottom - rectTop

        // Outer rounded rectangle
        drawRoundRect(
            color = tint,
            topLeft = androidx.compose.ui.geometry.Offset(rectLeft, rectTop),
            size = androidx.compose.ui.geometry.Size(rectWidth, rectHeight),
            cornerRadius = cornerRadius,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth)
        )

        // Vertical divider separating the main area from the right panel (at ~62% width)
        val dividerX = rectLeft + rectWidth * 0.62f
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(dividerX, rectTop),
            end = androidx.compose.ui.geometry.Offset(dividerX, rectBottom),
            strokeWidth = strokeWidth
        )

        // Chevron inside the right panel partition
        val panelCenterX = dividerX + (rectRight - dividerX) * 0.5f
        val centerY = rectTop + rectHeight * 0.5f
        val arrowHalfH = 2.8.dp.toPx()
        val arrowW = 2.0.dp.toPx()

        val path = androidx.compose.ui.graphics.Path()
        if (isOpen) {
            // Arrow pointing right > (collapse towards edge)
            path.moveTo(panelCenterX - arrowW * 0.5f, centerY - arrowHalfH)
            path.lineTo(panelCenterX + arrowW * 0.5f, centerY)
            path.lineTo(panelCenterX - arrowW * 0.5f, centerY + arrowHalfH)
        } else {
            // Arrow pointing left < (expand into view)
            path.moveTo(panelCenterX + arrowW * 0.5f, centerY - arrowHalfH)
            path.lineTo(panelCenterX - arrowW * 0.5f, centerY)
            path.lineTo(panelCenterX + arrowW * 0.5f, centerY + arrowHalfH)
        }

        drawPath(
            path = path,
            color = tint,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = strokeWidth * 0.9f,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round
            )
        )
    }
}

/**
 * The recognition button and what it opens (tester's list, 57): a window that grows out from under the button instead
 * of a page taking the whole centre, and shrinks back into it. A second press of the button, a click anywhere else or
 * Escape closes it. A result, the history or anything else that leads somewhere closes it on the way. The full page
 * is still there from the side menu.
 */
@Composable
private fun RecognitionButton(navController: NavController, playerViewModel: PlayerViewModel, isPageOpen: Boolean) {
    val shown = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val overButton by interaction.collectIsHoveredAsState()
    val close = { shown.targetState = false }
    Box {
        FilledTonalIconButton(
            shapes = IconButtonDefaults.shapes(),
            // In the accent for as long as what it opens is open.
            colors = cornerButtonColors(isActive = shown.targetState || isPageOpen),
            interactionSource = interaction,
            onClick = {
                when {
                    isPageOpen -> navController.popBackStack()
                    else -> shown.targetState = !shown.targetState
                }
            },
            modifier = Modifier.hoverable(interaction),
        ) {
            Icon(
                androidx.compose.material.icons.Icons.Rounded.GraphicEq,
                contentDescription = str("pref_bottom_menu_fab_recognition")
            )
        }
        if (shown.currentState || shown.targetState) {
            val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
            androidx.compose.ui.window.Popup(
                popupPositionProvider = remember(gap) { BelowAnchor(gap) },
                // A press on the button itself is the button's to answer, or it would close and open again at once.
                onDismissRequest = { if (!overButton) close() },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
                onKeyEvent = { event ->
                    if (event.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && event.key == androidx.compose.ui.input.key.Key.Escape) { close(); true } else false
                },
            ) {
                val origin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                androidx.compose.animation.AnimatedVisibility(
                    visibleState = shown,
                    enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)) +
                        androidx.compose.animation.scaleIn(
                            androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 420f),
                            initialScale = 0.6f,
                            transformOrigin = origin,
                        ),
                    exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150)) +
                        androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(180), targetScale = 0.6f, transformOrigin = origin),
                ) {
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(32.dp),
                        shadowElevation = 16.dp,
                        modifier = Modifier.size(width = 400.dp, height = 560.dp),
                    ) {
                        com.alananasss.kittytune.ui.recognition.RecognitionScreen(
                            popup = true,
                            onBackClick = close,
                            playerViewModel = playerViewModel,
                            onNavigate = { dest ->
                                close()
                                navController.navigate(dest)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Places a popup centred under its anchor, [gap] pixels below it, kept inside the window. */
private class BelowAnchor(private val gap: Int) : androidx.compose.ui.window.PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: androidx.compose.ui.unit.IntRect,
        windowSize: androidx.compose.ui.unit.IntSize,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        popupContentSize: androidx.compose.ui.unit.IntSize,
    ): androidx.compose.ui.unit.IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        return androidx.compose.ui.unit.IntOffset(x, anchorBounds.bottom + gap)
    }
}
