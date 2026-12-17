package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subject
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.lyrics.providers.PreferredLyricsProvider
import com.alananasss.kittytune.ui.common.ShimmerBox
import com.alananasss.kittytune.ui.common.ShimmerLine
import com.alananasss.kittytune.ui.common.ShimmerTone
import com.alananasss.kittytune.ui.common.shimmerSubtitleFraction
import com.alananasss.kittytune.ui.common.shimmerTitleFraction
import com.alananasss.kittytune.ui.common.escapeDismisses
import com.alananasss.kittytune.ui.player.ManualLyricsSearch
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.player.UnifiedLyricResult
import com.alananasss.kittytune.utils.makeTimeString

/**
 * Lyrics search by hand.
 *
 * It opens on results already there: the search runs in the background once a track's lyrics are settled.
 * Each source's results join the list as soon as that source answers, with the right song first and the best
 * timings next, and the source chips show which are still searching. Which source the lyrics on screen came
 * from is a quiet line at the top, where an always-on "found automatically" banner used to sit (issue #66).
 */
@Composable
fun SearchLyricsView(
    viewModel: PlayerViewModel,
    onCloseSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    var query by remember(viewModel.currentTrack?.id, viewModel.manualSearchQuery) {
        mutableStateOf(viewModel.manualSearchQuery)
    }
    val runSearch: (String) -> Unit = { source ->
        viewModel.searchLyricsManual(query, source)
        focusManager.clearFocus()
    }

    LaunchedEffect(viewModel.currentTrack?.id) {
        val nothingYet = viewModel.unifiedLyricSearchResults.isEmpty() && !viewModel.isManualSearchLoading
        if (nothingYet && query.isNotBlank()) viewModel.searchLyricsManual(query, viewModel.manualSearchProvider)
    }

    var showUpload by remember { mutableStateOf(false) }
    if (showUpload) UploadYamlDialog(viewModel = viewModel, onDismiss = { showUpload = false })

    Column(modifier = modifier.fillMaxSize().entersGently(0.985f).background(MaterialTheme.colorScheme.surface)) {
        SearchField(
            query = query,
            onQueryChange = { query = it },
            onSearch = { runSearch(viewModel.manualSearchProvider) },
            onClose = onCloseSearch,
        )
        SourceChips(viewModel, onPick = runSearch)
        SearchStatus(viewModel)
        SearchResults(viewModel, onUpload = { showUpload = true })
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
    ) {
        // Back, on the left: the clear button inside the field is the only cross on the row.
        IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, str("btn_close"), tint = MaterialTheme.colorScheme.onSurface)
        }
        com.alananasss.kittytune.ui.common.AppSearchField(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = str("lyrics_search_hint"),
            onSearch = onSearch,
            onEscape = onClose,
            modifier = Modifier.weight(1f),
        )
    }
}

/** "All sources" and each source on its own; a source still answering spins in its chip. */
@Composable
private fun SourceChips(viewModel: PlayerViewModel, onPick: (String) -> Unit) {
    val sources = remember {
        val prefs = viewModel.playerPrefs
        val all = (prefs.getLyricsProviderOrder() + PreferredLyricsProvider.entries).distinct()
        val (enabled, disabled) = all.partition { prefs.getLyricsProviderEnabled(it) }
        enabled + disabled
    }
    val selected = viewModel.manualSearchProvider
    val isAll = selected.equals(ManualLyricsSearch.ALL, ignoreCase = true)
    // Dragged with the mouse or turned with Shift and the wheel, without arrows, and inset the same as the search
    // field above it (issue #66). Both ends fade out, so a source running past an edge dissolves instead of being cut.
    val rowState = rememberLazyListState()
    com.alananasss.kittytune.ui.common.ScrollableLazyRow(
        state = rowState,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        showsArrows = false,
        fadeLength = 28.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        item(key = ManualLyricsSearch.ALL) {
            SourceChip(
                label = str("lyrics_provider_all"),
                selected = isAll,
                searching = isAll && viewModel.isManualSearchLoading,
                onClick = { onPick(ManualLyricsSearch.ALL) },
            )
        }
        items(sources, key = { it.name }) { source ->
            SourceChip(
                label = source.displayName,
                selected = !isAll && PreferredLyricsProvider.fromName(selected) == source,
                searching = source in viewModel.pendingLyricSources,
                onClick = { onPick(source.name) },
            )
        }
    }
}


@Composable
private fun SourceChip(label: String, selected: Boolean, searching: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1) },
        leadingIcon = when {
            searching -> {
                { CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp)) }
            }
            selected -> {
                { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
            }
            else -> null
        },
        shape = CircleShape,
    )
}

/** Where the lyrics on screen came from, and how the search is going. */
@Composable
private fun SearchStatus(viewModel: PlayerViewModel) {
    val source = viewModel.currentLyricsSource?.let { PreferredLyricsProvider.fromName(it)?.displayName ?: it }
    val pending = viewModel.pendingLyricSources.size
    val found = viewModel.unifiedLyricSearchResults.size
    val parts = buildList {
        if (source != null) {
            val nowShowing = formatNowShowingWithSyncMode(
                str("lyrics_search_now_showing", source),
                localizedLyricsSyncLabel(viewModel.lyricsLines, viewModel.rawPlainLyrics),
            )
            add(nowShowing)
        }
        if (pending > 0) add(str("lyrics_search_progress", found, pending))
    }
    Text(
        text = parts.joinToString("  ·  "),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .padding(horizontal = 20.dp, vertical = if (parts.isEmpty()) 2.dp else 8.dp),
    )
}

@Composable
private fun SearchResults(viewModel: PlayerViewModel, onUpload: () -> Unit) {
    val results = viewModel.unifiedLyricSearchResults
    val searching = viewModel.isManualSearchLoading
    val listState = rememberLazyListState()

    if (results.isEmpty() && !searching) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = str("no_results"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            UploadOwnLyricsButton(onUpload, onCreate = { viewModel.openLyricsEditor() })
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(results, key = { it.provider + "/" + it.id + "/" + it.name }) { result ->
                ResultCard(
                    result = result,
                    onClick = { viewModel.selectUnifiedLyricResult(result) },
                    modifier = Modifier.animateItem(),
                )
            }
            if (searching) {
                items(PLACEHOLDER_ROWS, key = { "placeholder-$it" }) { index ->
                    ResultPlaceholder(index = index, modifier = Modifier.animateItem())
                }
            }
            // Last in the list, so a reader who has been through every result finds it at the bottom.
            item(key = "upload-own") {
                Spacer(Modifier.height(8.dp))
                UploadOwnLyricsButton(onUpload, onCreate = { viewModel.openLyricsEditor() })
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 6.dp, horizontal = 4.dp),
        )
    }
}

/**
 * Your own lyrics, two connected buttons (tester's list, 28): make synced lyrics in the editor on the left, import a
 * file on the right.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UploadOwnLyricsButton(onClick: () -> Unit, onCreate: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        androidx.compose.material3.Button(
            onClick = onCreate,
            shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 8.dp, bottomEnd = 8.dp),
            modifier = Modifier.weight(1f).height(48.dp),
        ) {
            Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(str("lyrics_editor_create"), fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        FilledTonalButton(
            onClick = onClick,
            shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 24.dp, bottomEnd = 24.dp),
            modifier = Modifier.weight(1f).height(48.dp),
        ) {
            Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(str("lyrics_editor_import"), fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** How many grey rows stand for results still on their way. */
private const val PLACEHOLDER_ROWS = 2

@Composable
private fun ResultCard(result: UnifiedLyricResult, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    // Told apart at a glance: a word-synced result has a bright bar and the raised card, a line-synced one a
    // tertiary bar, and a plain text one stays flat with a grey bar.
    val wordSynced = result.hasWordSync
    val lineSynced = result.hasLineSync && !wordSynced
    val accent = when {
        wordSynced -> MaterialTheme.colorScheme.primary
        lineSynced -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    }
    val container = when {
        wordSynced -> MaterialTheme.colorScheme.surfaceContainerHighest
        lineSynced -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), onClick = onClick),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(accent))
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = result.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val details = listOfNotNull(
                        result.artistName.takeIf { it.isNotBlank() },
                        result.albumName?.takeIf { it.isNotBlank() },
                        makeTimeString((result.durationSec * 1000).toLong()).takeIf { result.durationSec > 0.0 },
                    )
                    Text(
                        text = details.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Badge(
                        text = PreferredLyricsProvider.fromName(result.provider)?.displayName ?: result.provider,
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    TimingBadge(result)
                }
            }
            if (!result.previewText.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                // One line, so the preview reads as a hint of the words and not a block of its own.
                Text(
                    text = result.previewText.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty(),
                    style = MaterialTheme.typography.labelMedium.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.5f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
    }
}

@Composable
private fun TimingBadge(result: UnifiedLyricResult) {
    val (icon, label, synced) = when {
        result.hasWordSync -> Triple(Icons.Rounded.Lyrics, str("lyrics_badge_word_sync"), true)
        result.hasLineSync -> Triple(Icons.Rounded.Timer, str("lyrics_badge_line_sync"), true)
        else -> Triple(Icons.Rounded.Notes, str("lyrics_badge_plain"), false)
    }
    Badge(
        text = label,
        icon = icon,
        container = if (synced) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        content = if (synced) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Badge(text: String, container: Color, content: Color, icon: ImageVector? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(container)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, tint = content, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = content, maxLines = 1)
    }
}

@Composable
private fun ResultPlaceholder(index: Int = 0, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            ShimmerBox(
                modifier = Modifier.width(4.dp).fillMaxHeight(),
                shape = androidx.compose.ui.graphics.RectangleShape,
                tone = if (index == 0) ShimmerTone.Accent else ShimmerTone.OnContainer,
            )
            Column(Modifier.weight(1f).padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        ShimmerLine(Modifier.fillMaxWidth(shimmerTitleFraction(index)).height(14.dp), tone = ShimmerTone.OnContainer)
                        ShimmerLine(Modifier.fillMaxWidth(shimmerSubtitleFraction(index)).height(11.dp), tone = ShimmerTone.OnContainer)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ShimmerBox(Modifier.width(62.dp).height(18.dp), shape = RoundedCornerShape(8.dp), tone = ShimmerTone.OnContainer)
                        ShimmerBox(
                            Modifier.width(78.dp).height(18.dp),
                            shape = RoundedCornerShape(8.dp),
                            tone = if (index == 0) ShimmerTone.Accent else ShimmerTone.OnContainer,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                ShimmerBox(
                    Modifier.fillMaxWidth().height(24.dp),
                    shape = RoundedCornerShape(8.dp),
                    tone = ShimmerTone.Container,
                )
            }
        }
    }
}

/**
 * The search as a floating panel, for the full player where there is no lyrics screen to put it in.
 *
 * Drawn inside the window it is called from. As a `Dialog` it was a window of its own, and over the borderless
 * full-screen player that window came up behind it: the search was running and nothing was to be seen.
 */
@Composable
fun SearchLyricsDialog(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .entersGently(1f)
            .background(Color.Black.copy(alpha = 0.5f))
            .escapeDismisses(onDismiss)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            val panelWidth = min(720.dp, maxWidth * 0.92f)
            val panelHeight = min(680.dp, maxHeight * 0.88f)
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier
                    .width(panelWidth)
                    .height(panelHeight)
                    .entersGently(0.93f)
                    .clip(RoundedCornerShape(28.dp))
                    // Swallows clicks so they do not reach the backdrop, which closes the panel.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                    .escapeDismisses(onDismiss),
            ) {
                SearchLyricsView(viewModel = viewModel, onCloseSearch = onDismiss, modifier = Modifier.escapeDismisses(onDismiss))
            }
        }
    }
}

/** Fades in and grows from [fromScale] when it first appears, so the search arrives instead of being there on the next frame. */
@Composable
private fun Modifier.entersGently(fromScale: Float): Modifier {
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    return graphicsLayer {
        alpha = progress.value
        val scale = fromScale + (1f - fromScale) * progress.value
        scaleX = scale
        scaleY = scale
    }
}
