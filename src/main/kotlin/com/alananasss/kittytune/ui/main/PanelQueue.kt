package com.alananasss.kittytune.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.alananasss.kittytune.ui.player.queuePastIndices
import androidx.compose.foundation.onClick
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.domain.Track
import com.alananasss.kittytune.ui.common.ArtistLinkText
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.player.AnchorCurrentQueueItem
import com.alananasss.kittytune.ui.player.AutoplayStation
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.queueItemKeys
import com.alananasss.kittytune.utils.formatQueueDuration
import com.alananasss.kittytune.utils.makeTimeString
import com.alananasss.kittytune.ui.common.PlayingBars
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn as LazyColumn

/**
 * The queue, as the panel shows it (issue #33).
 *
 * The played section changes the rows shown in the panel while keeping the playback queue intact
 * for Previous and shuffle. Expanded rows are full size and collapsed rows can stay visible in
 * compact form when the listener enables that preference.
 *
 * The rows are quiet until pointed at: the track playing sits in a tinted card with moving bars on its
 * cover, the others are bare and show their length. Hovering a row lights it and swaps the length for the
 * remove and drag controls, so a long queue is not a column of crosses and handles.
 */
internal sealed interface QueueListItem {
    data class PastHeader(val count: Int, val isExpanded: Boolean) : QueueListItem
    data class UpNextHeader(val count: Int) : QueueListItem
    data class AutoplayHeader(val hasSongs: Boolean) : QueueListItem
    data class TrackItem(val queueIndex: Int, val track: Track, val isCompact: Boolean) : QueueListItem
}

/** Beyond this many heard tracks, they collapse under an arrow so the queue stays tidy (issue #33). */
private const val PAST_COLLAPSE_THRESHOLD = 3

/** [autoplayFrom] is where the songs autoplay added begin, or null when autoplay has no say in this queue. */
internal fun panelQueueItems(
    queue: List<Track>,
    currentIndex: Int,
    pastIndices: Set<Int>,
    pastExpanded: Boolean,
    keepPlayedTracksVisible: Boolean,
    autoplayFrom: Int? = null,
): List<QueueListItem> = buildList {
    val firstPast = pastIndices.minOrNull()
    val pickedEnd = autoplayFrom ?: queue.size
    val upNextCount = (pickedEnd - currentIndex - 1).coerceAtLeast(0)
    for (index in queue.indices) {
        if (index == firstPast) add(QueueListItem.PastHeader(pastIndices.size, pastExpanded))
        if (currentIndex >= 0 && index == currentIndex + 1 && upNextCount > 0) {
            add(QueueListItem.UpNextHeader(upNextCount))
        }
        if (index == autoplayFrom) add(QueueListItem.AutoplayHeader(hasSongs = true))
        val isPast = index in pastIndices
        if (!isPast || pastExpanded || keepPlayedTracksVisible) {
            add(QueueListItem.TrackItem(index, queue[index], isCompact = isPast && !pastExpanded))
        }
    }
    if (autoplayFrom == queue.size && queue.isNotEmpty()) add(QueueListItem.AutoplayHeader(hasSongs = false))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QueueList(vm: PlayerViewModel) {
    val listState = rememberLazyListState()
    val prefs = remember { PlayerPreferences() }
    val keepPlayedTracksVisible by remember(prefs) { prefs.keepPlayedTracksVisibleFlow() }
        .collectAsState(initial = prefs.getKeepPlayedTracksVisible())
    val queue = vm.uiQueueState
    val currentIndex = vm.uiCurrentQueueIndex
    val keys = remember(queue) { queueItemKeys(queue) }

    val played = vm.playedTrackIds
    val preserveUpcoming = vm.isQueuePreserveUpcomingEnabled
    val pastIndices = remember(queue, currentIndex, played, preserveUpcoming) {
        queuePastIndices(queue, currentIndex, played, preserveUpcoming).toSet()
    }

    var pastExpandedByUser by remember { mutableStateOf<Boolean?>(null) }
    val isPastExpanded = pastExpandedByUser ?: (!keepPlayedTracksVisible && pastIndices.size <= PAST_COLLAPSE_THRESHOLD)

    val upNextCount = (queue.size - currentIndex - 1).coerceAtLeast(0)

    LaunchedEffect(vm) { vm.refreshAutoplaySetting() }
    val suggested = vm.autoplaySongIds
    val showsAutoplay = vm.showsAutoplaySection
    val autoplayFrom = remember(queue, currentIndex, suggested, showsAutoplay) {
        if (showsAutoplay) AutoplayStation.endOfPicked(queue, currentIndex, suggested) else null
    }

    val listItems = remember(queue, currentIndex, pastIndices, isPastExpanded, keepPlayedTracksVisible, autoplayFrom) {
        panelQueueItems(queue, currentIndex, pastIndices, isPastExpanded, keepPlayedTracksVisible, autoplayFrom)
    }

    val reorderableState = rememberReorderableLazyListState(
        lazyListState = listState,
        // Resolved through the keys rather than the raw lazy-list indices so reordering stays robust
        // even when a header is present or past rows are collapsed.
        onMove = { from, to ->
            val fromIndex = keys.indexOf(from.key)
            val toIndex = keys.indexOf(to.key)
            if (fromIndex >= 0 && toIndex >= 0) vm.moveQueueItem(fromIndex, toIndex)
        }
    )

    val currentKey = keys.getOrNull(currentIndex)
    val targetTrackIndex = (currentIndex - 1).coerceAtLeast(0)
    val targetListIndex = listItems.indexOfFirst {
        it is QueueListItem.TrackItem && it.queueIndex == targetTrackIndex
    }.coerceAtLeast(0)

    AnchorCurrentQueueItem(
        listState = listState,
        currentIndex = currentIndex,
        currentTrackId = vm.uiCurrentTrack?.id,
        currentKey = currentKey,
        targetIndex = targetListIndex,
    )

    Column(Modifier.fillMaxSize()) {
    QueueToolbar(vm, upNextCount, autoplayFrom ?: queue.size)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(
            items = listItems,
            key = { item ->
                when (item) {
                    is QueueListItem.PastHeader -> "queue_header_past"
                    is QueueListItem.UpNextHeader -> "queue_header_up_next"
                    is QueueListItem.AutoplayHeader -> "queue_header_autoplay"
                    is QueueListItem.TrackItem -> keys[item.queueIndex]
                }
            }
        ) { item ->
            when (item) {
                is QueueListItem.PastHeader -> QueueSectionRule(
                    label = str("queue_played"),
                    count = item.count,
                    isCollapsible = true,
                    isExpanded = item.isExpanded,
                    onToggle = { pastExpandedByUser = !item.isExpanded },
                )
                is QueueListItem.UpNextHeader -> QueueSectionRule(
                    label = str("queue_up_next"),
                    count = item.count
                )
                is QueueListItem.AutoplayHeader -> AutoplayHeader(vm, item.hasSongs, Modifier.animateItem())
                is QueueListItem.TrackItem -> {
                    val index = item.queueIndex
                    ReorderableItem(state = reorderableState, key = keys[index]) { isDragging ->
                        QueueRow(
                            vm = vm,
                            track = item.track,
                            index = index,
                            isCurrent = index == currentIndex,
                            isCompact = item.isCompact,
                            isDragging = isDragging,
                        )
                    }
                }
            }
        }
    }
    }
}

/**
 * What is left of the queue and the two things done to all of it at once: shuffle, and clearing what comes next.
 * The same round buttons as the rest of the panel (issue #66).
 */
@Composable
private fun QueueToolbar(vm: PlayerViewModel, upNextCount: Int, pickedEnd: Int) {
    val queue = vm.queueState
    val current = vm.currentQueueIndex
    val clip = vm.clipWindow
    // Read through derivedStateOf: the position changes four times a second, and reading it here directly recomposed
    // the whole queue panel (one frame each) to show a total rounded to ten seconds.
    val tenSeconds by remember { androidx.compose.runtime.derivedStateOf { vm.currentPosition / 10_000L } }
    // Without autoplay's songs, which would keep the queue from ever getting shorter.
    val leftMs = remember(queue, current, vm.duration, tenSeconds, clip, pickedEnd) {
        val upcoming = queue.take(pickedEnd).drop(current + 1).sumOf { vm.clipLengthOf(it) ?: it.effectiveFullDurationMs ?: it.durationMs ?: 0L }
        // In a trailer, what is left of the song is what is left of its window.
        val songEnd = clip?.endMs ?: vm.duration
        upcoming + (songEnd - vm.currentPosition).coerceAtLeast(0L)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = str("queue_time_left", formatQueueDuration(leftMs)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        PanelToolButton(
            icon = Icons.Rounded.History,
            label = str("queue_history"),
            onClick = { vm.showQueueHistoryDialog = true },
        )
        Spacer(Modifier.width(6.dp))
        PanelToolButton(
            icon = Icons.Rounded.Shuffle,
            label = str("btn_shuffle"),
            isActive = vm.uiShuffleEnabled,
            onClick = { vm.toggleShuffle() },
        )
        if (upNextCount > 0 && !vm.isRemotePlayback) {
            Spacer(Modifier.width(6.dp))
            PanelToolButton(
                icon = Icons.Rounded.ClearAll,
                label = str("queue_clear_upcoming"),
                onClick = { vm.clearUpcoming() },
            )
        }
    }
}

/** The heading that marks where one part of the queue stops and the next begins. */
@Composable
private fun QueueSectionRule(
    label: String,
    count: Int? = null,
    isCollapsible: Boolean = false,
    isExpanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val labelColor = if (isCollapsible && isHovered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

    val heading: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (isCollapsible && onToggle != null) {
                        Modifier
                            .clickable(interactionSource = interactionSource, indication = null, onClick = onToggle)
                            .pointerHoverIcon(PointerIcon.Hand)
                    } else Modifier
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = labelColor,
            )
            if (count != null && count > 0) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.weight(1f))
            if (isCollapsible) {
                val arrowRotation by animateFloatAsState(if (isExpanded) 180f else 0f, label = "past_arrow_rot")
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = labelColor,
                    modifier = Modifier.size(18.dp).rotate(arrowRotation),
                )
            }
        }
    }

    if (isCollapsible) {
        Tip(if (isExpanded) str("queue_collapse_played") else str("queue_expand_played"), content = heading)
    } else {
        heading()
    }
}

/**
 * One row of the queue.
 *
 * An extension on the reorderable scope rather than a plain composable, because `draggableHandle()`
 * only exists inside it and the row is where the handle lives.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReorderableCollectionItemScope.QueueRow(
    vm: PlayerViewModel,
    track: Track,
    index: Int,
    isCurrent: Boolean,
    isCompact: Boolean,
    isDragging: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val showsControls = isHovered || isDragging

    val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "queue_row_elevation")
    val hoverBackground = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isHovered && !isCurrent && !isDragging,
        selectedColor = scheme.surfaceContainerHigh,
        unselectedColor = Color.Transparent,
        animationSpec = tween(150),
        label = "queue_row_hover",
    )
    val currentBackground = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isCurrent && !isDragging,
        selectedColor = scheme.secondaryContainer,
        unselectedColor = hoverBackground,
        animationSpec = tween(150),
        label = "queue_row_current",
    )
    val background = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isDragging,
        selectedColor = scheme.surfaceContainerHighest,
        unselectedColor = currentBackground,
        animationSpec = tween(150),
        label = "queue_row_background",
    )
    val rowShape = RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation, rowShape)
            .clip(rowShape)
            .background(background)
            .hoverable(interactionSource)
            .onClick(
                matcher = PointerMatcher.mouse(PointerButton.Secondary),
                onClick = { vm.showTrackOptions(track, fromPlayer = true, queueIndex = index) }
            )
            .clickable(interactionSource = interactionSource, indication = null) { vm.skipToQueueItem(index) }
            .padding(horizontal = 8.dp, vertical = if (isCompact) 4.dp else 6.dp)
            // Only where there is something to fade: the modifier forces its own layer, which is not
            // worth paying for on every upcoming row.
            .then(if (isCompact && !isHovered) Modifier.alpha(PAST_ROW_ALPHA) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QueueCover(track, size = if (isCompact) 28.dp else 44.dp, isCurrent = isCurrent, isPlaying = vm.uiIsPlaying)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title.orEmpty(),
                style = if (isCompact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = if (isCurrent) scheme.onSecondaryContainer else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // The artist line is there to help *choose* a track. Something already played is only there
            // to be recognised, so it goes.
            if (!isCompact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArtistLinkText(
                        track = track,
                        onArtistClick = vm::navigateToTrackArtist,
                        text = track.displayArtist.ifBlank { track.user?.username ?: "" },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.user?.verified == true) {
                        Spacer(Modifier.width(3.dp))
                        Icon(Icons.Rounded.Verified, null, tint = scheme.primary, modifier = Modifier.size(12.dp))
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        // The length and the controls share one slot; the handle stays composed while hidden, since the
        // drag has to be able to start from it the moment the row is hovered.
        Box(contentAlignment = Alignment.CenterEnd) {
            val duration = (vm.clipLengthOf(track) ?: track.effectiveFullDurationMs ?: track.durationMs)?.takeIf { it > 0 }
            if (duration != null && !isCompact) {
                Text(
                    text = makeTimeString(duration),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (isCurrent) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                    modifier = Modifier.alpha(if (showsControls) 0f else 1f),
                )
            }
            Row(
                modifier = Modifier.alpha(if (showsControls) 1f else 0f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // No cross on the track being played. `removeTrackFromQueue` would take it out from under
                // the player and leave the audio and the queue disagreeing about what is playing.
                if (!isCurrent) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(enabled = showsControls) { vm.removeTrackFromQueue(index) }
                            .pointerHoverIcon(PointerIcon.Hand),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = str("queue_remove"),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = null,
                    tint = if (isDragging) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(28.dp)
                        .padding(2.dp)
                        .draggableHandle()
                        .pointerHoverIcon(PointerIcon.Hand)
                )
            }
        }
    }
}

/** The row's artwork; on the track being played it carries moving bars, still while paused. */
@Composable
private fun QueueCover(track: Track, size: Dp, isCurrent: Boolean, isPlaying: Boolean) {
    val shape = RoundedCornerShape(if (size < 32.dp) 6.dp else 8.dp)
    Box(Modifier.size(size).clip(shape), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
        )
        if (isCurrent) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
            PlayingBars(isPlaying = isPlaying, modifier = Modifier.size(size * 0.45f))
        }
    }
}

/** How far the already-played rows recede. Legible on purpose — they are still part of the queue. */
private const val PAST_ROW_ALPHA = 0.55f
