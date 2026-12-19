package com.alananasss.kittytune.ui.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.alananasss.kittytune.domain.getHighResAvatarUrl
import com.alananasss.kittytune.domain.isDefaultAvatar
import com.alananasss.kittytune.ui.main.HomeHeroData
import com.alananasss.kittytune.ui.main.sampleHeroShortcuts
import com.alananasss.kittytune.ui.main.titleKey
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.*
import com.alananasss.kittytune.ui.common.SettingsGroup
import com.alananasss.kittytune.ui.common.SettingsGroupTitle
import com.alananasss.kittytune.ui.common.SettingsItem
import com.alananasss.kittytune.ui.common.LocalSettingsHighlight
import com.alananasss.kittytune.ui.common.settingHighlight
import com.alananasss.kittytune.ui.player.PlayerViewModel
import com.alananasss.kittytune.ui.common.Slider
import com.alananasss.kittytune.ui.common.pressScale
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ButtonDefaults

import androidx.compose.foundation.Image
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import com.alananasss.kittytune.ui.main.MaterialPillWindowButton
import com.alananasss.kittytune.ui.main.NativeWindowsTitleBarButton
import com.alananasss.kittytune.ui.main.TrafficLightWindowButton
import dev.nucleusframework.window.WindowControlType

private val isWindows = System.getProperty("os.name").lowercase().contains("win")

/**
 * Interface → Themes: whether the colours follow the cover, the light/dark mode, a row of ready-made
 * palettes, the way to build one's own, and the window-level look (title bar, scale, font, icon).
 *
 * "Dynamic theme" and "Dynamic theme from the track" used to be two switches that nobody could tell apart;
 * they are one switch now, and picking a ready-made palette turns it off, since the two cannot both win.
 */
@Composable
fun ThemesSettingsPage(
    onOpenCustomTheme: () -> Unit,
) {
    val prefs = remember { PlayerPreferences() }
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()

    var followsCover by remember { mutableStateOf(prefs.getTrackDynamicTheme()) }
    var keyColor by remember { mutableIntStateOf(prefs.getKeyColor()) }
    var themeMode by remember { mutableStateOf(prefs.getThemeMode()) }
    var pureBlack by remember { mutableStateOf(prefs.getPureBlack()) }
    val titleBarStyle by prefs.windowsTitleBarStyleFlow().collectAsState(initial = prefs.getWindowsTitleBarStyle())
    var appFont by remember { mutableStateOf(com.alananasss.kittytune.ui.theme.AppFont.parse(prefs.getAppFont())) }
    val appIconVariant by prefs.appIconVariantFlow().collectAsState(initial = prefs.getAppIconVariant())
    val uiScale by prefs.uiScaleFlow().collectAsState(initial = prefs.getUiScale())

    var showTitleBarDialog by remember { mutableStateOf(false) }
    var showIconDialog by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }
    var showFontAxesDialog by remember { mutableStateOf(false) }
    var showScaleDialog by remember { mutableStateOf(false) }
    val highlight = LocalSettingsHighlight.current
    LaunchedEffect(highlight) {
        when (highlight?.key) {
            "font_add", "dialog_font_settings_title" -> showFontDialog = true
            "dialog_font_weight", "dialog_font_width", "dialog_font_slant", "dialog_font_roundness" -> showFontAxesDialog = true
            else -> if (highlight?.key?.startsWith(FONT_SEARCH_PREFIX) == true) showFontDialog = true
        }
    }
    if (showTitleBarDialog) {
        TitleBarStyleDialog(
            selectedStyle = titleBarStyle,
            appIconVariant = appIconVariant,
            systemDark = systemDark,
            onSelect = { prefs.setWindowsTitleBarStyle(it) },
            onDismiss = { showTitleBarDialog = false },
        )
    }
    if (showIconDialog) AppIconDialog(prefs, appIconVariant) { showIconDialog = false }
    if (showFontAxesDialog) FontAxesDialog(prefs) { showFontAxesDialog = false }
    if (showScaleDialog) UiScaleDialog(prefs, uiScale) { showScaleDialog = false }
    if (showFontDialog) {
        FontPickerDialog(
            current = appFont,
            onSelect = {
                appFont = it
                prefs.setAppFont(it.id)
            },
            onTuneFlex = { showFontAxesDialog = true },
            onDismiss = { showFontDialog = false },
        )
    }

    val isDark = themeMode == AppThemeMode.DARK || (themeMode == AppThemeMode.SYSTEM && systemDark)
    val look = when {
        themeMode == AppThemeMode.DARK && pureBlack -> ThemeLook.AMOLED
        themeMode == AppThemeMode.DARK -> ThemeLook.DARK
        themeMode == AppThemeMode.LIGHT -> ThemeLook.LIGHT
        else -> ThemeLook.SYSTEM
    }

    SettingsGroup(
        items = listOf { shape ->
            SettingsItem(
                shape = shape,
                title = str("pref_dynamic_theme_merged"),
                subtitle = str("pref_dynamic_theme_merged_sub"),
                icon = Icons.Rounded.AutoAwesome,
                hasSwitch = true,
                switchState = followsCover,
                onSwitchChange = {
                    followsCover = it
                    prefs.setTrackDynamicTheme(it)
                    prefs.setDynamicTheme(it)
                },
                highlightKey = "pref_dynamic_theme",
            )
        },
    )

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        SettingsGroupTitle(str("theme_presets_title"), Modifier.settingHighlight("theme_presets_title"))
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
                // One compact row: the mode, with AMOLED as a theme of its own rather than a switch under Dark.
                com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup(
                    options = ThemeLook.entries,
                    selectedOption = look,
                    onOptionSelected = { chosen ->
                        themeMode = chosen.mode
                        pureBlack = chosen == ThemeLook.AMOLED
                        prefs.setThemeMode(chosen.mode)
                        prefs.setPureBlack(pureBlack)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    fillMaxWidth = true,
                    iconProvider = { Icon(it.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    labelProvider = {
                        Text(str(it.labelKey), Modifier.settingHighlight(it.labelKey), maxLines = 1, softWrap = false)
                    },
                )
                ThemePresetRow(
                    selectedSeed = if (followsCover) null else keyColor,
                    isDark = isDark,
                    pureBlack = pureBlack && isDark,
                    onSelect = { preset ->
                        keyColor = preset.seed
                        prefs.setKeyColor(preset.seed)
                        prefs.setColorStyle(preset.styleName)
                        followsCover = false
                        prefs.setTrackDynamicTheme(false)
                    },
                    onCustom = onOpenCustomTheme,
                )
            }
        }
    }

    SettingsGroup(
        title = str("settings_group_window"),
        items = buildList {
            if (isWindows) add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_themed_title_bar"),
                    highlightKey = "pref_themed_title_bar",
                    subtitle = str("pref_title_bar_style_sub"),
                    trailingText = str(titleBarStyleTitleKey(titleBarStyle)),
                    onClick = { showTitleBarDialog = true },
                )
            }
            add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_zoom_level"),
                    highlightKey = "pref_zoom_level",
                    subtitle = str("pref_zoom_level_sub"),
                    trailingText = "${(uiScale * 100).toInt()} %",
                    onClick = { showScaleDialog = true },
                )
            }
            add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_font"),
                    highlightKey = "pref_font",
                    subtitle = fontLabel(appFont),
                    icon = Icons.Rounded.TextFields,
                    onClick = { showFontDialog = true },
                )
            }
            add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_app_icon"),
                    highlightKey = "pref_app_icon",
                    subtitle = com.alananasss.kittytune.core.AppIconVariants.byKey(appIconVariant)?.let { com.alananasss.kittytune.core.AppIconVariants.localizedLabel(it) } ?: str("app_icon_default"),
                    icon = Icons.Rounded.Apps,
                    onClick = { showIconDialog = true },
                )
            }
        },
    )

    CoversSettingsGroup()
    HomeScreenCardsSettingsGroup()
}

/** The theme choices of the mode row: the three modes plus AMOLED, which is Dark with true black. */
private enum class ThemeLook(val mode: AppThemeMode, val labelKey: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    SYSTEM(AppThemeMode.SYSTEM, "theme_system", Icons.Rounded.BrightnessAuto),
    LIGHT(AppThemeMode.LIGHT, "theme_light", Icons.Rounded.LightMode),
    DARK(AppThemeMode.DARK, "theme_dark", Icons.Rounded.DarkMode),
    AMOLED(AppThemeMode.DARK, "theme_amoled", Icons.Rounded.Contrast),
}

@Composable
private fun fontLabel(font: com.alananasss.kittytune.ui.theme.AppFont): String =
    if (font == com.alananasss.kittytune.ui.theme.AppFont.Default) str("font_default")
    else com.alananasss.kittytune.ui.theme.AppFonts.nameOf(font)

/**
 * The typefaces on offer, each shown in itself: the default, the adjustable KittyTune Flex, a selection of
 * installed fonts, the user's own, and a way to add one.
 */
@Composable
private fun FontPickerDialog(
    current: com.alananasss.kittytune.ui.theme.AppFont,
    onSelect: (com.alananasss.kittytune.ui.theme.AppFont) -> Unit,
    onTuneFlex: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fonts = com.alananasss.kittytune.ui.theme.AppFonts
    var options by remember { mutableStateOf(fonts.pickerOptions()) }
    var rejected by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("pref_font")) },
        text = {
            com.alananasss.kittytune.ui.common.ScrollableColumn(
                modifier = Modifier.heightIn(max = 460.dp),
                contentPadding = PaddingValues(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                options.forEach { font ->
                    val family = when (font) {
                        com.alananasss.kittytune.ui.theme.AppFont.Flex -> remember { com.alananasss.kittytune.ui.theme.getDynamicTypography(true, 500, 100f, 0f, 0f, 0f, 18f).bodyLarge.fontFamily }
                        else -> remember(font) { fonts.familyFor(font) }
                    }
                    val selected = font == current
                    Row(
                        Modifier.fillMaxWidth().settingHighlight(fontSearchKey(font), RoundedCornerShape(14.dp))
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .clickable { onSelect(font) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(fontLabel(font), style = MaterialTheme.typography.titleMedium.copy(fontFamily = family))
                            Text("Aa Бб 123 — KittyTune", style = MaterialTheme.typography.bodySmall.copy(fontFamily = family), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (font == com.alananasss.kittytune.ui.theme.AppFont.Flex) {
                            IconButton(
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.settingHighlight("dialog_font_settings_title", CircleShape),
                                onClick = { onSelect(font); onTuneFlex() },
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = str("dialog_font_settings_title"))
                            }
                        }
                    }
                }
                TextButton(shapes = ButtonDefaults.shapes(),
                    onClick = { com.alananasss.kittytune.core.NativeFileDialog.launch {
                        val picked = pickFontFile(str("font_add")) ?: return@launch
                        val stored = fonts.import(picked)
                        rejected = stored == null
                        if (stored != null) {
                            options = fonts.pickerOptions()
                            onSelect(com.alananasss.kittytune.ui.theme.AppFont.UserFile(stored))
                        }
                    } },
                    modifier = Modifier.padding(top = 8.dp).settingHighlight("font_add", CircleShape),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(str("font_add"))
                }
                if (rejected) Text(str("font_rejected"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_close")) } },
    )
}

/** The system's own file dialog, filtered to fonts. */
private suspend fun pickFontFile(title: String): java.io.File? =
    com.alananasss.kittytune.core.NativeFileDialog.openFile(
        title,
        com.alananasss.kittytune.core.NativeFileDialog.FileType(title, listOf("ttf", "otf")),
    )

/**
 * Interface → Player design: the sliders, which buttons the player bar carries, the covers, and the tiles
 * of the track and playlist menus.
 */
@Composable
fun PlayerDesignSettingsPage(playerViewModel: PlayerViewModel? = null) {
    // Shape, sliders and volume, the bar's buttons and the scroll step.
    PlayerDesignContent(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        playerViewModel = playerViewModel
    )
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        MenuTilesSection(str("menu_tiles_track"), PlayerPreferences.MENU_TRACK, com.alananasss.kittytune.ui.main.MenuTiles.TRACK)
        MenuTilesSection(str("menu_tiles_playlist"), PlayerPreferences.MENU_PLAYLIST, com.alananasss.kittytune.ui.main.MenuTiles.PLAYLIST)
    }
}

/** Covers: moving artwork and profiles, on the Themes page with the rest of how the app looks. */
@Composable
internal fun CoversSettingsGroup() {
    val prefs = remember { PlayerPreferences() }
    var animatedCovers by remember { mutableStateOf(prefs.getAnimatedCoversEnabled()) }
    var animatedCoversFadeUi by remember { mutableStateOf(prefs.getAnimatedCoversFadeUiEnabled()) }
    val feedVideoSamples by prefs.feedVideoSamplesFlow().collectAsState(initial = prefs.getFeedVideoSamplesEnabled())
    var animatedArtistProfiles by remember { mutableStateOf(prefs.getAnimatedArtistProfilesEnabled()) }
    SettingsGroup(
        title = str("settings_group_covers"),
        items = buildList {
            add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_animated_covers"),
                    subtitle = str("pref_animated_covers_desc"),
                    hasSwitch = true,
                    switchState = animatedCovers,
                    onSwitchChange = {
                        animatedCovers = it
                        prefs.setAnimatedCoversEnabled(it)
                    },
                    highlightKey = "pref_animated_covers",
                )
            }
            if (animatedCovers) add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_animated_covers_fade_ui"),
                    subtitle = str("pref_animated_covers_fade_ui_desc"),
                    hasSwitch = true,
                    switchState = animatedCoversFadeUi,
                    onSwitchChange = {
                        animatedCoversFadeUi = it
                        prefs.setAnimatedCoversFadeUiEnabled(it)
                    },
                    highlightKey = "pref_animated_covers_fade_ui",
                )
            }
            add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_feed_video_samples"),
                    subtitle = str("pref_feed_video_samples_desc"),
                    hasSwitch = true,
                    switchState = feedVideoSamples,
                    onSwitchChange = {
                        prefs.setFeedVideoSamplesEnabled(it)
                    },
                    highlightKey = "pref_feed_video_samples",
                )
            }
            add { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_animated_artist_profiles"),
                    subtitle = str("pref_animated_artist_profiles_desc"),
                    hasSwitch = true,
                    switchState = animatedArtistProfiles,
                    onSwitchChange = {
                        animatedArtistProfiles = it
                        prefs.setAnimatedArtistProfilesEnabled(it)
                    },
                    highlightKey = "pref_animated_artist_profiles",
                )
            }
        },
    )
}

internal val LocalOpenHomeCustomizer = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Home screen cards: My Wave, the charts, Your mix and Listening statistics, matching KittyTune Android. */
@Composable
internal fun HomeScreenCardsSettingsGroup() {
    val prefs = remember { PlayerPreferences() }
    val heroConfig by prefs.homeHeroConfigFlow().collectAsState(initial = prefs.getHomeHeroConfig())
    val openFullCustomizer = LocalOpenHomeCustomizer.current
    val showHomeListeningStats by prefs.showHomeListeningStatsFlow().collectAsState(initial = prefs.getShowHomeListeningStats())
    val showHomeYourMix by prefs.showHomeYourMixFlow().collectAsState(initial = prefs.getShowHomeYourMix())
    val showHomeMyWave by prefs.showHomeMyWaveFlow().collectAsState(initial = prefs.getShowHomeMyWave())
    val showHomeCharts by prefs.showHomeChartsFlow().collectAsState(initial = prefs.getShowHomeCharts())

    val openCustomizer: () -> Unit = { openFullCustomizer?.invoke() }

    val highlight = LocalSettingsHighlight.current
    LaunchedEffect(highlight) {
        if (highlight?.key == "pref_home_header") openCustomizer()
    }

    SettingsGroup(
        title = str("pref_home_cards_group_title"),
        items = listOf(
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("home_customizer_title"),
                    subtitle = str("home_customizer_settings_desc"),
                    trailingText = str(heroConfig.style.titleKey()),
                    icon = Icons.Rounded.DashboardCustomize,
                    onClick = openCustomizer,
                    highlightKey = "pref_home_header",
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("wave_title"),
                    subtitle = str("pref_home_my_wave_desc"),
                    icon = Icons.Rounded.Waves,
                    hasSwitch = true,
                    switchState = showHomeMyWave,
                    onSwitchChange = { prefs.setShowHomeMyWave(it) },
                    highlightKey = "pref_home_my_wave",
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("pref_home_charts"),
                    subtitle = str("pref_home_charts_desc"),
                    icon = Icons.Rounded.Leaderboard,
                    hasSwitch = true,
                    switchState = showHomeCharts,
                    onSwitchChange = { prefs.setShowHomeCharts(it) },
                    highlightKey = "pref_home_charts",
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("listening_stats_title"),
                    subtitle = str("pref_home_listening_stats_desc"),
                    icon = Icons.Rounded.BarChart,
                    hasSwitch = true,
                    switchState = showHomeListeningStats,
                    onSwitchChange = { prefs.setShowHomeListeningStats(it) },
                    highlightKey = "pref_home_listening_stats",
                )
            },
            { shape ->
                SettingsItem(
                    shape = shape,
                    title = str("mix_title"),
                    subtitle = str("pref_home_your_mix_desc"),
                    icon = Icons.Rounded.AutoAwesome,
                    hasSwitch = true,
                    switchState = showHomeYourMix,
                    onSwitchChange = { prefs.setShowHomeYourMix(it) },
                    highlightKey = "pref_home_your_mix",
                )
            },
        ),
    )
}


/**
 * A ready-made palette: a key colour and the style it is generated with. Zero is the app's own seed with its
 * default (expressive) style — the look KittyTune ships with. The named ones use the tonal-spot style, which
 * keeps the key colour's hue; the expressive style rotates it, and a "Forest" that comes out red is no preset.
 */
private class ThemePreset(val labelKey: String, val seed: Int, val style: PaletteStyle) {
    /** What the colour-style preference stores for this preset; "System" is the default expressive style. */
    val styleName: String get() = if (seed == 0) "System" else style.name
}

private val themePresets = listOf(
    ThemePreset("theme_preset_ocean", 0xFF1565C0.toInt(), PaletteStyle.TonalSpot),
    ThemePreset("theme_preset_forest", 0xFF2E7D32.toInt(), PaletteStyle.TonalSpot),
    ThemePreset("theme_preset_sunset", 0xFFE64A19.toInt(), PaletteStyle.TonalSpot),
    ThemePreset("theme_preset_rose", 0xFFD81B60.toInt(), PaletteStyle.TonalSpot),
    ThemePreset("theme_preset_lavender", 0xFF7E57C2.toInt(), PaletteStyle.TonalSpot),
    ThemePreset("theme_preset_mint", 0xFF00A884.toInt(), PaletteStyle.TonalSpot),
)

@Composable
private fun ThemePresetRow(
    selectedSeed: Int?,
    isDark: Boolean,
    pureBlack: Boolean,
    onSelect: (ThemePreset) -> Unit,
    onCustom: () -> Unit,
) {
    val state = rememberLazyListState()
    val highlight = LocalSettingsHighlight.current
    LaunchedEffect(highlight) {
        val index = themePresets.indexOfFirst { it.labelKey == highlight?.key }
        if (index >= 0) state.scrollToItem(index)
    }
    com.alananasss.kittytune.ui.common.ScrollableLazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        fadeColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        items(themePresets.size) { index ->
            val preset = themePresets[index]
            ThemePresetCard(
                label = str(preset.labelKey),
                highlightKey = preset.labelKey,
                seed = preset.seed,
                style = preset.style,
                isSelected = selectedSeed == preset.seed,
                isDark = isDark,
                pureBlack = pureBlack,
                onClick = { onSelect(preset) },
            )
        }
        item { CustomThemeCard(onCustom) }
    }
}

/** The last card of the row: build a theme of one's own. */
@Composable
private fun CustomThemeCard(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            onClick = onClick,
            interactionSource = interaction,
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.size(width = 96.dp, height = 72.dp).pressScale(interaction),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(36.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        Text(str("theme_custom_short"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A thumbnail of the palette a key colour produces: a surface with its primary, secondary and tertiary. */
@Composable
private fun ThemePresetCard(
    label: String,
    highlightKey: String,
    seed: Int,
    style: PaletteStyle,
    isSelected: Boolean,
    isDark: Boolean,
    pureBlack: Boolean,
    onClick: () -> Unit,
) {
    val scheme = rememberDynamicColorScheme(
        seedColor = if (seed == 0) com.alananasss.kittytune.ui.theme.KittyTuneDefaultSeedColor else Color(seed),
        isDark = isDark,
        isAmoled = pureBlack,
        style = style,
    )
    val interaction = remember { MutableInteractionSource() }
    val ring = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = isSelected,
        selectedColor = MaterialTheme.colorScheme.primary,
        unselectedColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        label = "presetRing",
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            onClick = onClick,
            interactionSource = interaction,
            shape = RoundedCornerShape(18.dp),
            color = scheme.surfaceContainer,
            border = BorderStroke(if (isSelected) 2.dp else 1.dp, ring),
            modifier = Modifier.size(width = 96.dp, height = 72.dp).pressScale(interaction)
                .settingHighlight(highlightKey, RoundedCornerShape(18.dp)),
        ) {
            Box(Modifier.fillMaxSize().padding(10.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val radius = size.height * 0.28f
                    drawCircle(scheme.primary, radius, Offset(radius, radius))
                    val barHeight = size.height * 0.16f
                    val barLeft = radius * 2 + 8.dp.toPx()
                    drawRoundRect(
                        scheme.secondaryContainer,
                        topLeft = Offset(barLeft, radius - barHeight),
                        size = Size(size.width - barLeft, barHeight),
                        cornerRadius = CornerRadius(barHeight / 2),
                    )
                    drawRoundRect(
                        scheme.tertiary,
                        topLeft = Offset(barLeft, radius + 2.dp.toPx()),
                        size = Size((size.width - barLeft) * 0.6f, barHeight),
                        cornerRadius = CornerRadius(barHeight / 2),
                    )
                    drawRoundRect(
                        scheme.primaryContainer,
                        topLeft = Offset(0f, size.height - barHeight * 1.4f),
                        size = Size(size.width, barHeight * 1.4f),
                        cornerRadius = CornerRadius(barHeight),
                    )
                }
                if (isSelected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.align(Alignment.TopEnd).size(18.dp),
                    )
                }
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** A radio row whose whole width is the target, used by the settings' single-choice dialogs. */
@Composable
internal fun ChoiceRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(text)
    }
}

/** A single-choice dialog: pick one of [options] and it closes. */
@Composable
internal fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    ChoiceRow(label, value == selected) {
                        onSelect(value)
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_cancel")) } },
    )
}

@Composable
private fun UiScaleDialog(prefs: PlayerPreferences, uiScale: Float, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("pref_zoom_level")) },
        text = {
            Column {
                Text(str("pref_zoom_level_sub"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(str("pref_zoom_compact"), style = MaterialTheme.typography.labelLarge, fontWeight = if (uiScale < 0.95f) FontWeight.Bold else FontWeight.Normal)
                    Text(str("pref_zoom_default"), style = MaterialTheme.typography.labelLarge, fontWeight = if (uiScale in 0.95f..1.05f) FontWeight.Bold else FontWeight.Normal)
                    Text(str("pref_zoom_airy"), style = MaterialTheme.typography.labelLarge, fontWeight = if (uiScale > 1.05f) FontWeight.Bold else FontWeight.Normal)
                }
                Spacer(Modifier.height(8.dp))
                Slider(
                    value = uiScale,
                    onValueChange = { prefs.setUiScale(it) },
                    valueRange = 0.7f..1.3f,
                    steps = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (7..13).forEach { step ->
                        Text("${step * 10} %", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_close")) } },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { prefs.setUiScale(1.0f) }) { Text(str("btn_reset")) } },
    )
}

private enum class AppIconCategory {
    OFFICIAL,
    COMMUNITY
}

@Composable
private fun AppIconDialog(prefs: PlayerPreferences, appIconVariant: String, onDismiss: () -> Unit) {
    val currentVariant = remember(appIconVariant) { com.alananasss.kittytune.core.AppIconVariants.byKey(appIconVariant) }
    var selectedCategory by remember {
        mutableStateOf(
            if (currentVariant?.isCommunity == true) AppIconCategory.COMMUNITY
            else AppIconCategory.OFFICIAL
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("pref_app_icon")) },
        text = {
            Column(
                modifier = Modifier
                    .widthIn(min = 440.dp, max = 520.dp)
            ) {
                com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup(
                    options = listOf(AppIconCategory.OFFICIAL, AppIconCategory.COMMUNITY),
                    selectedOption = selectedCategory,
                    onOptionSelected = { selectedCategory = it },
                    modifier = Modifier.fillMaxWidth(),
                    fillMaxWidth = true,
                    labelProvider = { category ->
                        Text(
                            text = when (category) {
                                AppIconCategory.OFFICIAL -> str("icon_category_official")
                                AppIconCategory.COMMUNITY -> str("icon_category_community")
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    iconProvider = { category ->
                        Icon(
                            imageVector = when (category) {
                                AppIconCategory.OFFICIAL -> Icons.Rounded.Apps
                                AppIconCategory.COMMUNITY -> Icons.Rounded.Palette
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )

                Spacer(Modifier.height(12.dp))

                AnimatedContent(
                    targetState = selectedCategory,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "app_icon_category_transition"
                ) { category ->
                    val variantList = when (category) {
                        AppIconCategory.OFFICIAL -> com.alananasss.kittytune.core.AppIconVariants.AVAILABLE_OFFICIAL
                        AppIconCategory.COMMUNITY -> com.alananasss.kittytune.core.AppIconVariants.AVAILABLE_COMMUNITY
                    }

                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(variantList.size, key = { variantList[it].key }) { index ->
                            val variant = variantList[index]
                            val selected = variant.key == appIconVariant
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        prefs.setAppIconVariant(variant.key)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val painter = remember(variant.key) {
                                        com.alananasss.kittytune.core.AppIconRuntime.loadPreviewPainter(variant.key)
                                    }
                                    if (painter != null) {
                                        androidx.compose.foundation.Image(
                                            painter = painter,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .padding(3.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                        )
                                    } else {
                                        Spacer(Modifier.size(46.dp))
                                    }
                                    Spacer(Modifier.width(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = com.alananasss.kittytune.core.AppIconVariants.localizedLabel(variant),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (variant.author != null) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = str("icon_by_artist", variant.author),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_close")) } }
    )
}

@Composable
private fun FontAxesDialog(prefs: PlayerPreferences, onDismiss: () -> Unit) {
    var wght by remember { mutableFloatStateOf(prefs.getFontWght().toFloat()) }
    var wdth by remember { mutableFloatStateOf(prefs.getFontWdth()) }
    var slnt by remember { mutableFloatStateOf(prefs.getFontSlnt()) }
    var rond by remember { mutableFloatStateOf(prefs.getFontRond()) }

    fun applyPreset(pWght: Float, pWdth: Float, pSlnt: Float, pRond: Float) {
        wght = pWght; prefs.setFontWght(pWght.toInt())
        wdth = pWdth; prefs.setFontWdth(pWdth)
        slnt = pSlnt; prefs.setFontSlnt(pSlnt)
        rond = pRond; prefs.setFontRond(pRond)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("dialog_font_settings_title"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                com.alananasss.kittytune.ui.common.ScrollableLazyRow(
                    showsArrows = false,
                    fadeLength = 24.dp,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item { OutlinedButton(shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 12.dp), onClick = { applyPreset(400f, 100f, 0f, 0f) }) { Text(str("font_preset_default")) } }
                    item { OutlinedButton(shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 12.dp), onClick = { applyPreset(600f, 100f, 0f, 100f) }) { Text(str("font_preset_rounded")) } }
                    item { OutlinedButton(shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 12.dp), onClick = { applyPreset(250f, 105f, 0f, 0f) }) { Text(str("font_preset_elegant")) } }
                    item { OutlinedButton(shapes = ButtonDefaults.shapes(), contentPadding = PaddingValues(horizontal = 12.dp), onClick = { applyPreset(900f, 110f, 0f, 50f) }) { Text(str("font_preset_chunky")) } }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Column(Modifier.settingHighlight("dialog_font_weight")) {
                    Text(str("dialog_font_weight", wght.toInt()), style = MaterialTheme.typography.labelLarge)
                    Slider(value = wght, onValueChange = { wght = it; prefs.setFontWght(it.toInt()) }, valueRange = 100f..1000f)
                }
                Column(Modifier.settingHighlight("dialog_font_width")) {
                    Text(str("dialog_font_width", wdth.toInt()), style = MaterialTheme.typography.labelLarge)
                    Slider(value = wdth, onValueChange = { wdth = it; prefs.setFontWdth(it) }, valueRange = 25f..151f)
                }
                Column(Modifier.settingHighlight("dialog_font_slant")) {
                    Text(str("dialog_font_slant", slnt.toInt()), style = MaterialTheme.typography.labelLarge)
                    Slider(value = slnt, onValueChange = { slnt = it; prefs.setFontSlnt(it) }, valueRange = -10f..0f)
                }
                Column(Modifier.settingHighlight("dialog_font_roundness")) {
                    Text(str("dialog_font_roundness", rond.toInt()), style = MaterialTheme.typography.labelLarge)
                    Slider(value = rond, onValueChange = { rond = it; prefs.setFontRond(it) }, valueRange = 0f..100f)
                }
            }
        },
        confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text(str("btn_close")) } },
        dismissButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = { applyPreset(400f, 100f, 0f, 0f) }) { Text(str("btn_reset")) } }
    )
}

/**
 * Decodes an app-icon variant into a painter, or returns null when the bitmap is not in this
 * build. `painterResource` is the usual way to do this, but it throws for an unknown path and
 * it throws from composition, which took the whole app down when the icons were missing from
 * the packaged jar (issue #33). Here a missing file is just an empty tile.
 */
/** A compact switch row whose whole width is the target, for lists inside dialogs and small windows. */
@Composable
internal fun SwitchRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    enabled: Boolean = true,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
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
        // The row is the target; the switch only shows the state, so one click never toggles twice.
        com.alananasss.kittytune.ui.common.SettingsSwitch(checked = checked, onCheckedChange = null)
    }
}

/**
 * Popup picker for Windows title bar styles (#56).
 * Displays the 4 real-component style cards in a 2×2 grid; selecting any option updates the live
 * window title bar immediately in-place without recreating the window.
 */
@Composable
private fun TitleBarStyleDialog(
    selectedStyle: WindowsTitleBarStyle,
    appIconVariant: String,
    systemDark: Boolean,
    onSelect: (WindowsTitleBarStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val appIcon = remember(appIconVariant) {
        com.alananasss.kittytune.core.AppIconRuntime.loadAppPainter(appIconVariant)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str("pref_themed_title_bar")) },
        text = {
            Column(
                modifier = Modifier.widthIn(min = 460.dp, max = 512.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = str("pref_title_bar_style_sub"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val rows = listOf(
                    WindowsTitleBarStyle.NATIVE_THEMED to WindowsTitleBarStyle.NATIVE_SYSTEM,
                    WindowsTitleBarStyle.CUSTOM_MATERIAL to WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { (left, right) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TitleBarStyleOptionCard(
                                style = left,
                                selected = selectedStyle == left,
                                appIcon = appIcon,
                                systemDark = systemDark,
                                onClick = { onSelect(left) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                            TitleBarStyleOptionCard(
                                style = right,
                                selected = selectedStyle == right,
                                appIcon = appIcon,
                                systemDark = systemDark,
                                onClick = { onSelect(right) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) {
                Text(str("btn_close"))
            }
        },
    )
}

private fun titleBarStyleTitleKey(style: WindowsTitleBarStyle): String = when (style) {
    WindowsTitleBarStyle.NATIVE_THEMED -> "title_bar_style_native_themed"
    WindowsTitleBarStyle.NATIVE_SYSTEM -> "title_bar_style_native_system"
    WindowsTitleBarStyle.CUSTOM_MATERIAL -> "title_bar_style_custom_material"
    WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS -> "title_bar_style_custom_dots"
}

@Composable
private fun TitleBarStyleOptionCard(
    style: WindowsTitleBarStyle,
    selected: Boolean,
    appIcon: androidx.compose.ui.graphics.painter.Painter?,
    systemDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    // Two steps (hover, then selection) over the live palette: animating the colours themselves would animate a
    // theme transition a second time.
    val borderColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = selected,
        selectedColor = scheme.primary,
        unselectedColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
            selected = hovered,
            selectedColor = scheme.outline.copy(alpha = 0.55f),
            unselectedColor = scheme.outlineVariant.copy(alpha = 0.35f),
            label = "titleBarCardBorderHover",
        ),
        label = "titleBarCardBorder",
    )
    val cardBg = com.alananasss.kittytune.ui.theme.animatePaletteColor(
        selected = selected,
        selectedColor = scheme.primaryContainer.copy(alpha = 0.28f),
        unselectedColor = com.alananasss.kittytune.ui.theme.animatePaletteColor(
            selected = hovered,
            selectedColor = scheme.surfaceContainerHighest.copy(alpha = 0.65f),
            unselectedColor = scheme.surfaceContainerLow,
            label = "titleBarCardBgHover",
        ),
        label = "titleBarCardBg",
    )

    val titleKey = titleBarStyleTitleKey(style)
    val descKey = when (style) {
        WindowsTitleBarStyle.NATIVE_THEMED -> "title_bar_style_native_themed_sub"
        WindowsTitleBarStyle.NATIVE_SYSTEM -> "title_bar_style_native_system_sub"
        WindowsTitleBarStyle.CUSTOM_MATERIAL -> "title_bar_style_custom_material_sub"
        WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS -> "title_bar_style_custom_dots_sub"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        interactionSource = interactionSource,
        modifier = modifier
            .pressScale(interactionSource, pressedScale = 0.97f)
            .hoverable(interactionSource)
            .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Compact close-up preview using the real title bar control components
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = scheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TitleBarPreviewStrip(
                    style = style,
                    appIcon = appIcon,
                    systemDark = systemDark,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = str(titleKey),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) scheme.primary else scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = str(descKey),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Renders an authentic close-up title bar strip for any [WindowsTitleBarStyle] using the real
 * button composables from `WindowsCustomTitleBar.kt`.
 */
@Composable
private fun TitleBarPreviewStrip(
    style: WindowsTitleBarStyle,
    appIcon: androidx.compose.ui.graphics.painter.Painter?,
    systemDark: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val bg = when (style) {
        WindowsTitleBarStyle.NATIVE_THEMED -> scheme.surfaceContainerLow
        WindowsTitleBarStyle.NATIVE_SYSTEM -> if (systemDark) Color(0xFF202020) else Color(0xFFF3F3F3)
        WindowsTitleBarStyle.CUSTOM_MATERIAL,
        WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS -> scheme.surfaceContainerLowest
    }
    val fg = when (style) {
        WindowsTitleBarStyle.NATIVE_SYSTEM -> if (systemDark) Color(0xFFF2F2F2) else Color(0xFF1A1A1A)
        else -> scheme.onSurface
    }
    val nativeHover = when (style) {
        WindowsTitleBarStyle.NATIVE_SYSTEM -> if (systemDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
        else -> scheme.onSurface.copy(alpha = 0.08f)
    }

    val clusterInteraction = remember { MutableInteractionSource() }
    val clusterHovered by clusterInteraction.collectIsHoveredAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .background(bg)
            .padding(
                start = 8.dp,
                end = when {
                    !style.usesCustomChrome -> 0.dp
                    style == WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS -> 5.dp
                    else -> 3.dp
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (appIcon != null) {
            Image(
                painter = appIcon,
                contentDescription = null,
                modifier = Modifier
                    .size(12.dp)
                    .clip(RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = "KittyTune",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Row(
            modifier = Modifier.hoverable(clusterInteraction),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (style) {
                WindowsTitleBarStyle.NATIVE_THEMED,
                WindowsTitleBarStyle.NATIVE_SYSTEM -> {
                    NativeWindowsTitleBarButton(WindowControlType.Minimize, fg.copy(alpha = 0.85f), nativeHover, compact = true)
                    NativeWindowsTitleBarButton(WindowControlType.Maximize, fg.copy(alpha = 0.85f), nativeHover, compact = true)
                    NativeWindowsTitleBarButton(WindowControlType.Close, fg.copy(alpha = 0.85f), nativeHover, compact = true)
                }

                WindowsTitleBarStyle.CUSTOM_MATERIAL -> {
                    MaterialPillWindowButton(WindowControlType.Minimize, focused = true, description = "", onClick = {}, compact = true)
                    MaterialPillWindowButton(WindowControlType.Maximize, focused = true, description = "", onClick = {}, compact = true)
                    MaterialPillWindowButton(WindowControlType.Close, focused = true, description = "", onClick = {}, compact = true)
                }

                WindowsTitleBarStyle.CUSTOM_TRAFFIC_LIGHTS -> {
                    TrafficLightWindowButton(WindowControlType.Minimize, focused = true, clusterHovered = clusterHovered, description = "", onClick = {}, compact = true)
                    TrafficLightWindowButton(WindowControlType.Maximize, focused = true, clusterHovered = clusterHovered, description = "", onClick = {}, compact = true)
                    TrafficLightWindowButton(WindowControlType.Close, focused = true, clusterHovered = clusterHovered, description = "", onClick = {}, compact = true)
                }
            }
        }
    }
}
