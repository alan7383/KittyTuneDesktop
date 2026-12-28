package com.alananasss.kittytune.ui.profile

import com.alananasss.kittytune.ui.customize.MyThemesPage
import com.alananasss.kittytune.ui.customize.ThemeColorsPage
import com.alananasss.kittytune.ui.customize.WallpaperPage
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.ui.common.escapeDismisses
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavController
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.ui.player.PlayerViewModel

import com.alananasss.kittytune.ui.common.LocalSettingsHighlight
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsHighlight
import com.alananasss.kittytune.ui.common.SettingsHighlightScope
import com.alananasss.kittytune.ui.common.settingHighlight
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.common.Discord
import com.alananasss.kittytune.ui.common.pressScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ButtonDefaults

/** Material's emphasized-decelerate curve: arrives quickly and settles. */
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private const val PAGE_MS = 300

/** Below this width the category list shrinks to icons with their labels underneath. */
private val WIDE_LAYOUT = 760.dp

/**
 * Settings as two panes: the categories on the left, the chosen one on the right.
 *
 * Categories that hold more than one screenful — Player and lyrics above all — open sub-pages inside the right pane
 * rather than new screens, so the list of categories stays where it is and a back arrow (or Escape, or the
 * mouse's back button) walks back out. Moving deeper slides the page along the horizontal axis; switching
 * category fades through, which is Material's split between "going into" and "going somewhere else".
 */
@Composable
fun SettingsScreen(
    navController: NavController,
    onBackClick: (() -> Unit)? = null,
    playerViewModel: PlayerViewModel
) {
    val location = SettingsNavigation.current
    val focusManager = LocalFocusManager.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var highlighted by remember { mutableStateOf<Pair<SettingsPlace, SettingsHighlight>?>(null) }
    val updateSearchQuery: (String) -> Unit = { query ->
        searchQuery = query
        if (query.isNotBlank()) highlighted = null
    }

    LaunchedEffect(location) {
        if (SettingsNavigation.current == location && highlighted?.first != location) highlighted = null
    }
    val pending = SettingsNavigation.pendingHighlight
    LaunchedEffect(pending) {
        val (place, key) = pending ?: return@LaunchedEffect
        searchQuery = ""
        highlighted = place to SettingsHighlight(key) { request ->
            if (highlighted?.second === request) highlighted = null
        }
        SettingsNavigation.pendingHighlight = null
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val isWide = maxWidth >= WIDE_LAYOUT
        Row(Modifier.fillMaxSize().padding(start = 12.dp, top = 12.dp, bottom = 12.dp)) {
            AnimatedContent(
                targetState = isWide,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "settingsCategoryLayout",
            ) { wide ->
                CategoryList(
                    selected = location.category,
                    isWide = wide,
                    onSelect = {
                        searchQuery = ""
                        highlighted = null
                        SettingsNavigation.go(SettingsPlace(it))
                    },
                    searchQuery = searchQuery,
                    onSearchQueryChange = updateSearchQuery,
                )
            }
            Spacer(Modifier.width(8.dp))
            AnimatedContent(
                targetState = location,
                transitionSpec = {
                    if (initialState.category == targetState.category) {
                        val forward = targetState.depth > initialState.depth
                        val slide = { full: Int -> (full * 0.12f).toInt() }
                        (slideInHorizontally(tween(PAGE_MS, easing = EmphasizedDecelerate)) { if (forward) slide(it) else -slide(it) } +
                            fadeIn(tween(PAGE_MS / 2, delayMillis = PAGE_MS / 6))) togetherWith
                            (slideOutHorizontally(tween(PAGE_MS, easing = EmphasizedDecelerate)) { if (forward) -slide(it) else slide(it) } +
                                fadeOut(tween(PAGE_MS / 3)))
                    } else {
                        (fadeIn(tween(210, delayMillis = 90)) + scaleIn(tween(210, delayMillis = 90), initialScale = 0.96f)) togetherWith
                            fadeOut(tween(90))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxHeight(),
                label = "settingsPage",
            ) { shown ->
                SettingsPane(
                    location = shown,
                    highlight = highlighted?.takeIf {
                        shown == location && it.first == shown && transition.currentState == EnterExitState.Visible
                    }?.second,
                    title = str(shown.subPage?.titleKey ?: shown.category.titleKey),
                    onBack = if (shown.subPage != null) ({ SettingsNavigation.up() }) else onBackClick,
                    searchQuery = searchQuery,
                    onSearchQueryChange = updateSearchQuery,
                    // Wide windows have the field above the categories; a narrow column has no room for it.
                    showsSearchField = !isWide,
                    // The credits, content filter, and karaoke pages handle their own scrolling (pinned tabs/headers).
                    isScrollable = searchQuery.isBlank() && (
                        shown.category != SettingsCategory.CREDITS &&
                        shown.subPage != SettingsSubPage.CONTENT_FILTER &&
                        shown.subPage != SettingsSubPage.AUDIO_KARAOKE &&
                        // the pet page scrolls its own list, and its setup / photo / editor fill the pane
                        shown.subPage != SettingsSubPage.PET
                    ),
                ) {
                    if (searchQuery.isNotBlank()) {
                        SettingsSearchResults(
                            query = searchQuery,
                            playerViewModel = playerViewModel,
                            onOpen = { entry ->
                                focusManager.clearFocus()
                                searchQuery = ""
                                SettingsNavigation.go(entry.place)
                                highlighted = entry.highlightKey?.takeIf { entry.route == null }?.let { key ->
                                    entry.place to SettingsHighlight(key) { request ->
                                        if (highlighted?.second === request) highlighted = null
                                    }
                                }
                                entry.route?.let { route ->
                                    navController.navigate(route)
                                    entry.highlightKey?.let { key ->
                                        navController.currentBackStackEntry?.savedStateHandle?.set(SETTINGS_SEARCH_TARGET, key)
                                    }
                                }
                            },
                        )
                    } else {
                        SettingsPageContent(
                            location = shown,
                            navController = navController,
                            playerViewModel = playerViewModel,
                            onOpen = { page -> SettingsNavigation.go(page.place) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The categories, in the order they are worth opening.
 *
 * Each one answers a single question, and every option lives in exactly one of them: another page that needs it
 * links there instead of showing the same switch twice. KittyTune Android has the same categories.
 */
internal enum class SettingsCategory(val titleKey: String, val icon: ImageVector) {
    APPEARANCE("settings_cat_appearance", Icons.Rounded.Palette),
    HOME("settings_cat_home", Icons.Rounded.Home),
    PLAYER("settings_cat_player", Icons.Rounded.PlayCircle),
    AUDIO("settings_cat_sound", Icons.Rounded.GraphicEq),
    SOURCES("settings_cat_sources", Icons.Rounded.CloudQueue),
    PRIVACY("settings_cat_content", Icons.Rounded.Shield),
    STORAGE("pref_storage_title", Icons.Rounded.Storage),
    SYNC("settings_cat_sync", Icons.Rounded.Devices),
    PERFORMANCE("performance_title", Icons.Rounded.Speed),
    NETWORK("settings_cat_network", Icons.Rounded.Dns),

    /** Few enough options to be its own page, with nothing to open. */
    GENERAL("settings_cat_general", Icons.Rounded.Tune),

    /** Listed apart, at the foot of the column, but opened in the pane like any other (issue #66). */
    CREDITS("about_credits", Icons.Rounded.Groups),
}

/** The categories listed at the top of the column; [SettingsCategory.CREDITS] has its own place at the bottom. */
private val listedCategories = SettingsCategory.entries - SettingsCategory.CREDITS

/** Pages opened inside a category, under the heading [groupKey] where the category has several. */
internal enum class SettingsSubPage(
    val category: SettingsCategory,
    val titleKey: String,
    val subtitleKey: String? = null,
    val icon: ImageVector? = null,
    val parent: SettingsSubPage? = null,
    val groupKey: String? = null,
) {
    // Appearance
    THEMES(SettingsCategory.APPEARANCE, "settings_page_themes", "settings_page_themes_sub", Icons.Rounded.ColorLens),
    MY_THEMES(SettingsCategory.APPEARANCE, "my_themes_title", "my_themes_sub", Icons.Rounded.Collections),
    WALLPAPER(SettingsCategory.APPEARANCE, "settings_page_wallpaper", "settings_page_wallpaper_sub", Icons.Rounded.Wallpaper),
    DISPLAY(SettingsCategory.APPEARANCE, "settings_page_display", "settings_page_display_sub", Icons.Rounded.DesktopWindows),
    COVERS(SettingsCategory.APPEARANCE, "settings_page_covers", "settings_page_covers_sub", Icons.Rounded.Album),
    PET(SettingsCategory.APPEARANCE, "pet_settings_title", "pet_desk_settings_sub", Icons.Rounded.Pets),

    // Home and navigation
    HOME_SCREEN(SettingsCategory.HOME, "settings_page_home", "settings_page_home_sub", Icons.Rounded.DashboardCustomize),
    LEFT_PANEL(SettingsCategory.HOME, "settings_page_left_panel", "settings_page_left_panel_sub", Icons.Rounded.ViewSidebar),
    RIGHT_PANEL(SettingsCategory.HOME, "settings_page_right_panel", "settings_page_right_panel_sub", Icons.Rounded.ViewQuilt),

    // Player and lyrics
    PLAYER(SettingsCategory.PLAYER, "settings_page_player", "settings_page_player_sub", Icons.Rounded.PlayCircle, groupKey = "settings_group_player"),
    MINI_PLAYER(SettingsCategory.PLAYER, "mini_player_settings_title", "settings_page_mini_player_sub", Icons.Rounded.PictureInPicture, groupKey = "settings_group_player"),
    LYRICS(SettingsCategory.PLAYER, "pref_lyrics_title", "settings_page_lyrics_sub", Icons.Rounded.Lyrics, groupKey = "pref_lyrics_title"),
    LYRICS_FULLSCREEN(SettingsCategory.PLAYER, "lyrics_mode_fullscreen", "lyrics_mode_fullscreen_sub", parent = LYRICS),
    LYRICS_CENTRAL(SettingsCategory.PLAYER, "lyrics_mode_central", "lyrics_mode_central_sub", parent = LYRICS),
    LYRICS_SIDEBAR(SettingsCategory.PLAYER, "lyrics_mode_sidebar", "lyrics_mode_sidebar_sub", parent = LYRICS),
    LYRICS_SOURCES(SettingsCategory.PLAYER, "lyrics_sources_title", "lyrics_sources_sub", Icons.Rounded.LibraryMusic, groupKey = "pref_lyrics_title"),
    TRANSLATION(SettingsCategory.PLAYER, "translation_settings_title", "translation_settings_sub", Icons.Rounded.Translate, groupKey = "pref_lyrics_title"),

    // Playback and sound
    AUDIO_PLAYBACK(SettingsCategory.AUDIO, "settings_cat_playback", "settings_audio_playback_sub", Icons.Rounded.PlayArrow, groupKey = "settings_cat_playback"),
    AUDIO_SLEEP_TIMER(SettingsCategory.AUDIO, "sleep_timer_title", "settings_audio_sleep_sub", Icons.Rounded.Timer, groupKey = "settings_cat_playback"),
    AUDIO_QUALITY(SettingsCategory.AUDIO, "settings_audio_quality_title", "settings_audio_quality_sub", Icons.Rounded.GraphicEq, groupKey = "settings_group_sound"),
    AUDIO_TRANSITIONS(SettingsCategory.AUDIO, "settings_audio_transitions_title", "settings_audio_transitions_sub", Icons.Rounded.AutoAwesome, groupKey = "settings_group_sound"),
    AUDIO_KARAOKE(SettingsCategory.AUDIO, "karaoke_settings_title", "karaoke_settings_sub", Icons.Rounded.Mic, groupKey = "settings_group_sound"),

    // Accounts and sources
    SOURCES_SERVICES(SettingsCategory.SOURCES, "sources_services_title", "sources_services_sub", Icons.Rounded.CloudQueue),
    SOURCES_DISCORD(SettingsCategory.SOURCES, "pref_discord_title", "misc_discord_sub", Icons.Rounded.Discord),
    SOURCES_ORDER(SettingsCategory.SOURCES, "sources_playback_title", "sources_order_sub", Icons.Rounded.SwapVert),
    SOURCES_DRM(SettingsCategory.SOURCES, drmSettingsTitleKey, "misc_drm_sub", Icons.Rounded.Lock),

    // Content and privacy
    CONTENT_FILTER(SettingsCategory.PRIVACY, "pref_content_filter_title", "pref_content_filter_subtitle", Icons.Rounded.Block, groupKey = "settings_group_content"),
    CONTENT_RESULTS(SettingsCategory.PRIVACY, "settings_page_results", "settings_page_results_sub", Icons.Rounded.Search, groupKey = "settings_group_content"),
    PRIVACY_ACCOUNT(SettingsCategory.PRIVACY, "scacc_title", "scacc_sub", Icons.Rounded.ManageAccounts, groupKey = "settings_cat_privacy"),
    PRIVACY_HISTORY(SettingsCategory.PRIVACY, "settings_page_history", "settings_page_history_sub", Icons.Rounded.History, groupKey = "settings_cat_privacy"),
    PRIVACY_TELEMETRY(SettingsCategory.PRIVACY, "sc_telemetry_title", "sc_telemetry_entry_sub", Icons.Rounded.CloudUpload, groupKey = "settings_cat_privacy"),
    // Next to telemetry: both decide what goes to SoundCloud under the user's name.
    SHARING_LINKS(SettingsCategory.PRIVACY, "settings_sharing_links", "settings_sharing_links_sub", Icons.Rounded.Link, groupKey = "settings_cat_privacy"),

    // Storage
    STORAGE_DOWNLOADS(SettingsCategory.STORAGE, "pref_storage_downloads", "storage_downloads_sub", Icons.Rounded.DownloadDone),
    STORAGE_LOCAL_FILES(SettingsCategory.STORAGE, "local_media_title", "storage_local_files_sub", Icons.Rounded.FolderCopy),
    STORAGE_CACHE(SettingsCategory.STORAGE, "storage_group_cache", "storage_cache_sub", Icons.Rounded.OfflineBolt),
    STORAGE_BACKUP(SettingsCategory.STORAGE, "storage_group_backup", "storage_backup_sub", Icons.Rounded.Backup),

    // Sync
    SYNC_DEVICES(SettingsCategory.SYNC, "sync_paired_devices_title", "sync_paired_devices_sub", Icons.Rounded.Devices),
    SYNC_OPTIONS(SettingsCategory.SYNC, "sync_options_title", "sync_options_sub", Icons.Rounded.Sync),
    SYNC_ADVANCED(SettingsCategory.SYNC, "sync_advanced_title", "sync_advanced_sub", Icons.Rounded.SettingsEthernet),

    // Performance
    PERFORMANCE_PRESETS(SettingsCategory.PERFORMANCE, "performance_presets", "performance_presets_sub", Icons.Rounded.Tune),
    PERFORMANCE_GRAPHICS(SettingsCategory.PERFORMANCE, "performance_graphics", "performance_graphics_sub", Icons.Rounded.DesktopWindows),
    PERFORMANCE_CACHES(SettingsCategory.PERFORMANCE, "performance_caches", "performance_caches_sub", Icons.Rounded.Memory),

    // Network
    NETWORK_PROXY(SettingsCategory.NETWORK, "pref_proxy_title", "network_proxy_sub", Icons.Rounded.Dns),
    NETWORK_ZAPRET(SettingsCategory.NETWORK, "zapret_title", "network_zapret_sub", Icons.Rounded.Security);

    val place: SettingsPlace get() = SettingsPlace(category, listOfNotNull(parent, this))
}

@Composable
private fun CategoryFolderGroup(
    category: SettingsCategory,
    onOpen: (SettingsSubPage) -> Unit,
) {
    val pages = SettingsSubPage.entries.filter { it.category == category && it.parent == null }
    pages.groupBy { it.groupKey }.forEach { (groupKey, group) ->
        SettingsGroup(
            title = groupKey?.let { str(it) },
            items = group.map { page ->
                { shape ->
                    SettingsItem(
                        shape = shape,
                        title = str(page.titleKey),
                        subtitle = page.subtitleKey?.let { str(it) },
                        icon = page.icon,
                        onClick = { onOpen(page) },
                    )
                }
            },
        )
    }
}

@Composable
private fun SettingsPageContent(
    location: SettingsPlace,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    onOpen: (SettingsSubPage) -> Unit,
) {
    when (location.subPage) {
        null -> when (location.category) {
            SettingsCategory.GENERAL -> GeneralSettingsPage()
            SettingsCategory.CREDITS -> CreditsContent(Modifier.fillMaxSize())
            else -> {
                CategoryFolderGroup(location.category, onOpen)
                if (location.category == SettingsCategory.PERFORMANCE) PerformanceRestartNotice(showHint = false)
            }
        }
        // Appearance
        SettingsSubPage.THEMES -> ThemeColorsPage()
        SettingsSubPage.MY_THEMES -> MyThemesPage()
        SettingsSubPage.WALLPAPER -> WallpaperPage()
        SettingsSubPage.DISPLAY -> DisplaySettingsPage()
        SettingsSubPage.COVERS -> CoversSettingsPage()
        SettingsSubPage.PET -> com.alananasss.kittytune.ui.pet.PetSettingsScreen(onBackClick = { SettingsNavigation.up() })

        // Home and navigation
        SettingsSubPage.HOME_SCREEN -> HomeScreenSettingsPage(onOpenCustomizer = { navController.navigate("home_design") })
        SettingsSubPage.LEFT_PANEL -> LeftPanelSettingsPage()
        SettingsSubPage.RIGHT_PANEL -> RightPanelSettingsPage()

        // Player and lyrics
        SettingsSubPage.PLAYER -> PlayerDesignSettingsPage(playerViewModel)
        SettingsSubPage.MINI_PLAYER -> MiniPlayerSettingsPage()
        SettingsSubPage.LYRICS -> LyricsSettingsScreen(
            playerViewModel = playerViewModel,
            page = LyricsSettingsPage.OVERVIEW,
            onOpenPage = { page ->
                when (page) {
                    LyricsSettingsPage.FULLSCREEN -> onOpen(SettingsSubPage.LYRICS_FULLSCREEN)
                    LyricsSettingsPage.CENTRAL -> onOpen(SettingsSubPage.LYRICS_CENTRAL)
                    LyricsSettingsPage.SIDEBAR -> onOpen(SettingsSubPage.LYRICS_SIDEBAR)
                    else -> Unit
                }
            },
        )
        SettingsSubPage.LYRICS_FULLSCREEN -> LyricsSettingsScreen(playerViewModel = playerViewModel, page = LyricsSettingsPage.FULLSCREEN)
        SettingsSubPage.LYRICS_CENTRAL -> LyricsSettingsScreen(playerViewModel = playerViewModel, page = LyricsSettingsPage.CENTRAL)
        SettingsSubPage.LYRICS_SIDEBAR -> LyricsSettingsScreen(playerViewModel = playerViewModel, page = LyricsSettingsPage.SIDEBAR)
        SettingsSubPage.LYRICS_SOURCES -> LyricsSettingsScreen(playerViewModel = playerViewModel, page = LyricsSettingsPage.SOURCES)
        SettingsSubPage.TRANSLATION -> TranslationSettingsPage(playerViewModel)

        // Playback and sound
        SettingsSubPage.AUDIO_PLAYBACK -> AudioPlaybackPage(playerViewModel)
        SettingsSubPage.AUDIO_QUALITY -> AudioQualityPage(playerViewModel)
        SettingsSubPage.AUDIO_TRANSITIONS -> AudioTransitionsPage(playerViewModel)
        SettingsSubPage.AUDIO_KARAOKE -> KaraokeSettingsPage(playerViewModel)
        SettingsSubPage.AUDIO_SLEEP_TIMER -> AudioSleepTimerPage()

        // Performance subpages
        SettingsSubPage.PERFORMANCE_PRESETS -> PerformancePresetsPage()
        SettingsSubPage.PERFORMANCE_GRAPHICS -> PerformanceGraphicsPage()
        SettingsSubPage.PERFORMANCE_CACHES -> PerformanceCachesPage()

        // Accounts and sources
        SettingsSubPage.SOURCES_SERVICES -> SourcesServicesPage(navController)
        SettingsSubPage.SOURCES_ORDER -> SourcesOrderPage(navController)
        SettingsSubPage.SOURCES_DISCORD -> DiscordSettingsScreen(playerViewModel)
        SettingsSubPage.SOURCES_DRM -> DrmSettingsSection()

        // Content and privacy
        SettingsSubPage.CONTENT_FILTER -> ContentFilterSettingsPage()
        SettingsSubPage.CONTENT_RESULTS -> SearchResultsSettingsPage()
        SettingsSubPage.PRIVACY_ACCOUNT -> com.alananasss.kittytune.ui.account.AccountPrivacyPage(
            onOpenProfile = { playerViewModel.navigateToPlaylistId = "profile:$it" },
            onOpenNotifications = { navController.navigate("notifications") },
        )
        SettingsSubPage.PRIVACY_HISTORY -> HistorySettingsPage()
        SettingsSubPage.PRIVACY_TELEMETRY -> TelemetrySettingsPage()
        SettingsSubPage.SHARING_LINKS -> SharingLinksPage()

        // Storage subpages
        SettingsSubPage.STORAGE_CACHE -> StorageCachePage()
        SettingsSubPage.STORAGE_DOWNLOADS -> StorageDownloadsPage()
        SettingsSubPage.STORAGE_LOCAL_FILES -> LocalMediaSettingsScreen(onBackClick = null)
        SettingsSubPage.STORAGE_BACKUP -> StorageBackupPage()

        // Sync subpages
        SettingsSubPage.SYNC_DEVICES -> SyncDevicesPage()
        SettingsSubPage.SYNC_OPTIONS -> SyncOptionsPage()
        SettingsSubPage.SYNC_ADVANCED -> SyncAdvancedPage()

        // Network subpages
        SettingsSubPage.NETWORK_PROXY -> ProxySettingsScreen(onBackClick = null)
        SettingsSubPage.NETWORK_ZAPRET -> ZapretSection()
    }
}

/** The right pane: a title row with search field, with a back arrow on sub-pages, over the page's own scrolling content. */
@Composable
private fun SettingsPane(
    location: SettingsPlace,
    highlight: SettingsHighlight?,
    title: String,
    onBack: (() -> Unit)?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    showsSearchField: Boolean,
    isScrollable: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(
                    start = if (onBack != null && searchQuery.isEmpty()) 4.dp else 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = 6.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null && searchQuery.isEmpty()) {
                IconButton(shapes = IconButtonDefaults.shapes(), onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str("btn_back"))
                }
            }
            Text(
                if (searchQuery.isNotBlank()) str("settings_search_results") else title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            AnimatedVisibility(
                visible = showsSearchField,
                enter = expandIn(expandFrom = Alignment.CenterEnd) + fadeIn(),
                exit = shrinkOut(shrinkTowards = Alignment.CenterEnd) + fadeOut(),
            ) {
                Row {
                    Spacer(Modifier.width(16.dp))
                    SettingsSearchField(searchQuery, onSearchQueryChange, Modifier.width(320.dp))
                }
            }
        }
        SettingsHighlightScope(highlight) {
            if (isScrollable) {
                com.alananasss.kittytune.ui.common.ScrollableColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = key(location) { rememberScrollState() },
                    contentPadding = PaddingValues(bottom = 80.dp),
                    content = content,
                )
            } else {
                Column(Modifier.fillMaxSize(), content = content)
            }
        }
    }
}

/** The settings search: a pill-shaped field that clears on Escape or with its own close button. */
@Composable
private fun SettingsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    com.alananasss.kittytune.ui.common.AppSearchField(
        query = query,
        onQueryChange = onQueryChange,
        placeholder = str("search_settings_hint"),
        modifier = modifier,
    )
}

/**
 * The categories. Wide, a list of labelled rows on Material's navigation-drawer pill; narrow, a rail of icons
 * with their labels underneath, so every category stays one click away at any window width.
 */
@Composable
private fun CategoryList(
    selected: SettingsCategory,
    isWide: Boolean,
    onSelect: (SettingsCategory) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
) {
    Column(
        Modifier.width(if (isWide) 240.dp else 92.dp).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (isWide) {
            // Above the title, in the column the eye and the pointer are already in. At the far right of the
            // pane it was the one control on the page that meant travelling away from everything else
            // (issue #66).
            SettingsSearchField(
                searchQuery,
                onSearchQueryChange,
                Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            Text(
                str("settings_title"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 18.dp),
            )
        } else {
            Spacer(Modifier.height(12.dp))
        }
        // Scrolls on a short window, so the last categories stay reachable above the credits.
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            listedCategories.forEach { entry ->
                CategoryItem(
                    label = str(entry.titleKey),
                    icon = entry.icon,
                    isSelected = entry == selected,
                    isWide = isWide,
                    onClick = { onSelect(entry) },
                )
            }
        }
        CategoryItem(
            label = str(SettingsCategory.CREDITS.titleKey),
            icon = SettingsCategory.CREDITS.icon,
            isSelected = selected == SettingsCategory.CREDITS,
            isWide = isWide,
            onClick = { onSelect(SettingsCategory.CREDITS) },
        )
    }
}

@Composable
private fun CategoryItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    isWide: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val container = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isSelected,
        selectedColor = MaterialTheme.colorScheme.secondaryContainer,
        unselectedColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0f),
        label = "categoryPill",
    )
    val content = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(if (isWide) 28.dp else 16.dp),
        color = container,
        contentColor = content,
        interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().pressScale(interaction),
    ) {
        if (isWide) {
            Row(
                Modifier.height(52.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Column(
                Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(4.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Where music comes from that is not SoundCloud's stream: an import, a borrowed catalogue, and the disk.
 *
 * The three were three separate headings on the old page, and they are one question. The Yandex token sits here
 * rather than under a "sources" of its own because that is all it is — a credential the user brings so their
 * catalogue can be read. Nothing here unlocks playback: Yandex serves audio only through a signing scheme lifted
 * out of their own client, which is not something to reproduce, so a Yandex hit always plays from wherever else
 * the song exists (issue #33).
 */
@Composable
private fun SourcesServicesPage(navController: NavController) {
    val prefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    val disabledProviders = prefs.getDisabledAudioProviders()
    val disabledSuffix = str("provider_disabled_suffix")

    val qobuzDisabled = com.alananasss.kittytune.audio.providers.AudioProviderOrderItem.QOBUZ in disabledProviders
    val tidalDisabled = com.alananasss.kittytune.audio.providers.AudioProviderOrderItem.TIDAL in disabledProviders
    val deezerDisabled = com.alananasss.kittytune.audio.providers.AudioProviderOrderItem.DEEZER in disabledProviders

    val qobuzInstances = prefs.getQobuzCustomInstances().split("\n").filter { it.isNotBlank() }
    val baseQobuzSubtitle = if (qobuzInstances.isEmpty() || prefs.getQobuzCustomInstances() == com.alananasss.kittytune.audio.providers.qobuz.QobuzAudioProvider.DEFAULT_INSTANCE) {
        "${prefs.getQobuzCountry()} • ${str("qobuz_custom_instances_desc_default")}"
    } else {
        "${prefs.getQobuzCountry()} • ${str("qobuz_custom_instances_desc_custom", qobuzInstances.size)}"
    }
    val qobuzSubtitle = if (qobuzDisabled) "$disabledSuffix • $baseQobuzSubtitle" else baseQobuzSubtitle

    val tidalQuality = prefs.getTidalAudioQuality()
    val baseTidalSubtitle = when (tidalQuality) {
        com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality.AAC_320 -> str("tidal_quality_aac_320")
        com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality.FLAC -> str("tidal_quality_flac")
        com.alananasss.kittytune.audio.providers.tidal.TidalAudioQuality.HI_RES_LOSSLESS -> str("tidal_quality_hires")
    }
    val tidalSubtitle = if (tidalDisabled) "$disabledSuffix • $baseTidalSubtitle" else baseTidalSubtitle

    val deezerQuality = prefs.getDeezerAudioQuality()
    val baseDeezerSubtitle = when (deezerQuality) {
        com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality.FLAC_24 -> str("deezer_quality_flac_hires")
        com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality.FLAC -> str("deezer_quality_flac")
        com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality.MP3_320 -> str("deezer_quality_mp3_320")
        com.alananasss.kittytune.audio.providers.deezer.DeezerAudioQuality.MP3_128 -> str("deezer_quality_mp3_128")
    }
    val deezerSubtitle = if (deezerDisabled) "$disabledSuffix • $baseDeezerSubtitle" else baseDeezerSubtitle

    var showYandexTokenDialog by remember { mutableStateOf(false) }
    val yandexConnected = com.alananasss.kittytune.data.yandex.YandexMusicClient.isConnected
    val soundCloudSignedIn = !com.alananasss.kittytune.data.TokenManager.isGuestMode() &&
        !com.alananasss.kittytune.data.TokenManager.getAccessToken().isNullOrBlank()
    val highlight = LocalSettingsHighlight.current
    LaunchedEffect(highlight) {
        if (highlight?.key == "pref_yandex_token") showYandexTokenDialog = true
    }
    if (showYandexTokenDialog) YandexTokenDialog(onDismiss = { showYandexTokenDialog = false })

    SettingsGroup(
        title = str("sources_services_title"),
        items = listOf(
            { shape ->
                ServiceRow(
                    shape = shape,
                    name = "SoundCloud",
                    subtitle = str(if (soundCloudSignedIn) "sources_signed_in" else "sources_guest"),
                    iconRes = com.alananasss.kittytune.R.drawable.ic_logo_soundcloud,
                    isConnected = soundCloudSignedIn,
                    highlightKey = "sources_soundcloud",
                    onClick = { navController.navigate("profile") },
                )
            },
            { shape ->
                ServiceRow(shape, "Qobuz", qobuzSubtitle, com.alananasss.kittytune.R.drawable.ic_logo_qobuz, isConnected = !qobuzDisabled) {
                    navController.navigate("qobuz_settings")
                }
            },
            { shape ->
                ServiceRow(shape, "TIDAL", tidalSubtitle, com.alananasss.kittytune.R.drawable.ic_logo_tidal, isConnected = !tidalDisabled) {
                    navController.navigate("tidal_settings")
                }
            },
            { shape ->
                ServiceRow(shape, "Deezer", deezerSubtitle, com.alananasss.kittytune.R.drawable.ic_logo_deezer, isConnected = !deezerDisabled) {
                    navController.navigate("deezer_settings")
                }
            },
            { shape ->
                ServiceRow(
                    shape = shape,
                    name = str("sources_yandex"),
                    subtitle = str(if (yandexConnected) "pref_yandex_token_sub" else "yandex_not_connected"),
                    iconRes = null,
                    isConnected = yandexConnected,
                    highlightKey = "sources_yandex",
                    onClick = { showYandexTokenDialog = true },
                )
            },
        ),
    )
}

@Composable
private fun SourcesOrderPage(navController: NavController) {
    val prefs = remember { com.alananasss.kittytune.data.local.PlayerPreferences() }
    var youtubeFallback by remember { mutableStateOf(prefs.getYouTubeFallbackEnabled()) }
    val order = prefs.getAudioProviderOrder()
    val disabledProviders = prefs.getDisabledAudioProviders()
    val disabledSuffix = str("provider_disabled_suffix")
    val orderSummary = order.joinToString(", ") { item ->
        val name = when (item) {
            com.alananasss.kittytune.audio.providers.AudioProviderOrderItem.QOBUZ -> "Qobuz"
            com.alananasss.kittytune.audio.providers.AudioProviderOrderItem.TIDAL -> "TIDAL"
            com.alananasss.kittytune.audio.providers.AudioProviderOrderItem.DEEZER -> "Deezer"
            com.alananasss.kittytune.audio.providers.AudioProviderOrderItem.YOUTUBE_MUSIC -> "YouTube Music"
            com.alananasss.kittytune.audio.providers.AudioProviderOrderItem.SOUNDCLOUD -> "SoundCloud"
        }
        if (item in disabledProviders) "$name $disabledSuffix" else name
    }

    SettingsGroup(
        title = str("sources_playback_title"),
        items = listOf(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("provider_order"),
                    highlightKey = "provider_order",
                    subtitle = orderSummary,
                    icon = Icons.Rounded.SwapVert,
                    onClick = { navController.navigate("provider_order") },
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_youtube_fallback"),
                    subtitle = str("pref_youtube_fallback_sub"),
                    icon = Icons.Rounded.SmartDisplay,
                    hasSwitch = true,
                    switchState = youtubeFallback,
                    onSwitchChange = {
                        youtubeFallback = it
                        prefs.setYouTubeFallbackEnabled(it)
                    },
                    highlightKey = "pref_youtube_fallback",
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("music_import_title"),
                    highlightKey = "music_import_title",
                    subtitle = str("music_import_settings_subtitle"),
                    icon = Icons.Rounded.ImportExport,
                    onClick = { navController.navigate("music_import") },
                )
            },
        ),
    )
}

/**
 * Where the Yandex Music token is pasted (issue #33).
 *
 * ## Why a paste box and not a sign-in button
 *
 * "Possibilité de se connecter via le web aussi ?" — and the honest answer is not yet. A browser sign-in needs
 * a registered Yandex application's id and secret, and the only ones lying around belong to other projects.
 * Shipping somebody else's OAuth client is the same objection as shipping Apple's developer token out of their
 * APK, so this asks for the token instead, which is what their own API documentation describes and what every
 * third-party client does.
 *
 * The link goes to that documentation. If a Yandex application is ever registered for KittyTune, filling in
 * `YandexMusicClient.OAUTH_CLIENT_ID` turns this dialog into a sign-in button and nothing else has to change.
 *
 * The field is masked while it is at rest and legible while it is being typed, because a token is a password
 * that people paste and then need to check they pasted correctly.
 */
@Composable
private fun YandexTokenDialog(onDismiss: () -> Unit) {
    val client = com.alananasss.kittytune.data.yandex.YandexMusicClient
    var value by remember { mutableStateOf(client.token.orEmpty()) }
    var reveal by remember { mutableStateOf(false) }

    com.alananasss.kittytune.core.BackHandler(onBack = onDismiss)
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(str("pref_yandex_token"), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    str("pref_yandex_token_sub"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))

                androidx.compose.material3.OutlinedTextField(
                    value = value,
                    onValueChange = { value = it.trim() },
                    singleLine = true,
                    label = { Text(str("pref_yandex_token"), Modifier.settingHighlight("pref_yandex_token")) },
                    visualTransformation =
                        if (reveal) androidx.compose.ui.text.input.VisualTransformation.None
                        else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(shapes = IconButtonDefaults.shapes(), onClick = { reveal = !reveal }) {
                            Icon(
                                if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().trackTextInput(),
                )

                Spacer(Modifier.height(8.dp))
                TextButton(shapes = ButtonDefaults.shapes(),
                    onClick = {
                        com.alananasss.kittytune.core.openUrl(com.alananasss.kittytune.data.yandex.YandexMusicClient.TOKEN_HELP_URL)
                    }
                ) { Text(str("pref_yandex_token_get")) }

                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(shapes = ButtonDefaults.shapes(),
                        onClick = {
                            client.token = null
                            value = ""
                            onDismiss()
                        }
                    ) { Text(str("pref_yandex_token_clear")) }
                    TextButton(shapes = ButtonDefaults.shapes(),
                        onClick = {
                            client.token = value
                            onDismiss()
                        }
                    ) { Text(str("btn_save")) }
                }
            }
        }
    }
}


/** A service in the sources list: its logo, what state it is in, and a "connected" mark. */
@Composable
private fun ServiceRow(
    shape: androidx.compose.ui.graphics.Shape,
    name: String,
    subtitle: String,
    iconRes: String?,
    isConnected: Boolean,
    highlightKey: String? = null,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = shape,
        modifier = Modifier.fillMaxWidth().settingHighlight(highlightKey, shape),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    if (iconRes != null) {
                        Icon(com.alananasss.kittytune.ui.common.appPainterResource(iconRes), contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
                    } else {
                        Text(name.take(1), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(12.dp))
            Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = if (isConnected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Text(
                    str(if (isConnected) "sources_connected" else "sources_connect"),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isConnected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
