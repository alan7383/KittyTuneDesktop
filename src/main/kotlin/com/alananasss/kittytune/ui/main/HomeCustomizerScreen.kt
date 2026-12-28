@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.LikeRepository
import com.alananasss.kittytune.data.local.HomeBuiltInSection
import com.alananasss.kittytune.data.local.HomeFeedDensity
import com.alananasss.kittytune.data.local.HomeHeroConfig
import com.alananasss.kittytune.data.local.HomeHeroStyle
import com.alananasss.kittytune.data.local.HomeLayoutConfig
import com.alananasss.kittytune.data.local.HomeLayoutResolver
import com.alananasss.kittytune.data.local.HomeNewSectionsPlacement
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.canonicalHomeSectionKey
import com.alananasss.kittytune.data.local.isSoundCloudDynamicKey
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.getSettingsShape
import com.alananasss.kittytune.ui.home.HomeLayout
import com.alananasss.kittytune.ui.home.HomeSection
import com.alananasss.kittytune.ui.home.HomeViewModel
import com.alananasss.kittytune.ui.home.SectionType
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.theme.animatePaletteColor
import com.alananasss.kittytune.utils.SoundCloudLocalizationUtils
import sh.calvin.reorderable.ReorderableColumn

internal enum class HomeCustomizerTab { HEADER, LAYOUT, CARDS }

@Immutable
internal data class HomeCustomizerSectionItem(
    val key: String,
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val isSoundCloud: Boolean,
    val isBuiltIn: Boolean,
    val isFeatureCard: Boolean,
    val isCurrentlyLoaded: Boolean,
    val isVisible: Boolean,
    val suppressedByMasterToggle: Boolean = false,
)

@Immutable
internal data class HomeBuiltInToggles(
    val showMyWave: Boolean = HomeBuiltInSection.MY_WAVE.defaultVisible,
    val showCharts: Boolean = HomeBuiltInSection.CHARTS.defaultVisible,
    val showListeningStats: Boolean = HomeBuiltInSection.LISTENING_STATS.defaultVisible,
    val showYourMix: Boolean = HomeBuiltInSection.YOUR_MIX.defaultVisible,
) {
    val isDefault: Boolean
        get() = showMyWave == HomeBuiltInSection.MY_WAVE.defaultVisible &&
            showCharts == HomeBuiltInSection.CHARTS.defaultVisible &&
            showListeningStats == HomeBuiltInSection.LISTENING_STATS.defaultVisible &&
            showYourMix == HomeBuiltInSection.YOUR_MIX.defaultVisible
}

/**
 * Dedicated full-screen Home page customizer styled after ii-p3drovfx's `settings-expressive`
 * and Material 3 Expressive surface ladder.
 */
@Composable
internal fun HomeCustomizerScreen(
    homeViewModel: HomeViewModel,
    playerViewModel: PlayerViewModel,
    initialTab: HomeCustomizerTab = HomeCustomizerTab.HEADER,
) {
    val prefs = remember { PlayerPreferences() }
    val heroConfig by prefs.homeHeroConfigFlow().collectAsState(initial = prefs.getHomeHeroConfig())
    val layoutConfig by prefs.homeLayoutConfigFlow().collectAsState(initial = prefs.getHomeLayoutConfig())
    val showMyWave by prefs.showHomeMyWaveFlow().collectAsState(initial = prefs.getShowHomeMyWave())
    val showCharts by prefs.showHomeChartsFlow().collectAsState(initial = prefs.getShowHomeCharts())
    val showListeningStats by prefs.showHomeListeningStatsFlow().collectAsState(initial = prefs.getShowHomeListeningStats())
    val showYourMix by prefs.showHomeYourMixFlow().collectAsState(initial = prefs.getShowHomeYourMix())
    val history by homeViewModel.historyFlow.collectAsState(initial = emptyList())
    val homeClips by com.alananasss.kittytune.data.artist.ArtistClips.homeClips.collectAsState()
    val likedTracks by LikeRepository.likedTracks.collectAsState()

    val toggles = HomeBuiltInToggles(showMyWave, showCharts, showListeningStats, showYourMix)
    val user = homeViewModel.userProfile ?: playerViewModel.currentUser
    val guestLabel = str("guest_user")
    val likedLabel = str("lib_liked_tracks")
    val currentTrack = playerViewModel.currentTrack

    val previewData = remember(user, likedTracks.size, currentTrack, playerViewModel.isPlaying, guestLabel, likedLabel) {
        HomeHeroData(
            username = user?.username?.takeIf { it.isNotBlank() } ?: guestLabel,
            avatarUrl = user?.avatarUrl?.takeUnless { it.isDefaultAvatar() }.getHighResAvatarUrl(),
            bannerUrl = user?.bannerUrl,
            verified = user?.verified == true,
            shortcuts = sampleHeroShortcuts(likedLabel),
            likedCount = likedTracks.size,
            currentTrackTitle = currentTrack?.title?.takeIf { it.isNotBlank() },
            currentTrackArtwork = currentTrack?.fullResArtwork,
            isPlaying = playerViewModel.isPlaying,
        )
    }

    val liveShelves = remember(homeViewModel.homeSections.toList()) {
        homeViewModel.homeSections.filter { it.layout != HomeLayout.SHORTCUTS }
    }
    val hasHistory = remember(history) {
        history.any { it.id != "playlist:0" && !it.title.equals("history", ignoreCase = true) }
    }

    val hasUpload = com.alananasss.kittytune.ui.studio.hasLatestUpload(playerViewModel)
    val builtInMeta = listOf(
        HomeBuiltInSection.MY_WAVE to Triple(str("wave_title"), str("pref_home_my_wave_desc"), Icons.Rounded.Waves),
        HomeBuiltInSection.CONTINUE to Triple(str("home_continue"), str("home_customizer_continue_desc"), Icons.Rounded.History),
        HomeBuiltInSection.LATEST_UPLOAD to Triple(str("studio_latest_upload"), str("home_customizer_upload_desc"), Icons.Rounded.CloudUpload),
        HomeBuiltInSection.LISTENING_STATS to Triple(str("listening_stats_title"), str("pref_home_listening_stats_desc"), Icons.Rounded.BarChart),
        HomeBuiltInSection.CHARTS to Triple(str("pref_home_charts"), str("pref_home_charts_desc"), Icons.Rounded.Leaderboard),
        HomeBuiltInSection.HOME_CLIPS to Triple(str("home_clips_title"), str("home_customizer_clips_desc"), Icons.Rounded.PlayCircle),
        HomeBuiltInSection.FROM_ARTISTS to Triple(str("home_from_your_artists"), str("home_customizer_artists_desc"), Icons.Rounded.NewReleases),
        HomeBuiltInSection.YOUR_MIX to Triple(str("mix_title"), str("pref_home_your_mix_desc"), Icons.Rounded.AutoAwesome),
    )
    val dynamicBadge = str("home_customizer_source_sc")
    val appBadge = str("home_customizer_source_app")
    val emptyHint = str("home_customizer_empty_now")
    val absentHint = str("home_customizer_absent_now")

    val allItems = remember(
        liveShelves, layoutConfig, toggles, hasHistory, homeClips.size, homeViewModel.artistReleases.size,
        dynamicBadge, appBadge, emptyHint, absentHint,
    ) {
        buildDesktopCustomizerItems(
            builtInMeta = builtInMeta,
            liveShelves = liveShelves,
            layoutConfig = layoutConfig,
            toggles = toggles,
            hasHistory = hasHistory,
            hasClips = homeClips.isNotEmpty(),
            hasUpload = hasUpload,
            hasArtistReleases = homeViewModel.artistReleases.isNotEmpty(),
            emptyHint = emptyHint,
            absentHint = absentHint,
        )
    }

    // Keep last-seen titles refreshed for any remembered dynamic keys.
    LaunchedEffect(liveShelves, layoutConfig.order, layoutConfig.hidden) {
        if (layoutConfig.order.isEmpty() && layoutConfig.hidden.isEmpty()) return@LaunchedEffect
        val liveLabels = liveShelves.associate { s ->
            canonicalHomeSectionKey(s.urn, s.id, s.title) to SoundCloudLocalizationUtils.localizeSectionTitle(s.title)
        }.filterValues { it.isNotBlank() }
        val updated = HomeLayoutResolver.pruneAndRememberLabels(layoutConfig, liveLabels)
        if (updated != layoutConfig) prefs.setHomeLayoutConfig(updated)
    }

    HomeCustomizerContent(
        heroConfig = heroConfig,
        layoutConfig = layoutConfig,
        toggles = toggles,
        previewData = previewData,
        items = allItems,
        isRefreshing = homeViewModel.isRefreshing,
        initialTab = initialTab,
        onHeroConfigChange = { prefs.setHomeHeroConfig(it) },
        onLayoutConfigChange = { prefs.setHomeLayoutConfig(it) },
        onToggleBuiltIn = { section, enabled ->
            when (section) {
                HomeBuiltInSection.MY_WAVE -> prefs.setShowHomeMyWave(enabled)
                HomeBuiltInSection.CHARTS -> prefs.setShowHomeCharts(enabled)
                HomeBuiltInSection.LISTENING_STATS -> prefs.setShowHomeListeningStats(enabled)
                HomeBuiltInSection.YOUR_MIX -> prefs.setShowHomeYourMix(enabled)
                else -> {
                    val nextHidden = if (enabled) layoutConfig.hidden - section.key else layoutConfig.hidden + section.key
                    prefs.setHomeLayoutConfig(layoutConfig.copy(hidden = nextHidden))
                }
            }
        },
        onRefreshFeed = { homeViewModel.refreshData() },
        onResetAll = { prefs.resetHomeCustomization() },
    )
}

internal fun iconForHomeSection(section: HomeSection): ImageVector {
    val urn = section.urn.orEmpty()
    return when (section.layout) {
        HomeLayout.CONTENT_WALL -> if (urn.contains("crew")) Icons.Rounded.Groups else Icons.Rounded.TrendingUp
        HomeLayout.PAIR -> if (urn.contains("favorites")) Icons.Rounded.Favorite else Icons.Rounded.AutoAwesome
        HomeLayout.SPOTLIGHT -> Icons.Rounded.LocalFireDepartment
        HomeLayout.REPOSTS -> Icons.Rounded.Repeat
        HomeLayout.UPDATES -> Icons.Rounded.NewReleases
        HomeLayout.PROMO -> Icons.Rounded.AutoAwesome
        HomeLayout.LIST_PREVIEW -> Icons.Rounded.LibraryMusic
        else -> when (section.type) {
            SectionType.ARTISTS_ROW -> Icons.Rounded.Groups
            SectionType.DISCOVERY_ROW -> Icons.Rounded.Explore
            SectionType.HIGHLIGHT_ROW -> Icons.Rounded.NewReleases
            SectionType.STATIONS_ROW -> if (urn.contains("station")) Icons.Rounded.Radio else Icons.Rounded.LibraryMusic
            SectionType.TRACKS_ROW -> Icons.Rounded.LibraryMusic
        }
    }
}

private fun isBuiltInVisible(section: HomeBuiltInSection, toggles: HomeBuiltInToggles, layout: HomeLayoutConfig): Boolean = when (section) {
    HomeBuiltInSection.MY_WAVE -> toggles.showMyWave
    HomeBuiltInSection.CHARTS -> toggles.showCharts
    HomeBuiltInSection.LISTENING_STATS -> toggles.showListeningStats
    HomeBuiltInSection.YOUR_MIX -> toggles.showYourMix
    else -> section.key !in layout.hidden
}

internal fun buildDesktopCustomizerItems(
    builtInMeta: List<Pair<HomeBuiltInSection, Triple<String, String, ImageVector>>>,
    liveShelves: List<HomeSection>,
    layoutConfig: HomeLayoutConfig,
    toggles: HomeBuiltInToggles,
    hasHistory: Boolean,
    hasClips: Boolean,
    hasUpload: Boolean = true,
    hasArtistReleases: Boolean,
    emptyHint: String,
    absentHint: String,
): List<HomeCustomizerSectionItem> {
    val defaults = ArrayList<HomeCustomizerSectionItem>()
    for ((section, meta) in builtInMeta) {
        val loaded = when (section) {
            HomeBuiltInSection.CONTINUE -> hasHistory
            HomeBuiltInSection.HOME_CLIPS -> hasClips
            HomeBuiltInSection.LATEST_UPLOAD -> hasUpload
            HomeBuiltInSection.FROM_ARTISTS -> hasArtistReleases
            else -> true
        }
        val visible = isBuiltInVisible(section, toggles, layoutConfig)
        defaults += HomeCustomizerSectionItem(
            key = section.key,
            title = meta.first,
            subtitle = if (loaded) meta.second else "$emptyHint · ${meta.second}",
            icon = meta.third,
            isSoundCloud = false,
            isBuiltIn = true,
            isFeatureCard = section.isFeatureCard,
            isCurrentlyLoaded = loaded,
            isVisible = visible,
        )
    }
    val seen = defaults.map { it.key }.toHashSet()
    for (shelf in liveShelves) {
        val key = canonicalHomeSectionKey(shelf.urn, shelf.id, shelf.title)
        if (!seen.add(key)) continue
        val title = SoundCloudLocalizationUtils.localizeSectionTitle(shelf.title)
            .ifBlank { shelf.urn?.substringAfterLast(':')?.replace('-', ' ')?.replaceFirstChar { it.uppercase() } ?: "Section" }
        val isSc = isSoundCloudDynamicKey(key) || shelf.layout != null
        val suppressed = isSc && !layoutConfig.showSoundCloudShelves
        val visible = key !in layoutConfig.hidden && !suppressed
        defaults += HomeCustomizerSectionItem(
            key = key,
            title = title,
            subtitle = SoundCloudLocalizationUtils.localizeSectionSubtitle(shelf.subtitle),
            icon = iconForHomeSection(shelf),
            isSoundCloud = isSc,
            isBuiltIn = false,
            isFeatureCard = shelf.layout == HomeLayout.PROMO || shelf.layout == HomeLayout.SPOTLIGHT,
            isCurrentlyLoaded = true,
            isVisible = visible,
            suppressedByMasterToggle = suppressed,
        )
    }
    val ordered = HomeLayoutResolver.resolveOrder(
        defaults = defaults,
        keyOf = { it.key },
        isSoundCloudOf = { it.isSoundCloud },
        config = layoutConfig,
    ).toMutableList()

    // Append remembered hidden dynamic shelves that SoundCloud isn't currently returning so they can still be restored.
    for (hiddenKey in layoutConfig.hidden) {
        if (hiddenKey !in seen && HomeBuiltInSection.fromKey(hiddenKey) == null) {
            val label = layoutConfig.knownLabels[hiddenKey]
                ?: hiddenKey.substringAfter(':').replace('-', ' ').replace('_', ' ').replaceFirstChar { it.uppercase() }
            ordered += HomeCustomizerSectionItem(
                key = hiddenKey,
                title = label,
                subtitle = absentHint,
                icon = if (isSoundCloudDynamicKey(hiddenKey)) Icons.Rounded.Cloud else Icons.Rounded.LibraryMusic,
                isSoundCloud = isSoundCloudDynamicKey(hiddenKey),
                isBuiltIn = false,
                isFeatureCard = false,
                isCurrentlyLoaded = false,
                isVisible = false,
            )
        }
    }
    return ordered
}

/** Pure, view-model-free customizer surface shared by [HomeCustomizerScreen] and render tests. */
@Composable
internal fun HomeCustomizerContent(
    heroConfig: HomeHeroConfig,
    layoutConfig: HomeLayoutConfig,
    toggles: HomeBuiltInToggles,
    previewData: HomeHeroData,
    items: List<HomeCustomizerSectionItem>,
    isRefreshing: Boolean,
    initialTab: HomeCustomizerTab = HomeCustomizerTab.HEADER,
    onHeroConfigChange: (HomeHeroConfig) -> Unit,
    onLayoutConfigChange: (HomeLayoutConfig) -> Unit,
    onToggleBuiltIn: (HomeBuiltInSection, Boolean) -> Unit,
    onRefreshFeed: () -> Unit,
    onResetAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var activeTab by remember { mutableStateOf(initialTab) }
    var greetingDraft by remember { mutableStateOf(heroConfig.customGreeting) }
    var showResetConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(heroConfig.customGreeting) {
        if (greetingDraft != heroConfig.customGreeting && heroConfig.customGreeting.isEmpty()) {
            greetingDraft = ""
        }
    }

    val visibleItems = remember(items) { items.filter { it.isVisible } }
    val hiddenItems = remember(items) { items.filter { !it.isVisible } }
    val isDefault = heroConfig == HomeHeroConfig.DEFAULT && layoutConfig.isDefault && toggles.isDefault && greetingDraft.isEmpty()
    val styleLabel = str(heroConfig.style.titleKey())
    val summaryText = str("home_customizer_summary", styleLabel, visibleItems.size, hiddenItems.size)

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            icon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
            title = { Text(str("home_customizer_reset_title"), fontWeight = FontWeight.Bold) },
            text = { Text(str("home_customizer_reset_desc")) },
            confirmButton = {
                FilledTonalButton(
                    onClick = {
                        showResetConfirm = false
                        greetingDraft = ""
                        onResetAll()
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                    ),
                ) {
                    Text(str("home_hero_reset"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(str("btn_cancel"))
                }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background),
    ) {
        // Pinned expressive header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(scheme.background)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val badgeShape = rememberMorphingPolygonShape(
                        from = MaterialShapes.Cookie9Sided,
                        to = MaterialShapes.Cookie12Sided,
                        active = activeTab == HomeCustomizerTab.HEADER,
                    )
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(badgeShape)
                            .background(scheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.DashboardCustomize,
                            contentDescription = null,
                            tint = scheme.onSecondaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = str("home_customizer_title"),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!isDefault) {
                        FilledTonalButton(
                            onClick = { showResetConfirm = true },
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.surfaceContainerHigh,
                                contentColor = scheme.onSurface,
                            ),
                            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str("home_hero_reset"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Connected 3-tab group (ii-p3drovfx: show one focused pane at a time)
                ExpressiveConnectedButtonGroup(
                    options = HomeCustomizerTab.entries,
                    selectedOption = activeTab,
                    onOptionSelected = { activeTab = it },
                    fillMaxWidth = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    uncheckedContainerColor = scheme.surfaceContainer,
                    checkedContainerColor = scheme.secondaryContainer,
                    checkedContentColor = scheme.onSecondaryContainer,
                    iconProvider = { tab ->
                        val icon = when (tab) {
                            HomeCustomizerTab.LAYOUT -> Icons.Rounded.ViewAgenda
                            HomeCustomizerTab.HEADER -> Icons.Rounded.Palette
                            HomeCustomizerTab.CARDS -> Icons.Rounded.Tune
                        }
                        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    labelProvider = { tab ->
                        val label = when (tab) {
                            HomeCustomizerTab.LAYOUT -> str("home_customizer_tab_layout")
                            HomeCustomizerTab.HEADER -> str("home_customizer_tab_header")
                            HomeCustomizerTab.CARDS -> str("home_customizer_tab_cards")
                        }
                        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                    },
                    modifier = Modifier.widthIn(max = 540.dp),
                )
            }
        }

        // Scrollable tab pane
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "homeCustomizerTab",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { tab ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(top = 4.dp, bottom = 36.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.fillMaxWidth().widthIn(max = 1040.dp)) {
                    when (tab) {
                        HomeCustomizerTab.LAYOUT -> HomeLayoutTab(
                            heroConfig = heroConfig,
                            layoutConfig = layoutConfig,
                            visibleItems = visibleItems,
                            hiddenItems = hiddenItems,
                            onEditHeader = { activeTab = HomeCustomizerTab.HEADER },
                            onMove = { from, to ->
                                val visibleKeys = visibleItems.map { it.key }
                                val nextOrder = HomeLayoutResolver.moveVisibleKey(
                                    visibleKeys = visibleKeys,
                                    existingOrder = layoutConfig.order,
                                    fromIndex = from,
                                    toIndex = to,
                                )
                                val labels = items.associate { it.key to it.title }
                                onLayoutConfigChange(
                                    HomeLayoutResolver.pruneAndRememberLabels(
                                        layoutConfig.copy(order = nextOrder),
                                        labels,
                                    )
                                )
                            },
                            onHide = { item ->
                                val builtIn = HomeBuiltInSection.fromKey(item.key)
                                if (builtIn != null && builtIn.isFeatureCard) {
                                    onToggleBuiltIn(builtIn, false)
                                } else {
                                    val next = layoutConfig.copy(
                                        hidden = layoutConfig.hidden + item.key,
                                        knownLabels = if (item.isBuiltIn) layoutConfig.knownLabels
                                        else layoutConfig.knownLabels + (item.key to item.title),
                                    )
                                    onLayoutConfigChange(next)
                                }
                            },
                            onShow = { item ->
                                val builtIn = HomeBuiltInSection.fromKey(item.key)
                                if (builtIn != null && builtIn.isFeatureCard) {
                                    onToggleBuiltIn(builtIn, true)
                                } else {
                                    var next = layoutConfig.copy(hidden = layoutConfig.hidden - item.key)
                                    if (item.suppressedByMasterToggle) {
                                        next = next.copy(showSoundCloudShelves = true)
                                    }
                                    onLayoutConfigChange(next)
                                }
                            },
                            onForget = { item ->
                                onLayoutConfigChange(
                                    layoutConfig.copy(
                                        order = layoutConfig.order - item.key,
                                        hidden = layoutConfig.hidden - item.key,
                                        knownLabels = layoutConfig.knownLabels - item.key,
                                    )
                                )
                            },
                            onResetOrder = {
                                onLayoutConfigChange(layoutConfig.copy(order = emptyList()))
                            },
                        )

                        HomeCustomizerTab.HEADER -> HomeHeroCustomizerBody(
                            config = heroConfig,
                            greetingDraft = greetingDraft,
                            previewData = previewData,
                            onConfigChange = onHeroConfigChange,
                            onGreetingDraftChange = { greetingDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        HomeCustomizerTab.CARDS -> HomeCardsAndFeedTab(
                            layoutConfig = layoutConfig,
                            toggles = toggles,
                            isRefreshing = isRefreshing,
                            onToggleBuiltIn = onToggleBuiltIn,
                            onLayoutConfigChange = onLayoutConfigChange,
                            onRefreshFeed = onRefreshFeed,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeLayoutTab(
    heroConfig: HomeHeroConfig,
    layoutConfig: HomeLayoutConfig,
    visibleItems: List<HomeCustomizerSectionItem>,
    hiddenItems: List<HomeCustomizerSectionItem>,
    onEditHeader: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onHide: (HomeCustomizerSectionItem) -> Unit,
    onShow: (HomeCustomizerSectionItem) -> Unit,
    onForget: (HomeCustomizerSectionItem) -> Unit,
    onResetOrder: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val showSidePreview = maxWidth >= 820.dp
        val editorColumn: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                // Pinned Hero row
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = scheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditHeader() }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(heroConfig.avatarShape.toPolygon().toShape())
                                .background(scheme.secondary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.PushPin, contentDescription = null, tint = scheme.onSecondary, modifier = Modifier.size(18.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = str("pref_home_header"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSecondaryContainer,
                            )
                            Text(
                                text = "${str(heroConfig.style.titleKey())} · ${str("home_customizer_pinned_top")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSecondaryContainer.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FilledTonalButton(
                            onClick = onEditHeader,
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = scheme.secondary,
                                contentColor = scheme.onSecondary,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str("home_customizer_edit"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Visible reorderable sections
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = str("home_customizer_visible_title", visibleItems.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = scheme.primary,
                            )
                            Text(
                                text = str("home_customizer_drag_hint"),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        if (layoutConfig.order.isNotEmpty()) {
                            TextButton(
                                onClick = onResetOrder,
                                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                            ) {
                                Text(str("home_customizer_reset_order"))
                            }
                        }
                    }

                    if (visibleItems.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = scheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = str("home_customizer_none_visible"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    } else {
                        ReorderableColumn(
                            list = visibleItems,
                            onSettle = { from, to -> onMove(from, to) },
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
                        ) { index, item, isDragging ->
                            key(item.key) {
                                ReorderableItem {
                                    val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "homeDragElev")
                                    val interaction = remember { MutableInteractionSource() }
                                    val hovered by interaction.collectIsHoveredAsState()
                                    val accent = shelfAccent(index)
                                    val rowColor = animatePaletteColor(
                                        selected = isDragging || hovered,
                                        selectedColor = if (isDragging) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh,
                                        unselectedColor = scheme.surfaceContainer,
                                        animationSpec = tween(120),
                                        label = "homeRowBg",
                                    )
                                    Surface(
                                        shape = if (isDragging) RoundedCornerShape(18.dp) else getSettingsShape(visibleItems.size, index),
                                        color = rowColor,
                                        shadowElevation = elevation,
                                        modifier = Modifier.fillMaxWidth().hoverable(interaction),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 60.dp)
                                                .padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            IconButton(
                                                onClick = {},
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .draggableHandle()
                                                    .pointerHoverIcon(PointerIcon.Hand),
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DragIndicator,
                                                    contentDescription = str("action_reorder"),
                                                    tint = scheme.onSurfaceVariant,
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(accent.shape)
                                                    .background(accent.container),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(item.icon, contentDescription = null, tint = accent.onContainer, modifier = Modifier.size(18.dp))
                                            }
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Text(
                                                        text = item.title,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = scheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false),
                                                    )
                                                    SourceTag(isSoundCloud = item.isSoundCloud)
                                                }
                                                if (!item.subtitle.isNullOrBlank()) {
                                                    Text(
                                                        text = item.subtitle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = scheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            if (hovered || isDragging) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = { onMove(index, index - 1) },
                                                        enabled = index > 0,
                                                        modifier = Modifier.size(32.dp).pointerHoverIcon(PointerIcon.Hand),
                                                    ) {
                                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    }
                                                    IconButton(
                                                        onClick = { onMove(index, index + 1) },
                                                        enabled = index < visibleItems.lastIndex,
                                                        modifier = Modifier.size(32.dp).pointerHoverIcon(PointerIcon.Hand),
                                                    ) {
                                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                            Tip(str("home_customizer_hide")) {
                                                IconButton(
                                                    onClick = { onHide(item) },
                                                    modifier = Modifier.size(34.dp).pointerHoverIcon(PointerIcon.Hand),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.VisibilityOff,
                                                        contentDescription = str("home_customizer_hide"),
                                                        tint = scheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Hidden sections
                if (hiddenItems.isNotEmpty()) {
                    CustomizerSection(title = str("home_customizer_hidden_title", hiddenItems.size)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            hiddenItems.forEachIndexed { idx, item ->
                                Surface(
                                    shape = getSettingsShape(hiddenItems.size, idx),
                                    color = scheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(scheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(item.icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                        }
                                        Column(Modifier.weight(1f).alpha(0.78f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = scheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false),
                                                )
                                                SourceTag(isSoundCloud = item.isSoundCloud)
                                            }
                                            if (!item.subtitle.isNullOrBlank()) {
                                                Text(
                                                    text = item.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (!item.isBuiltIn && !item.isCurrentlyLoaded) {
                                            Tip(str("home_customizer_forget")) {
                                                IconButton(
                                                    onClick = { onForget(item) },
                                                    modifier = Modifier.size(32.dp).pointerHoverIcon(PointerIcon.Hand),
                                                ) {
                                                    Icon(Icons.Rounded.Close, contentDescription = str("home_customizer_forget"), modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                        FilledTonalButton(
                                            onClick = { onShow(item) },
                                            shapes = ButtonDefaults.shapes(),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp).pointerHoverIcon(PointerIcon.Hand),
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(str("home_customizer_show"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showSidePreview) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                editorColumn(Modifier.weight(1f))
                HomeMiniPagePreview(
                    heroConfig = heroConfig,
                    layoutConfig = layoutConfig,
                    visibleItems = visibleItems,
                    modifier = Modifier.width(268.dp),
                )
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                editorColumn(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SourceTag(isSoundCloud: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (isSoundCloud) scheme.tertiaryContainer.copy(alpha = 0.7f) else scheme.secondaryContainer.copy(alpha = 0.7f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = str(if (isSoundCloud) "home_customizer_source_sc" else "home_customizer_source_app"),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.Bold,
            color = if (isSoundCloud) scheme.onTertiaryContainer else scheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}

/** Live stylized miniature wireframe of the entire Home page, updating immediately as you reorder/hide. */
@Composable
private fun HomeMiniPagePreview(
    heroConfig: HomeHeroConfig,
    layoutConfig: HomeLayoutConfig,
    visibleItems: List<HomeCustomizerSectionItem>,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val palette = resolveHeroPalette(heroConfig.accent, scheme)
    val gap = if (layoutConfig.density == HomeFeedDensity.COMPACT) 6.dp else 10.dp
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Text(
                text = str("home_customizer_preview_label"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            )
            // Mini hero
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(scheme.surface)
                    .padding(6.dp),
            ) {
                HeroStyleMiniature(
                    style = heroConfig.style,
                    palette = palette,
                    avatarShape = heroConfig.avatarShape,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Mini visible sections (cap visual count with "+N" pill)
            val shown = visibleItems.take(11)
            shown.forEachIndexed { idx, item ->
                val accent = shelfAccent(idx)
                val blockHeight = when {
                    item.isFeatureCard -> 30.dp
                    item.key == HomeBuiltInSection.CONTINUE.key -> 22.dp
                    else -> 26.dp
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(blockHeight)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (item.isFeatureCard) accent.container.copy(alpha = 0.65f) else scheme.surfaceContainerHigh)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (layoutConfig.showSectionBadges) {
                        Box(
                            Modifier
                                .size(12.dp)
                                .clip(accent.shape)
                                .background(accent.onContainer.copy(alpha = 0.7f)),
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = if (item.isFeatureCard) accent.onContainer else scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!item.isFeatureCard) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            repeat(3) {
                                Box(
                                    Modifier
                                        .size(width = 8.dp, height = 10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(scheme.onSurfaceVariant.copy(alpha = 0.22f)),
                                )
                            }
                        }
                    }
                }
            }
            val extra = visibleItems.size - shown.size
            if (extra > 0) {
                Text(
                    text = str("home_customizer_preview_more", extra),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp),
                )
            }
        }
    }
}

private data class HomeCardTileSpec(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val activePolygon: RoundedPolygon,
    val checked: Boolean,
    val onToggle: (Boolean) -> Unit,
)

@Composable
private fun HomeCardsAndFeedTab(
    layoutConfig: HomeLayoutConfig,
    toggles: HomeBuiltInToggles,
    isRefreshing: Boolean,
    onToggleBuiltIn: (HomeBuiltInSection, Boolean) -> Unit,
    onLayoutConfigChange: (HomeLayoutConfig) -> Unit,
    onRefreshFeed: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        // Feature tiles grid (ii-p3drovfx ColorsFeatureTile pattern)
        CustomizerSection(title = str("pref_home_cards_group_title")) {
            val tiles = listOf(
                HomeCardTileSpec(
                    title = str("wave_title"),
                    description = str("pref_home_my_wave_desc"),
                    icon = Icons.Rounded.Waves,
                    activePolygon = MaterialShapes.Cookie12Sided,
                    checked = toggles.showMyWave,
                    onToggle = { onToggleBuiltIn(HomeBuiltInSection.MY_WAVE, it) },
                ),
                HomeCardTileSpec(
                    title = str("pref_home_charts"),
                    description = str("pref_home_charts_desc"),
                    icon = Icons.Rounded.Leaderboard,
                    activePolygon = MaterialShapes.Sunny,
                    checked = toggles.showCharts,
                    onToggle = { onToggleBuiltIn(HomeBuiltInSection.CHARTS, it) },
                ),
                HomeCardTileSpec(
                    title = str("listening_stats_title"),
                    description = str("pref_home_listening_stats_desc"),
                    icon = Icons.Rounded.BarChart,
                    activePolygon = MaterialShapes.Flower,
                    checked = toggles.showListeningStats,
                    onToggle = { onToggleBuiltIn(HomeBuiltInSection.LISTENING_STATS, it) },
                ),
                HomeCardTileSpec(
                    title = str("mix_title"),
                    description = str("pref_home_your_mix_desc"),
                    icon = Icons.Rounded.AutoAwesome,
                    activePolygon = MaterialShapes.SoftBurst,
                    checked = toggles.showYourMix,
                    onToggle = { onToggleBuiltIn(HomeBuiltInSection.YOUR_MIX, it) },
                ),
                HomeCardTileSpec(
                    title = str("home_continue"),
                    description = str("home_customizer_continue_desc"),
                    icon = Icons.Rounded.History,
                    activePolygon = MaterialShapes.Clover4Leaf,
                    checked = HomeBuiltInSection.CONTINUE.key !in layoutConfig.hidden,
                    onToggle = { onToggleBuiltIn(HomeBuiltInSection.CONTINUE, it) },
                ),
                HomeCardTileSpec(
                    title = str("home_from_your_artists"),
                    description = str("home_customizer_artists_desc"),
                    icon = Icons.Rounded.NewReleases,
                    activePolygon = MaterialShapes.Gem,
                    checked = HomeBuiltInSection.FROM_ARTISTS.key !in layoutConfig.hidden,
                    onToggle = { onToggleBuiltIn(HomeBuiltInSection.FROM_ARTISTS, it) },
                ),
                HomeCardTileSpec(
                    title = str("home_clips_title"),
                    description = str("home_customizer_clips_desc"),
                    icon = Icons.Rounded.PlayCircle,
                    activePolygon = MaterialShapes.Cookie9Sided,
                    checked = HomeBuiltInSection.HOME_CLIPS.key !in layoutConfig.hidden,
                    onToggle = { onToggleBuiltIn(HomeBuiltInSection.HOME_CLIPS, it) },
                ),
                HomeCardTileSpec(
                    title = str("studio_latest_upload"),
                    description = str("home_customizer_upload_desc"),
                    icon = Icons.Rounded.CloudUpload,
                    activePolygon = MaterialShapes.Pentagon,
                    checked = HomeBuiltInSection.LATEST_UPLOAD.key !in layoutConfig.hidden,
                    onToggle = { onToggleBuiltIn(HomeBuiltInSection.LATEST_UPLOAD, it) },
                ),
                HomeCardTileSpec(
                    title = str("home_customizer_sc_shelves"),
                    description = str("home_customizer_sc_shelves_desc"),
                    icon = Icons.Rounded.Cloud,
                    activePolygon = MaterialShapes.Puffy,
                    checked = layoutConfig.showSoundCloudShelves,
                    onToggle = { onLayoutConfigChange(layoutConfig.copy(showSoundCloudShelves = it)) },
                ),
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cols = when {
                    maxWidth >= 900.dp -> 4
                    maxWidth >= 560.dp -> 2
                    else -> 1
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    tiles.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { spec ->
                                HomeExpressiveFeatureTile(spec, Modifier.weight(1f))
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        // Feed display main pane (surfaceContainer slab, 28dp radius)
        CustomizerSection(title = str("home_customizer_feed_display")) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = scheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val sideBySide = maxWidth >= 660.dp
                        val densityBlock: @Composable (Modifier) -> Unit = { m ->
                            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(str("home_customizer_density"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                ExpressiveConnectedButtonGroup(
                                    options = HomeFeedDensity.entries,
                                    selectedOption = layoutConfig.density,
                                    onOptionSelected = { onLayoutConfigChange(layoutConfig.copy(density = it)) },
                                    fillMaxWidth = true,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    uncheckedContainerColor = scheme.surfaceContainerHigh,
                                    checkedContainerColor = scheme.secondaryContainer,
                                    checkedContentColor = scheme.onSecondaryContainer,
                                    labelProvider = { d ->
                                        val label = if (d == HomeFeedDensity.COMFORTABLE) str("home_customizer_density_comfortable") else str("home_customizer_density_compact")
                                        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    },
                                )
                            }
                        }
                        val placementBlock: @Composable (Modifier) -> Unit = { m ->
                            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(str("home_customizer_new_sections"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                ExpressiveConnectedButtonGroup(
                                    options = HomeNewSectionsPlacement.entries,
                                    selectedOption = layoutConfig.newSectionsPlacement,
                                    onOptionSelected = { onLayoutConfigChange(layoutConfig.copy(newSectionsPlacement = it)) },
                                    fillMaxWidth = true,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    uncheckedContainerColor = scheme.surfaceContainerHigh,
                                    checkedContainerColor = scheme.secondaryContainer,
                                    checkedContentColor = scheme.onSecondaryContainer,
                                    labelProvider = { p ->
                                        val label = when (p) {
                                            HomeNewSectionsPlacement.DEFAULT_SPOT -> str("home_customizer_new_default")
                                            HomeNewSectionsPlacement.TOP_OF_FEED -> str("home_customizer_new_top")
                                            HomeNewSectionsPlacement.BOTTOM -> str("home_customizer_new_bottom")
                                        }
                                        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                )
                            }
                        }
                        if (sideBySide) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                densityBlock(Modifier.weight(0.85f))
                                placementBlock(Modifier.weight(1.15f))
                            }
                        } else {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                densityBlock(Modifier.fillMaxWidth())
                                placementBlock(Modifier.fillMaxWidth())
                            }
                        }
                    }

                }
            }
        }

        // Shelf titles: the very same settings rows as the rest of the app
        CustomizerSection(title = str("home_customizer_shelf_titles")) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SettingsItem(
                    shape = getSettingsShape(2, 0),
                    title = str("home_customizer_show_subtitles"),
                    subtitle = str("home_customizer_show_subtitles_desc"),
                    icon = Icons.Rounded.Subtitles,
                    hasSwitch = true,
                    switchState = layoutConfig.showSubtitles,
                    onSwitchChange = { onLayoutConfigChange(layoutConfig.copy(showSubtitles = it)) },
                )
                SettingsItem(
                    shape = getSettingsShape(2, 1),
                    title = str("home_customizer_show_badges"),
                    subtitle = str("home_customizer_show_badges_desc"),
                    icon = Icons.Rounded.AutoAwesome,
                    hasSwitch = true,
                    switchState = layoutConfig.showSectionBadges,
                    onSwitchChange = { onLayoutConfigChange(layoutConfig.copy(showSectionBadges = it)) },
                )
            }
        }

        // Dynamic SoundCloud info & refresh row
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = scheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(38.dp).clip(MaterialShapes.Sunny.toShape()).background(scheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Cloud, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = str("home_customizer_dynamic_note"),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = onRefreshFeed,
                    enabled = !isRefreshing,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str("home_customizer_refresh"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun HomeExpressiveFeatureTile(
    spec: HomeCardTileSpec,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val bg = animatePaletteColor(
        selected = spec.checked,
        selectedColor = scheme.secondaryContainer,
        unselectedColor = scheme.surfaceContainer,
        animationSpec = tween(160),
        label = "homeCardTileBg",
    )
    val fg by animateColorAsState(
        if (spec.checked) scheme.onSecondaryContainer else scheme.onSurface,
        tween(160),
        label = "homeCardTileFg",
    )
    val iconBg by animateColorAsState(
        if (spec.checked) scheme.secondary else scheme.surfaceContainerHighest,
        tween(160),
        label = "homeCardTileIconBg",
    )
    val iconFg by animateColorAsState(
        if (spec.checked) scheme.onSecondary else scheme.onSurfaceVariant,
        tween(160),
        label = "homeCardTileIconFg",
    )
    val iconShape = rememberMorphingPolygonShape(
        from = MaterialShapes.Circle,
        to = spec.activePolygon,
        active = spec.checked,
    )
    Column(
        modifier = modifier
            .height(142.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = ripple()) { spec.onToggle(!spec.checked) }
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier.size(40.dp).clip(iconShape).background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(spec.icon, contentDescription = null, tint = iconFg, modifier = Modifier.size(20.dp))
            }
            HomeCustomizerSwitch(checked = spec.checked, onCheckedChange = null)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = spec.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = spec.description,
                style = MaterialTheme.typography.bodySmall,
                color = fg.copy(alpha = 0.78f),
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
