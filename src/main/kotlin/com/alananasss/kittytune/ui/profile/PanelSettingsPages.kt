package com.alananasss.kittytune.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.InfoPanelHalf
import com.alananasss.kittytune.data.local.LibraryTileIcons
import com.alananasss.kittytune.data.local.MiniPlayerContentMode
import com.alananasss.kittytune.data.local.MiniPlayerControlsSide
import com.alananasss.kittytune.data.local.MiniPlayerStyle
import com.alananasss.kittytune.data.local.MiniPlayerTextAlign
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.SidebarNavEntry
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsGroupTitle
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.common.SettingsSwitch
import com.alananasss.kittytune.ui.common.getSettingsShape
import com.alananasss.kittytune.ui.common.settingHighlight
import com.alananasss.kittytune.ui.library.LibraryTileLook
import com.alananasss.kittytune.ui.library.sharedPlaylistTileLook
import com.alananasss.kittytune.ui.main.SidebarDestinations
import sh.calvin.reorderable.ReorderableColumn
import androidx.compose.material3.IconButtonDefaults

/**
 * Home and navigation → Left panel: how it behaves, which destinations it lists and in what order, and the
 * library's own buttons and tiles.
 */
@Composable
fun LeftPanelSettingsPage() {
    val prefs = remember { PlayerPreferences() }
    var hoverExpand by remember { mutableStateOf(prefs.isSidebarHoverExpandEnabled()) }
    var hiddenLibraryButtons by remember { mutableStateOf(prefs.getHiddenLibraryButtons()) }

    SettingsGroup(
        title = str("settings_group_behaviour"),
        items = listOf { shape ->
            SettingsItem(
                shape = shape,
                title = str("pref_sidebar_hover_expand"),
                subtitle = str("pref_sidebar_hover_expand_sub"),
                hasSwitch = true,
                switchState = hoverExpand,
                onSwitchChange = {
                    hoverExpand = it
                    prefs.setSidebarHoverExpandEnabled(it)
                },
                highlightKey = "pref_sidebar_hover_expand",
            )
        },
    )

    SidebarLayoutEditor(prefs)

    SettingsGroup(
        title = str("customize_section_library"),
        items = listOf(
            PlayerPreferences.LIBRARY_BUTTON_CREATE to "lib_create",
            PlayerPreferences.LIBRARY_BUTTON_HISTORY to "history_title",
        ).map { (key, labelKey) ->
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str(labelKey),
                    highlightKey = labelKey,
                    hasSwitch = true,
                    switchState = key !in hiddenLibraryButtons,
                    onSwitchChange = { shown ->
                        hiddenLibraryButtons = if (shown) hiddenLibraryButtons - key else hiddenLibraryButtons + key
                        prefs.setHiddenLibraryButtons(hiddenLibraryButtons)
                    },
                )
            }
        },
    )

    LibraryTilesEditor(prefs)
}

/**
 * The sidebar's rows below Home: dragged by the handle to reorder, switched off to hide. Home is not listed —
 * it is where the app starts and cannot be moved or hidden.
 */
@Composable
private fun SidebarLayoutEditor(prefs: PlayerPreferences) {
    var layout by remember { mutableStateOf(prefs.getSidebarNavLayout()) }
    fun save(next: List<SidebarNavEntry>) {
        layout = next
        prefs.setSidebarNavLayout(next)
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        SettingsGroupTitle(str("settings_group_sidebar_items"), Modifier.settingHighlight("settings_group_sidebar_items"))
        Text(
            str("sidebar_items_hint"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, bottom = 12.dp)
                .animateContentSize(alignment = Alignment.TopStart),
        )
        ReorderableColumn(
            list = layout,
            onSettle = { from, to -> save(layout.toMutableList().apply { add(to, removeAt(from)) }) },
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.clip(RoundedCornerShape(24.dp)),
        ) { index, entry, isDragging ->
            key(entry.key) {
                ReorderableItem {
                    val destination = SidebarDestinations.ALL[entry.key]
                    val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "dragElevation")
                    Surface(
                        modifier = Modifier.settingHighlight("sidebar_${entry.key}"),
                        shape = if (isDragging) RoundedCornerShape(16.dp) else getSettingsShape(layout.size, index),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = elevation,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 4.dp, end = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(shapes = IconButtonDefaults.shapes(), onClick = {}, modifier = Modifier.draggableHandle()) {
                                Icon(Icons.Rounded.DragIndicator, contentDescription = str("action_reorder"))
                            }
                            if (destination != null) {
                                Icon(
                                    destination.iconSelected,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(16.dp))
                            }
                            Text(
                                destination?.let { str(it.labelKey) } ?: entry.key,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val isLastOn = entry.isVisible && layout.count { it.isVisible } == 1
                            SettingsSwitch(
                                checked = entry.isVisible,
                                onCheckedChange = if (isLastOn) null else { shown ->
                                    save(layout.map { if (it.key == entry.key) it.copy(isVisible = shown) else it })
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The fixed library tiles: whether each is shown, and an optional picture of one's own for it. */
@Composable
private fun LibraryTilesEditor(prefs: PlayerPreferences) {
    var hidden by remember { mutableStateOf(prefs.getHiddenLibraryTiles()) }
    var icons by remember { mutableStateOf(PlayerPreferences.LIBRARY_TILES.associateWith { prefs.getLibraryTileIcon(it) }) }
    /** Set when a picked file turned out not to be an image; cleared by the next attempt. */
    var rejectedFile by remember { mutableStateOf(false) }
    // The tiles follow the palette while the dynamic theme is on; the previews match the library.
    val themed = prefs.getDynamicTheme()
    val scheme = MaterialTheme.colorScheme

    val tiles = listOf(
        LibraryTileLook(PlayerPreferences.LIBRARY_TILE_LIKES, "lib_liked_tracks", Icons.Rounded.Favorite,
            listOf(Color(0xFF7C4DFF), Color(0xFFB388FF)), scheme.primaryContainer, scheme.onPrimaryContainer),
        LibraryTileLook(PlayerPreferences.LIBRARY_TILE_DOWNLOADS, "lib_downloads", Icons.Rounded.DownloadForOffline,
            listOf(Color(0xFF00C853), Color(0xFF69F0AE)), scheme.secondaryContainer, scheme.onSecondaryContainer),
        sharedPlaylistTileLook(scheme),
        LibraryTileLook(PlayerPreferences.LIBRARY_TILE_LOCAL, "lib_local_media", Icons.Rounded.FolderOpen,
            listOf(Color(0xFF0091EA), Color(0xFF40C4FF)), scheme.tertiaryContainer, scheme.onTertiaryContainer),
    )

    SettingsGroup(
        title = str("pref_library_tiles"),
        titleHighlightKey = "pref_library_tiles",
        items = tiles.map { look ->
            { shape ->
                val shown = look.key !in hidden
                Surface(
                    shape = shape,
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().settingHighlight(look.labelKey, shape),
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LibraryTilePreview(
                            iconPath = icons[look.key],
                            icon = look.icon,
                            fill = if (themed) Modifier.background(look.flat) else Modifier.background(Brush.linearGradient(look.gradient)),
                            tint = if (themed) look.onFlat else Color.White,
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(str(look.labelKey), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        IconButton(shapes = IconButtonDefaults.shapes(), onClick = { com.alananasss.kittytune.core.NativeFileDialog.launch {
                            val picked = pickImageFile(str("lib_tile_choose_icon")) ?: return@launch
                            val stored = LibraryTileIcons.import(look.key, picked)
                            rejectedFile = stored == null
                            if (stored != null) {
                                prefs.setLibraryTileIcon(look.key, stored)
                                icons = icons + (look.key to stored)
                            }
                        } }) {
                            Icon(Icons.Outlined.Image, contentDescription = str("lib_tile_choose_icon"), modifier = Modifier.size(20.dp))
                        }
                        if (icons[look.key] != null) {
                            IconButton(shapes = IconButtonDefaults.shapes(), onClick = {
                                LibraryTileIcons.clear(look.key)
                                prefs.setLibraryTileIcon(look.key, null)
                                icons = icons + (look.key to null)
                                rejectedFile = false
                            }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = str("lib_tile_reset_icon"), modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        SettingsSwitch(checked = shown, onCheckedChange = {
                            hidden = if (shown) hidden + look.key else hidden - look.key
                            prefs.setHiddenLibraryTiles(hidden)
                        })
                    }
                }
            }
        },
    )
    if (rejectedFile) {
        Text(
            str("lib_tile_icon_rejected"),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.error,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
    }
}

/** One tile drawn the way the library draws it: the icon, or the imported image, over its fill. */
@Composable
private fun LibraryTilePreview(iconPath: String?, icon: ImageVector, fill: Modifier, tint: Color) {
    val file = iconPath?.let { path -> remember(path) { java.io.File(path) } }
    Box(
        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).then(fill),
        contentAlignment = Alignment.Center,
    ) {
        if (file != null && file.isFile) {
            coil3.compose.AsyncImage(
                model = file,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Asks for an image file, or null when the dialog is dismissed. The filter is a hint the platform may ignore,
 * so the file is still validated afterwards — see [LibraryTileIcons.import].
 */
private suspend fun pickImageFile(title: String): java.io.File? =
    com.alananasss.kittytune.core.NativeFileDialog.openFile(
        title,
        com.alananasss.kittytune.core.NativeFileDialog.FileType(title, listOf("png", "jpg", "jpeg", "webp", "gif", "bmp")),
    )

/** Home and navigation → Right panel: which tabs the now-playing panel has and which half it opens on. */
@Composable
fun RightPanelSettingsPage() {
    val prefs = remember { PlayerPreferences() }
    var hiddenTabs by remember { mutableStateOf(prefs.getHiddenPanelTabs()) }
    var hiddenTrackStats by remember { mutableStateOf(prefs.getHiddenPanelTrackStats()) }
    var infoPanelHalf by remember { mutableStateOf(prefs.getInfoPanelHalf()) }
    var reactionsShown by remember { mutableStateOf(prefs.getPanelReactionsShown()) }
    var freeSupport by remember { mutableStateOf(prefs.getFreeSupportEmoji()) }
    var topFansShown by remember { mutableStateOf(prefs.getPanelTopFansShown()) }
    var badgesShown by remember { mutableStateOf(prefs.getPanelBadgesShown()) }
    var supportShown by remember { mutableStateOf(prefs.getPanelSupportShown()) }
    var showInfoHalfDialog by remember { mutableStateOf(false) }

    val halves = listOf(
        InfoPanelHalf.REMEMBER to str("pref_info_half_remember"),
        InfoPanelHalf.COMMENTS to str("menu_comments"),
        InfoPanelHalf.LYRICS to str("player_lyrics"),
    )
    if (showInfoHalfDialog) {
        ChoiceDialog(
            title = str("pref_info_half"),
            options = halves,
            selected = infoPanelHalf,
            onSelect = {
                infoPanelHalf = it
                prefs.setInfoPanelHalf(it)
            },
            onDismiss = { showInfoHalfDialog = false },
        )
    }

    val allTabs = listOf(
        Triple(PlayerPreferences.PANEL_TAB_TRACK, "detail_track_title", Icons.Rounded.Info),
        Triple(PlayerPreferences.PANEL_TAB_QUEUE, "player_queue", Icons.Rounded.QueueMusic),
        Triple(PlayerPreferences.PANEL_TAB_LYRICS, "player_lyrics", Icons.Rounded.Lyrics),
        Triple(PlayerPreferences.PANEL_TAB_EFFECTS, "player_effects", Icons.Rounded.Tune),
        Triple(PlayerPreferences.PANEL_TAB_DEVICES, "connect_devices", Icons.Rounded.Devices),
    )

    SettingsGroup(
        title = str("panel_tabs_title"),
        titleHighlightKey = "panel_tabs_title",
        items = allTabs.map { (key, labelKey, icon) ->
            { shape ->
                val shown = key !in hiddenTabs
                // Never the last one: a panel with no tabs has nothing to show and no way back.
                val isLastShown = shown && hiddenTabs.size >= allTabs.size - 1
                SettingsItem(
                    shape = shape,
                    title = str(labelKey),
                    highlightKey = "panel_tab_$labelKey",
                    icon = icon,
                    hasSwitch = true,
                    switchState = shown,
                    onSwitchChange = if (isLastShown) null else { value ->
                        hiddenTabs = if (value) hiddenTabs - key else hiddenTabs + key
                        prefs.setHiddenPanelTabs(hiddenTabs)
                    },
                )
            }
        },
    )

    SettingsGroup(
        title = str("panel_track_stats_title"),
        titleHighlightKey = "panel_track_stats_title",
        items = listOf(
            Triple(PlayerPreferences.PANEL_STAT_PLAYS, "detail_stats_plays", Icons.Rounded.PlayArrow),
            Triple(PlayerPreferences.PANEL_STAT_LIKES, "detail_stats_likes", Icons.Rounded.Favorite),
            Triple(PlayerPreferences.PANEL_STAT_REPOSTS, "detail_stats_reposts", Icons.Rounded.Repeat),
            Triple(PlayerPreferences.PANEL_STAT_COMMENTS, "menu_comments", Icons.Rounded.Comment),
            Triple(PlayerPreferences.PANEL_STAT_INFO, "detail_track_title", Icons.Rounded.Info),
        ).map<_, @Composable (androidx.compose.ui.graphics.Shape) -> Unit> { (key, labelKey, icon) ->
            { shape ->
                val shown = key !in hiddenTrackStats
                SettingsItem(
                    shape = shape,
                    title = str(labelKey),
                    highlightKey = "panel_stat_$labelKey",
                    icon = icon,
                    hasSwitch = true,
                    switchState = shown,
                    onSwitchChange = { value ->
                        hiddenTrackStats = if (value) hiddenTrackStats - key else hiddenTrackStats + key
                        prefs.setHiddenPanelTrackStats(hiddenTrackStats)
                    },
                )
            }
        } + listOf<@Composable (androidx.compose.ui.graphics.Shape) -> Unit>(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("top_fans_title"),
                    highlightKey = "top_fans_title",
                    subtitle = str("top_fans_setting_sub"),
                    icon = Icons.Rounded.EmojiEvents,
                    hasSwitch = true,
                    switchState = topFansShown,
                    onSwitchChange = { value ->
                        topFansShown = value
                        prefs.setPanelTopFansShown(value)
                    },
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("badges_title"),
                    highlightKey = "badges_title",
                    subtitle = str("badges_setting_sub"),
                    icon = Icons.Rounded.MilitaryTech,
                    hasSwitch = true,
                    switchState = badgesShown,
                    onSwitchChange = { value ->
                        badgesShown = value
                        prefs.setPanelBadgesShown(value)
                    },
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("support_title"),
                    highlightKey = "support_title",
                    subtitle = str("support_setting_sub"),
                    icon = Icons.Rounded.VolunteerActivism,
                    hasSwitch = true,
                    switchState = supportShown,
                    onSwitchChange = { value ->
                        supportShown = value
                        prefs.setPanelSupportShown(value)
                    },
                )
            },
        ),
    )

    SettingsGroup(
        items = listOf(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("panel_reactions_title"),
                    highlightKey = "panel_reactions_title",
                    subtitle = str("panel_reactions_sub"),
                    hasSwitch = true,
                    switchState = reactionsShown,
                    onSwitchChange = { value ->
                        reactionsShown = value
                        prefs.setPanelReactionsShown(value)
                    },
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("free_support_title"),
                    highlightKey = "free_support_title",
                    subtitle = str("free_support_sub"),
                    hasSwitch = true,
                    switchState = freeSupport,
                    onSwitchChange = { value ->
                        freeSupport = value
                        prefs.setFreeSupportEmoji(value)
                    },
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_info_half"),
                    highlightKey = "pref_info_half",
                    subtitle = halves.first { it.first == infoPanelHalf }.second,
                    onClick = { showInfoHalfDialog = true },
                )
            },
        ),
    )
}

private fun miniPlayerContentModeOptions(): List<Pair<MiniPlayerContentMode, String>> = listOf(
    MiniPlayerContentMode.AUTO to str("mini_player_content_auto"),
    MiniPlayerContentMode.TITLE_AND_ARTIST to str("mini_player_content_title"),
    MiniPlayerContentMode.LYRICS to str("mini_player_content_lyrics"),
    MiniPlayerContentMode.BOTH to str("mini_player_content_both"),
)

private fun miniPlayerContentModeLabel(mode: MiniPlayerContentMode): String =
    miniPlayerContentModeOptions().first { it.first == mode }.second

private fun miniPlayerTextAlignLabel(align: MiniPlayerTextAlign): String = when (align) {
    MiniPlayerTextAlign.START -> str("full_player_align_left")
    MiniPlayerTextAlign.CENTER -> str("full_player_align_centre")
    MiniPlayerTextAlign.END -> str("full_player_align_right")
}

private fun miniPlayerTextAlignIcon(align: MiniPlayerTextAlign): ImageVector = when (align) {
    MiniPlayerTextAlign.START -> Icons.AutoMirrored.Rounded.FormatAlignLeft
    MiniPlayerTextAlign.CENTER -> Icons.Rounded.FormatAlignCenter
    MiniPlayerTextAlign.END -> Icons.AutoMirrored.Rounded.FormatAlignRight
}

private fun miniPlayerControlsSideLabel(side: MiniPlayerControlsSide): String = when (side) {
    MiniPlayerControlsSide.START -> str("full_player_align_left")
    MiniPlayerControlsSide.END -> str("full_player_align_right")
}

/** Player and lyrics → Mini player: the same grouped cards as every other settings page. */
@Composable
fun MiniPlayerSettingsPage() {
    val prefs = remember { PlayerPreferences() }
    val snapshot by Prefs.flow.collectAsState()
    var showContentModeDialog by remember { mutableStateOf(false) }
    val contentMode = remember(snapshot) { prefs.getMiniPlayerContentMode() }
    fun toggle(titleKey: String, checked: Boolean, set: (Boolean) -> Unit): @Composable (androidx.compose.ui.graphics.Shape) -> Unit = { shape ->
        SettingsItem(
            shape = shape,
            title = str(titleKey),
            subtitle = str("${titleKey}_desc"),
            highlightKey = titleKey,
            hasSwitch = true,
            switchState = checked,
            onSwitchChange = set,
        )
    }

    if (showContentModeDialog) {
        ChoiceDialog(
            title = str("mini_player_content_mode"),
            options = miniPlayerContentModeOptions(),
            selected = contentMode,
            onSelect = { prefs.setMiniPlayerContentMode(it) },
            onDismiss = { showContentModeDialog = false },
        )
    }

    val style = remember(snapshot) { prefs.getMiniPlayerStyle() }
    val textAlign = remember(snapshot) { prefs.getMiniPlayerTextAlign() }
    val controlsSide = remember(snapshot) { prefs.getMiniPlayerControlsSide() }
    SettingsGroup(
        title = str("mini_player_section_look"),
        items = buildList {
            add(toggle("mini_player_style_elongated", style == MiniPlayerStyle.ELONGATED) {
                prefs.setMiniPlayerStyle(if (it) MiniPlayerStyle.ELONGATED else MiniPlayerStyle.STANDARD)
            })
            add(toggle("mini_player_transparent_bg", remember(snapshot) { prefs.getMiniPlayerTransparentBg() }) { prefs.setMiniPlayerTransparentBg(it) })
            add(toggle("mini_player_hover_illumination", remember(snapshot) { prefs.getMiniPlayerHoverIllumination() }) { prefs.setMiniPlayerHoverIllumination(it) })
            add { shape ->
                MiniPlayerSegmentedSettingsCard(
                    shape = shape,
                    title = str("mini_player_text_align"),
                    subtitle = str("mini_player_text_align_desc"),
                    highlightKey = "mini_player_text_align",
                    options = MiniPlayerTextAlign.entries,
                    selected = textAlign,
                    onSelect = { prefs.setMiniPlayerTextAlign(it) },
                    labelProvider = ::miniPlayerTextAlignLabel,
                    iconProvider = ::miniPlayerTextAlignIcon,
                )
            }
            if (textAlign == MiniPlayerTextAlign.CENTER) {
                add { shape ->
                    MiniPlayerSegmentedSettingsCard(
                        shape = shape,
                        title = str("mini_player_controls_side"),
                        subtitle = str("mini_player_controls_side_desc"),
                        highlightKey = "mini_player_controls_side",
                        options = MiniPlayerControlsSide.entries,
                        selected = controlsSide,
                        onSelect = { prefs.setMiniPlayerControlsSide(it) },
                        labelProvider = ::miniPlayerControlsSideLabel,
                    )
                }
            }
        },
    )
    SettingsGroup(
        title = str("mini_player_section_content"),
        items = listOf(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("mini_player_content_mode"),
                    highlightKey = "mini_player_content_mode",
                    subtitle = miniPlayerContentModeLabel(contentMode),
                    onClick = { showContentModeDialog = true },
                )
            },
            toggle("mini_player_lyrics_fill", remember(snapshot) { prefs.getMiniPlayerLyricsFill() }) { prefs.setMiniPlayerLyricsFill(it) },
            toggle("mini_player_show_cover", remember(snapshot) { prefs.getMiniPlayerShowCover() }) { prefs.setMiniPlayerShowCover(it) },
            toggle("mini_player_cover_as_background", remember(snapshot) { prefs.getMiniPlayerCoverAsBackground() }) { prefs.setMiniPlayerCoverAsBackground(it) },
            toggle("mini_player_progress_fill", remember(snapshot) { prefs.getMiniPlayerProgressFill() }) { prefs.setMiniPlayerProgressFill(it) },
            toggle("mini_player_show_playback_controls", remember(snapshot) { prefs.getMiniPlayerShowPlaybackControls() }) { prefs.setMiniPlayerShowPlaybackControls(it) },
            toggle("mini_player_show_additional_controls", remember(snapshot) { prefs.getMiniPlayerShowAdditionalControls() }) { prefs.setMiniPlayerShowAdditionalControls(it) },
            toggle("mini_player_show_progress", remember(snapshot) { prefs.getMiniPlayerShowProgress() }) { prefs.setMiniPlayerShowProgress(it) },
        ),
    )
    SettingsGroup(
        title = str("mini_player_section_behaviour"),
        items = listOf(
            toggle("mini_player_controls_on_hover", remember(snapshot) { prefs.getMiniPlayerControlsOnHover() }) { prefs.setMiniPlayerControlsOnHover(it) },
            toggle("mini_player_hover_effect", remember(snapshot) { prefs.getMiniPlayerHoverEffect() }) { prefs.setMiniPlayerHoverEffect(it) },
            toggle("mini_player_blank_when_idle", remember(snapshot) { prefs.getMiniPlayerBlankWhenIdle() }) { prefs.setMiniPlayerBlankWhenIdle(it) },
            toggle("mini_player_over_full_screen", remember(snapshot) { prefs.getMiniPlayerOverFullScreen() }) { prefs.setMiniPlayerOverFullScreen(it) },
        ),
    )
}

/**
 * The mini player's settings in a bounded pane with a visible scrollbar, for the window the mini player's own
 * menu opens.
 */
@Composable
fun MiniPlayerSettingsList(prefs: PlayerPreferences, modifier: Modifier = Modifier) {
    com.alananasss.kittytune.ui.common.ScrollableColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(end = 12.dp),
    ) {
        MiniPlayerSettingsItems(prefs)
    }
}

/** The mini player's settings, grouped into look, content and behaviour. */
@Composable
private fun MiniPlayerSettingsItems(prefs: PlayerPreferences) {
    val prefsSnapshot by Prefs.flow.collectAsState()
    val style = remember(prefsSnapshot) { prefs.getMiniPlayerStyle() }
    val transparentBg = remember(prefsSnapshot) { prefs.getMiniPlayerTransparentBg() }
    val showCover = remember(prefsSnapshot) { prefs.getMiniPlayerShowCover() }
    val showPlayback = remember(prefsSnapshot) { prefs.getMiniPlayerShowPlaybackControls() }
    val showAdditional = remember(prefsSnapshot) { prefs.getMiniPlayerShowAdditionalControls() }
    val controlsOnHover = remember(prefsSnapshot) { prefs.getMiniPlayerControlsOnHover() }
    val hoverEffect = remember(prefsSnapshot) { prefs.getMiniPlayerHoverEffect() }
    val hoverIllumination = remember(prefsSnapshot) { prefs.getMiniPlayerHoverIllumination() }
    val coverAsBackground = remember(prefsSnapshot) { prefs.getMiniPlayerCoverAsBackground() }
    val progressFill = remember(prefsSnapshot) { prefs.getMiniPlayerProgressFill() }
    val showProgress = remember(prefsSnapshot) { prefs.getMiniPlayerShowProgress() }
    val blankWhenIdle = remember(prefsSnapshot) { prefs.getMiniPlayerBlankWhenIdle() }
    val contentMode = remember(prefsSnapshot) { prefs.getMiniPlayerContentMode() }
    val textAlign = remember(prefsSnapshot) { prefs.getMiniPlayerTextAlign() }
    val controlsSide = remember(prefsSnapshot) { prefs.getMiniPlayerControlsSide() }
    val lyricsFill = remember(prefsSnapshot) { prefs.getMiniPlayerLyricsFill() }
    var showContentModeDialog by remember { mutableStateOf(false) }

    if (showContentModeDialog) {
        ChoiceDialog(
            title = str("mini_player_content_mode"),
            options = miniPlayerContentModeOptions(),
            selected = contentMode,
            onSelect = { prefs.setMiniPlayerContentMode(it) },
            onDismiss = { showContentModeDialog = false },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MiniPlayerSectionTitle(str("mini_player_section_look"))
        SwitchRow(
            title = str("mini_player_style_elongated"),
            subtitle = str("mini_player_style_elongated_desc"),
            checked = style == MiniPlayerStyle.ELONGATED,
        ) {
            prefs.setMiniPlayerStyle(if (style == MiniPlayerStyle.ELONGATED) MiniPlayerStyle.STANDARD else MiniPlayerStyle.ELONGATED)
        }
        SwitchRow(str("mini_player_transparent_bg"), transparentBg, str("mini_player_transparent_bg_desc")) {
            prefs.setMiniPlayerTransparentBg(!transparentBg)
        }
        SwitchRow(str("mini_player_hover_illumination"), hoverIllumination, str("mini_player_hover_illumination_desc")) {
            prefs.setMiniPlayerHoverIllumination(!hoverIllumination)
        }
        MiniPlayerSegmentedRow(
            title = str("mini_player_text_align"),
            subtitle = str("mini_player_text_align_desc"),
            options = MiniPlayerTextAlign.entries,
            selected = textAlign,
            onSelect = { prefs.setMiniPlayerTextAlign(it) },
            labelProvider = ::miniPlayerTextAlignLabel,
            iconProvider = ::miniPlayerTextAlignIcon,
        )
        AnimatedVisibility(visible = textAlign == MiniPlayerTextAlign.CENTER) {
            MiniPlayerSegmentedRow(
                title = str("mini_player_controls_side"),
                subtitle = str("mini_player_controls_side_desc"),
                options = MiniPlayerControlsSide.entries,
                selected = controlsSide,
                onSelect = { prefs.setMiniPlayerControlsSide(it) },
                labelProvider = ::miniPlayerControlsSideLabel,
            )
        }

        MiniPlayerSectionTitle(str("mini_player_section_content"))
        ChoiceRow(
            title = str("mini_player_content_mode"),
            subtitle = miniPlayerContentModeLabel(contentMode),
            onClick = { showContentModeDialog = true },
        )
        SwitchRow(str("mini_player_lyrics_fill"), lyricsFill, str("mini_player_lyrics_fill_desc")) {
            prefs.setMiniPlayerLyricsFill(!lyricsFill)
        }
        SwitchRow(str("mini_player_show_cover"), showCover, str("mini_player_show_cover_desc")) {
            prefs.setMiniPlayerShowCover(!showCover)
        }
        SwitchRow(str("mini_player_cover_as_background"), coverAsBackground, str("mini_player_cover_as_background_desc")) {
            prefs.setMiniPlayerCoverAsBackground(!coverAsBackground)
        }
        SwitchRow(str("mini_player_progress_fill"), progressFill, str("mini_player_progress_fill_desc")) {
            prefs.setMiniPlayerProgressFill(!progressFill)
        }
        SwitchRow(str("mini_player_show_playback_controls"), showPlayback, str("mini_player_show_playback_controls_desc")) {
            prefs.setMiniPlayerShowPlaybackControls(!showPlayback)
        }
        SwitchRow(str("mini_player_show_additional_controls"), showAdditional, str("mini_player_show_additional_controls_desc")) {
            prefs.setMiniPlayerShowAdditionalControls(!showAdditional)
        }
        SwitchRow(str("mini_player_show_progress"), showProgress, str("mini_player_show_progress_desc")) {
            prefs.setMiniPlayerShowProgress(!showProgress)
        }

        MiniPlayerSectionTitle(str("mini_player_section_behaviour"))
        SwitchRow(str("mini_player_controls_on_hover"), controlsOnHover, str("mini_player_controls_on_hover_desc")) {
            prefs.setMiniPlayerControlsOnHover(!controlsOnHover)
        }
        SwitchRow(str("mini_player_hover_effect"), hoverEffect, str("mini_player_hover_effect_desc")) {
            prefs.setMiniPlayerHoverEffect(!hoverEffect)
        }
        SwitchRow(str("mini_player_blank_when_idle"), blankWhenIdle, str("mini_player_blank_when_idle_desc")) {
            prefs.setMiniPlayerBlankWhenIdle(!blankWhenIdle)
        }
        val overFullScreen = remember(prefsSnapshot) { prefs.getMiniPlayerOverFullScreen() }
        SwitchRow(str("mini_player_over_full_screen"), overFullScreen, str("mini_player_over_full_screen_desc")) {
            prefs.setMiniPlayerOverFullScreen(!overFullScreen)
        }

        // Windows only: opaque floating windows, for setups (RTSS) where a transparent one froze the app.
        val compat = com.alananasss.kittytune.core.FloatingWindowCompat
        if (compat.isAvailable) {
            val compatOn = compat.opaque
            val autoKey = compat.autoReasonKey
            val subtitle = if (compatOn && compat.mode == com.alananasss.kittytune.core.FloatingWindowCompat.Mode.AUTO && autoKey != null) {
                str(autoKey)
            } else {
                str("floating_compat_desc")
            }
            SwitchRow(str("floating_compat_title"), compatOn, subtitle) {
                if (!compat.isForced) {
                    compat.changeMode(
                        if (compatOn) com.alananasss.kittytune.core.FloatingWindowCompat.Mode.OFF
                        else com.alananasss.kittytune.core.FloatingWindowCompat.Mode.ON
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun <T> MiniPlayerSegmentedSettingsCard(
    shape: androidx.compose.ui.graphics.Shape,
    title: String,
    subtitle: String,
    highlightKey: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    iconProvider: ((T) -> ImageVector)? = null,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().settingHighlight(highlightKey, shape),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ExpressiveConnectedButtonGroup(
                options = options,
                selectedOption = selected,
                onOptionSelected = onSelect,
                fillMaxWidth = true,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                labelProvider = { option ->
                    Text(
                        labelProvider(option),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                iconProvider = iconProvider?.let { getIcon ->
                    { option -> Icon(getIcon(option), contentDescription = null, modifier = Modifier.size(16.dp)) }
                },
            )
        }
    }
}

@Composable
private fun <T> MiniPlayerSegmentedRow(
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    iconProvider: ((T) -> ImageVector)? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ExpressiveConnectedButtonGroup(
            options = options,
            selectedOption = selected,
            onOptionSelected = onSelect,
            fillMaxWidth = true,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            labelProvider = { option ->
                Text(
                    labelProvider(option),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            iconProvider = iconProvider?.let { getIcon ->
                { option -> Icon(getIcon(option), contentDescription = null, modifier = Modifier.size(15.dp)) }
            },
        )
    }
}

/** A row that opens a single-choice dialog, styled like the switch rows around it. */
@Composable
private fun ChoiceRow(title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
