@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alananasss.kittytune.core.BackHandler
import com.alananasss.kittytune.core.DesktopBackDispatcher
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.lyrics.providers.PreferredLyricsProvider
import com.alananasss.kittytune.data.translation.TranslationLanguages
import com.alananasss.kittytune.data.translation.TranslationSettings
import com.alananasss.kittytune.ui.common.LocalIsInPanel
import com.alananasss.kittytune.ui.common.PanelPageTitle
import com.alananasss.kittytune.ui.common.ScrollableColumn
import com.alananasss.kittytune.ui.common.ScrollableLazyColumn
import com.alananasss.kittytune.ui.common.SettingsGroupTitle
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.theme.animatePaletteColor
import com.alananasss.kittytune.ui.common.escapeDismisses
import com.alananasss.kittytune.ui.common.getSettingsShape
import com.alananasss.kittytune.ui.customize.PillButton
import com.alananasss.kittytune.ui.customize.ShapeIcon
import com.alananasss.kittytune.ui.customize.tonalButton
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.profile.LyricsProviderOrderDialog
import com.alananasss.kittytune.ui.profile.TranslationLanguagePicker
import com.alananasss.kittytune.ui.profile.TranslationSettingsPage
import kotlin.math.roundToInt

/** The panel takes 94% of the window up to these. Its height stays the same from page to page, so nothing jumps. */
private val PANEL_MAX_WIDTH = 940.dp
private val PANEL_MAX_HEIGHT = 700.dp

/** Under this width the pages are icons only, and a slider goes under its title. */
private val WIDE_FROM = 720.dp

/**
 * The lyrics settings at hand, from the gear in any lyrics view.
 *
 * It was three tabs of cards in one long scroll, where turning the translation on meant the third tab and most of the
 * way down. Now it opens on what it is opened for (the sync, the translation, the size), every other setting is on a
 * page about one thing, the ones few people touch are folded at the end of their page, and a search finds any of them.
 *
 * What is edited depends on the view it was opened from: full screen, side panel, or the central view.
 */
@Composable
fun QuickLyricsSettingsDialog(
    viewModel: PlayerViewModel,
    isFullScreen: Boolean = false,
    isSidebar: Boolean = false,
    /** Where a button for the focus (screensaver) mode leads; null where there is no such mode to start. */
    onFocusMode: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        // A lighter veil than a dialog's: the lyrics behind are what is being set.
        properties = DialogProperties(usePlatformDefaultWidth = false, scrimColor = Color.Black.copy(alpha = 0.36f)),
    ) {
        QuickLyricsPanel(viewModel, isFullScreen, isSidebar, onFocusMode, onDismiss)
    }
}

@Composable
internal fun QuickLyricsPanel(
    viewModel: PlayerViewModel,
    isFullScreen: Boolean,
    isSidebar: Boolean,
    onFocusMode: (() -> Unit)?,
    onDismiss: () -> Unit,
    startPage: QuickPage = QuickPage.ESSENTIALS,
) {
    val knobs = remember(viewModel, isFullScreen, isSidebar) { ModeKnobs(viewModel, isFullScreen, isSidebar) }
    var page by rememberSaveable { mutableStateOf(startPage) }
    var query by rememberSaveable { mutableStateOf("") }
    // What a row opened: it takes the page's place, where it used to be a dialog over the dialog.
    var opened by rememberSaveable { mutableStateOf<QuickOpened?>(null) }

    // Escape goes one step back: what a row opened, then the search, then the panel.
    BackHandler {
        when {
            opened != null -> opened = null
            query.isNotEmpty() -> query = ""
            else -> onDismiss()
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val prefs = remember { PlayerPreferences() }
    var preferLocal by remember { mutableStateOf(prefs.getLyricsPreferLocal()) }
    var oneLine by remember { mutableStateOf(prefs.getOneLineLyricsEnabled()) }
    // Counted again once the list of sources closes.
    val sources = remember(opened) {
        "${PreferredLyricsProvider.entries.count { prefs.getLyricsProviderEnabled(it) }} / ${PreferredLyricsProvider.entries.size}"
    }
    val actions = QuickActions(
        translationService = com.alananasss.kittytune.ui.profile.translationServiceLabel(TranslationSettings.config.collectAsState().value),
        languageName = TranslationLanguages.nameOf(viewModel.lyricsTranslationLang),
        sources = sources,
        oneLine = oneLine,
        setOneLine = {
            oneLine = it
            prefs.setOneLineLyricsEnabled(it)
        },
        preferLocal = preferLocal,
        setPreferLocal = {
            preferLocal = it
            prefs.setLyricsPreferLocal(it)
        },
        pickLanguage = { opened = QuickOpened.LANGUAGE },
        pickService = { opened = QuickOpened.SERVICE },
        openSources = { opened = QuickOpened.SOURCE_ORDER },
        searchLyrics = {
            onDismiss()
            viewModel.isSearchingLyrics = true
        },
    )
    val entries = quickEntries(viewModel, knobs, isFullScreen, actions)
    val pages = QuickPage.entries.filter { isFullScreen || !it.isFullScreenOnly }

    BoxWithConstraints(
        // Before the dialog sees the key, which would close all of it at once.
        Modifier.escapeDismisses { DesktopBackDispatcher.onBack() }.focusRequester(focus).focusable(),
        contentAlignment = Alignment.Center,
    ) {
        val isWide = min(PANEL_MAX_WIDTH, maxWidth * 0.94f) >= WIDE_FROM
        Surface(
            shape = RoundedCornerShape(36.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .width(min(PANEL_MAX_WIDTH, maxWidth * 0.94f))
                .height(min(PANEL_MAX_HEIGHT, maxHeight * 0.94f)),
        ) {
            CompositionLocalProvider(LocalQuickIsWide provides isWide) {
                Row(Modifier.fillMaxSize()) {
                    PageRail(
                        pages = pages,
                        // While searching, no page is the one shown.
                        selected = page.takeIf { query.isBlank() },
                        viewLabel = knobs.viewLabel,
                        isWide = isWide,
                        onSelect = {
                            page = it
                            query = ""
                            opened = null
                        },
                    )
                    Column(Modifier.weight(1f).fillMaxHeight().padding(top = 20.dp)) {
                        Row(
                            Modifier.padding(start = 4.dp, end = 20.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SearchField(query, {
                                query = it
                                opened = null
                            }, Modifier.weight(1f))
                            FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Rounded.Close, str("btn_close"))
                            }
                        }
                        AnimatedContent(
                            targetState = page.takeIf { query.isBlank() } to opened,
                            transitionSpec = {
                                (fadeIn(tween(200, delayMillis = 50)) + slideInVertically(spring(0.8f, Spring.StiffnessMediumLow)) { it / 14 })
                                    .togetherWith(fadeOut(tween(90)))
                            },
                            label = "quickPage",
                            modifier = Modifier.fillMaxSize(),
                        ) { (shown, inside) ->
                            if (inside != null) OpenedPage(inside, viewModel) { opened = null }
                            else when (shown) {
                                null -> SearchResults(entries.filter { it.matches(query) })
                                QuickPage.ESSENTIALS -> Essentials(viewModel, knobs, actions, onFocusMode?.let { start -> { onDismiss(); start() } })
                                else -> SettingsPage(shown, entries.filter { it.page == shown })
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─── Navigation ──────────────────────────────────────────────────

@Composable
private fun PageRail(pages: List<QuickPage>, selected: QuickPage?, viewLabel: String, isWide: Boolean, onSelect: (QuickPage) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.width(if (isWide) 232.dp else 80.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(start = if (isWide) 4.dp else 0.dp, top = 4.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            ShapeIcon(Icons.Rounded.Lyrics, MaterialShapes.Cookie12Sided.toShape(), size = 48.dp)
            if (isWide) Column(Modifier.padding(start = 12.dp)) {
                Text(str("pref_lyrics_title"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // The settings are those of one view, so say which.
                Text(viewLabel, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        pages.forEach { page ->
            val isSelected = page == selected
            val corner by animateDpAsState(if (isSelected) 28.dp else 14.dp, spring(0.6f, Spring.StiffnessMediumLow), label = "railCorner")
            val item: @Composable () -> Unit = {
                Surface(
                    selected = isSelected,
                    onClick = { onSelect(page) },
                    shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
                    color = animatePaletteColor(isSelected, scheme.secondaryContainer, scheme.surfaceContainerLow, label = "railFill"),
                    contentColor = animatePaletteColor(isSelected, scheme.onSecondaryContainer, scheme.onSurfaceVariant, label = "railInk"),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = if (isWide) 16.dp else 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (isWide) Arrangement.spacedBy(14.dp) else Arrangement.Center,
                    ) {
                        Icon(page.icon, if (isWide) null else str(page.labelKey), Modifier.size(22.dp))
                        if (isWide) Text(
                            str(page.labelKey),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (isWide) item() else Tip(str(page.labelKey)) { item() }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = CircleShape, color = scheme.surfaceContainerHigh, modifier = modifier.height(48.dp)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                modifier = Modifier.weight(1f).trackTextInput(),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(str("quick_search"), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        field()
                    }
                },
            )
            if (query.isNotEmpty()) IconButton(onClick = { onChange("") }, shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Rounded.Close, str("btn_clear"), Modifier.size(18.dp))
            }
        }
    }
}

// ─── Pages ───────────────────────────────────────────────────────

private val PAGE_PADDING = PaddingValues(start = 4.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)

/** What the panel is opened for, with nothing to look for. */
@Composable
private fun Essentials(viewModel: PlayerViewModel, knobs: ModeKnobs, actions: QuickActions, onFocusMode: (() -> Unit)?) {
    ScrollableLazyColumn(contentPadding = PAGE_PADDING, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("sync") { QuickSync(viewModel) }
        item("tiles") {
            val tiles = listOf<@Composable (Modifier) -> Unit>(
                { QuickTile(Icons.Rounded.Translate, str("quick_tile_translation"), knobs.translation, { knobs.translation = !knobs.translation }, it) },
                { QuickTile(Icons.Rounded.SortByAlpha, str("quick_tile_pronunciation"), knobs.romanization, { knobs.romanization = !knobs.romanization }, it) },
                { QuickTile(Icons.Rounded.Mic, str("quick_tile_words"), knobs.wordSync, { knobs.wordSync = !knobs.wordSync }, it) },
                { QuickTile(Icons.Rounded.Groups, str("quick_tile_duet"), knobs.duetView, { knobs.duetView = !knobs.duetView }, it) },
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tiles.chunked(if (LocalQuickIsWide.current) 4 else 2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { it(Modifier.weight(1f)) } }
                }
            }
        }
        item("translation") {
            AnimatedVisibility(knobs.translation) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    QuickLink(getSettingsShape(2, 0), Icons.Rounded.Language, str("pref_lyrics_translation_lang"), actions.languageName, actions.pickLanguage)
                    QuickTranslationStatus(getSettingsShape(2, 1), Icons.Rounded.Lyrics, viewModel)
                }
            }
        }
        item("size") {
            QuickSlider(
                getSettingsShape(1, 0), Icons.Rounded.FormatSize, str("pref_lyrics_size"), null, knobs.fontSize, "${knobs.fontSize.roundToInt()} sp",
                12f..100f, knobs.defaultFontSize, 43,
            ) { knobs.fontSize = it }
        }
        item("actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(Icons.Rounded.ManageSearch, str("lyrics_manual_search"), Modifier.weight(1f), colors = tonalButton(), onClick = actions.searchLyrics)
                if (onFocusMode != null) {
                    PillButton(Icons.Rounded.DarkMode, str("screensaver_focus_mode"), Modifier.weight(1f), colors = tonalButton(), onClick = onFocusMode)
                }
            }
        }
    }
}

/** What a row opens, in the page's place. */
internal enum class QuickOpened { LANGUAGE, SERVICE, SOURCE_ORDER }

@Composable
private fun OpenedPage(opened: QuickOpened, viewModel: PlayerViewModel, onBack: () -> Unit) {
    CompositionLocalProvider(LocalIsInPanel provides true) {
        ScrollableColumn(Modifier.fillMaxSize(), contentPadding = PAGE_PADDING) {
            when (opened) {
                QuickOpened.LANGUAGE -> TranslationLanguagePicker(viewModel, onDismiss = onBack)
                QuickOpened.SERVICE -> TranslationSettingsPage(viewModel, horizontalPadding = 0.dp) {
                    PanelPageTitle(str("translation_provider"), onBack)
                }
                QuickOpened.SOURCE_ORDER -> LyricsProviderOrderDialog(viewModel.playerPrefs, onDismiss = onBack, onOrderSaved = { viewModel.reloadLyrics() })
            }
        }
    }
}

@Composable
private fun SettingsPage(page: QuickPage, entries: List<QuickEntry>) {
    var isFineOpen by rememberSaveable(page) { mutableStateOf(false) }
    val (fine, main) = entries.partition { it.isFine }
    ScrollableLazyColumn(contentPadding = PAGE_PADDING, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        item("header") {
            Row(Modifier.padding(start = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                ShapeIcon(page.icon, page.shape.toShape(), size = 52.dp)
                Spacer(Modifier.width(16.dp))
                Text(str(page.labelKey), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }
        sections(main)
        if (fine.isNotEmpty()) {
            item("fine") {
                val turn by animateFloatAsState(if (isFineOpen) 180f else 0f, spring(0.6f, Spring.StiffnessMediumLow), label = "fine")
                val scheme = MaterialTheme.colorScheme
                Surface(
                    onClick = { isFineOpen = !isFineOpen },
                    shape = if (isFineOpen) getSettingsShape(fine.size + 1, 0) else getSettingsShape(1, 0),
                    color = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                    modifier = Modifier.animateItem().fillMaxWidth().padding(top = 16.dp),
                ) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, null, Modifier.size(22.dp))
                        Text(str("quick_fine"), Modifier.weight(1f).padding(start = 16.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(fine.size.toString(), style = MaterialTheme.typography.labelLarge)
                        Icon(Icons.Rounded.ExpandMore, null, Modifier.padding(start = 8.dp).graphicsLayer { rotationZ = turn })
                    }
                }
            }
            if (isFineOpen) itemsIndexed(fine, key = { _, it -> it.key }) { index, entry ->
                Box(Modifier.animateItem()) { entry.row(getSettingsShape(fine.size + 1, index + 1)) }
            }
        }
    }
}

@Composable
private fun SearchResults(found: List<QuickEntry>) {
    if (found.isEmpty()) {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            val scheme = MaterialTheme.colorScheme
            ShapeIcon(Icons.Rounded.SearchOff, MaterialShapes.Cookie7Sided.toShape(), scheme.secondaryContainer, scheme.onSecondaryContainer, 88.dp)
            Text(str("settings_search_no_results"), style = MaterialTheme.typography.titleMedium)
        }
        return
    }
    ScrollableLazyColumn(contentPadding = PAGE_PADDING, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        found.groupBy { it.page }.forEach { (page, entries) ->
            item("page-$page") { SettingsGroupTitle(str(page.labelKey), Modifier.animateItem()) }
            group(entries)
        }
    }
}

private fun LazyListScope.sections(entries: List<QuickEntry>) {
    entries.groupBy { it.section }.forEach { (section, rows) ->
        if (section != null) item("section-$section") { SettingsGroupTitle(section, Modifier.animateItem()) }
        group(rows)
    }
}

/** Rows that read as one block. A row that comes or goes moves the others aside. */
private fun LazyListScope.group(rows: List<QuickEntry>) =
    itemsIndexed(rows, key = { _, it -> it.key }) { index, entry ->
        Box(Modifier.animateItem()) { entry.row(getSettingsShape(rows.size, index)) }
    }
