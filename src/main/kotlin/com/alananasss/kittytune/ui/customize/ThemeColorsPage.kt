@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.customize

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.core.Prefs
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.core.trackTextInput
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.theme.ColorSlot
import com.alananasss.kittytune.data.theme.KittyTheme
import com.alananasss.kittytune.data.theme.ThemeColors
import com.alananasss.kittytune.data.theme.ThemePalette
import com.alananasss.kittytune.data.theme.ThemePalettes
import com.alananasss.kittytune.data.theme.WindowsThemeManager
import com.alananasss.kittytune.ui.common.ExpressiveConnectedButtonGroup
import com.alananasss.kittytune.ui.common.SettingsGroupTitle
import com.alananasss.kittytune.ui.common.Tip
import com.alananasss.kittytune.ui.common.settingHighlight
import com.alananasss.kittytune.ui.profile.hsvToSeedArgb
import com.alananasss.kittytune.ui.profile.toHsv
import com.alananasss.kittytune.ui.theme.MaterialKolorColorSpecOptions
import com.alananasss.kittytune.ui.theme.ThemeState
import com.alananasss.kittytune.ui.theme.WINDOWS_ACCENT
import com.alananasss.kittytune.ui.theme.normalizedMaterialKolorColorSpecName
import com.alananasss.kittytune.ui.theme.parseMaterialKolorPaletteStyle
import com.alananasss.kittytune.ui.theme.previewScheme
import com.materialkolor.PaletteStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private const val FEW_PALETTES = 12
private val isWindows = System.getProperty("os.name").startsWith("Windows", ignoreCase = true)

/** The three modes plus AMOLED, which is Dark with true black. */
private enum class Brightness(val mode: AppThemeMode, val labelKey: String, val icon: ImageVector) {
    SYSTEM(AppThemeMode.SYSTEM, "theme_system", Icons.Rounded.BrightnessAuto),
    LIGHT(AppThemeMode.LIGHT, "theme_light", Icons.Rounded.LightMode),
    DARK(AppThemeMode.DARK, "theme_dark", Icons.Rounded.DarkMode),
    AMOLED(AppThemeMode.DARK, "theme_amoled", Icons.Rounded.Contrast),
}

/** What decides the app's colours. Exactly one at a time, so that nothing silently overrides anything else. */
private enum class ColorSource(val labelKey: String, val subtitleKey: String, val icon: ImageVector) {
    OWN("theme_source_own", "theme_source_own_sub", Icons.Rounded.Colorize),
    COVER("theme_source_cover", "pref_dynamic_theme_merged_sub", Icons.Rounded.Album),
    WINDOWS("theme_source_windows", "theme_source_windows_sub", Icons.Rounded.DesktopWindows),
    PALETTE("theme_source_palette", "theme_source_palette_sub", Icons.Rounded.Style),
}

/** Starting colours by name, for whoever does not want to pick one. */
internal val seedPresets = listOf(
    "theme_preset_ocean" to 0xFF1565C0.toInt(),
    "color_seed_electric_blue" to 0xFF2962FF.toInt(),
    "color_seed_cyan" to 0xFF00ACC1.toInt(),
    "theme_preset_mint" to 0xFF00A884.toInt(),
    "theme_preset_forest" to 0xFF2E7D32.toInt(),
    "color_seed_gold" to 0xFFFFB300.toInt(),
    "color_seed_kitty_orange" to 0xFFFF7A1A.toInt(),
    "theme_preset_sunset" to 0xFFE64A19.toInt(),
    "theme_preset_rose" to 0xFFD81B60.toInt(),
    "color_seed_plum" to 0xFF8E24AA.toInt(),
    "theme_preset_lavender" to 0xFF7E57C2.toInt(),
    "color_seed_slate" to 0xFF455A64.toInt(),
)

/** What to go back to after looking at another source, for as long as the app runs. */
private object Remembered {
    var own: KittyTheme? = null
    var palette: String? = null
}

/** Everything about the app's colours, on one page. The app itself is the preview: it changes as you go. */
@Composable
fun ThemeColorsPage() {
    val prefs = remember { PlayerPreferences() }
    val theme by currentTheme()
    val followsCover by remember { Prefs.flow.map { prefs.getTrackDynamicTheme() }.distinctUntilChanged() }
        .collectAsState(initial = prefs.getTrackDynamicTheme())
    val systemDark = isSystemInDarkTheme()
    val isDark = theme.mode == AppThemeMode.DARK || (theme.mode == AppThemeMode.SYSTEM && systemDark)
    val source = when {
        followsCover -> ColorSource.COVER
        theme.palette != null -> ColorSource.PALETTE
        theme.style.startsWith(WINDOWS_ACCENT) -> ColorSource.WINDOWS
        else -> ColorSource.OWN
    }
    ForgetPreviews(theme)

    fun applyPalette(palette: ThemePalette) {
        Remembered.palette = palette.id
        prefs.setThemePalette(palette.id, palette.seed().toArgb())
        // A palette with both sides follows the mode in use; the others bring their own.
        if (!palette.has(isDark)) prefs.setThemeMode(if (isDark) AppThemeMode.LIGHT else AppThemeMode.DARK)
    }

    fun switchTo(target: ColorSource) {
        if (target == source) return
        if (source == ColorSource.OWN) Remembered.own = theme
        prefs.setTrackDynamicTheme(target == ColorSource.COVER)
        when (target) {
            ColorSource.COVER -> prefs.setDynamicTheme(true)
            ColorSource.WINDOWS -> prefs.setColorStyle("$WINDOWS_ACCENT ${parseMaterialKolorPaletteStyle(theme.style).name}")
            ColorSource.PALETTE -> applyPalette(ThemePalettes.byId(Remembered.palette ?: theme.palette) ?: ThemePalettes.all.first())
            ColorSource.OWN -> {
                val own = Remembered.own ?: theme.copy(style = parseMaterialKolorPaletteStyle(theme.style).name)
                prefs.setKeyColor(own.seed)
                prefs.setColorStyle(own.style)
                prefs.setThemeColors(isDark = true, ThemeColors.encode(own.darkSlots))
                prefs.setThemeColors(isDark = false, ThemeColors.encode(own.lightSlots))
            }
        }
    }

    SettingsCard(str("theme_mode_title"), highlightKey = "theme_mode_title") {
        Choices(
            options = Brightness.entries,
            selected = Brightness.entries.first { it.mode == theme.mode && (it.mode != AppThemeMode.DARK || (it == Brightness.AMOLED) == theme.pureBlack) },
            icon = { it.icon }, labelKey = { it.labelKey },
        ) {
            prefs.setThemeMode(it.mode)
            prefs.setPureBlack(it == Brightness.AMOLED)
        }
    }

    SettingsCard(str("theme_source_title"), highlightKey = "theme_source_title") {
        Choices(
            options = ColorSource.entries.filter { it != ColorSource.WINDOWS || isWindows }, selected = source,
            icon = { it.icon }, labelKey = { it.labelKey }, onSelect = ::switchTo,
        )
        Muted(str(source.subtitleKey))
        when (source) {
            ColorSource.OWN -> SeedPicker(prefs, theme.seed)
            ColorSource.PALETTE -> Palettes(theme.palette, isDark, ::applyPalette)
            else -> Unit
        }
    }

    if (source != ColorSource.PALETTE) {
        val accent by WindowsThemeManager.accentColor.collectAsState()
        val seed = when (source) {
            ColorSource.COVER -> ThemeState.coverSeedColor
            ColorSource.WINDOWS -> accent?.toArgb()
            else -> null
        } ?: theme.seed
        StyleCard(prefs, theme, seed, isDark, prefix = if (source == ColorSource.WINDOWS) "$WINDOWS_ACCENT " else "")
    }

    // Under the cover's colours these would not show.
    if (source != ColorSource.COVER) SlotsCard(prefs, theme, isDark)
}

/** The colour and the Material 3 style alone, for the editor of the first launch. */
@Composable
fun MaterialThemeEditor() {
    val prefs = remember { PlayerPreferences() }
    val theme by currentTheme()
    val isDark = theme.mode == AppThemeMode.DARK || (theme.mode == AppThemeMode.SYSTEM && isSystemInDarkTheme())
    ForgetPreviews(theme)
    SettingsCard(str("theme_source_own")) { SeedPicker(prefs, theme.seed) }
    StyleCard(prefs, theme, theme.seed, isDark, prefix = "")
}

/** A colour being dragged is dropped once the settings have caught up with it, or when the page closes. */
@Composable
private fun ForgetPreviews(theme: KittyTheme) {
    fun forget() {
        ThemeState.previewKeyColor = null
        ThemeState.previewSlots = null
    }
    LaunchedEffect(theme) { forget() }
    DisposableEffect(Unit) { onDispose { forget() } }
}

/** A titled block that looks like the settings groups of every other page. */
@Composable
internal fun SettingsCard(title: String, highlightKey: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        SettingsGroupTitle(title, Modifier.settingHighlight(highlightKey))
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(14.dp), content = content)
        }
    }
}

/** One choice among a few, across the whole width; icons go first when there is no room for them and the words. */
@Composable
private fun <T> Choices(options: List<T>, selected: T, icon: (T) -> ImageVector, labelKey: (T) -> String, onSelect: (T) -> Unit) {
    BoxWithConstraints {
        val roomy = maxWidth >= 640.dp
        ExpressiveConnectedButtonGroup(
            options = options, selectedOption = selected, onOptionSelected = onSelect, fillMaxWidth = true,
            contentPadding = PaddingValues(horizontal = if (roomy) 16.dp else 6.dp, vertical = 12.dp),
            iconProvider = if (roomy) ({ Icon(icon(it), contentDescription = null, modifier = Modifier.size(18.dp)) }) else null,
            labelProvider = {
                Text(
                    str(labelKey(it)), Modifier.settingHighlight(labelKey(it)), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = if (roomy) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                )
            },
        )
    }
}

@Composable
private fun Muted(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

// ---------------------------------------------------------------- the starting colour

@Composable
private fun SeedPicker(prefs: PlayerPreferences, seed: Int) {
    val s = MaterialTheme.colorScheme
    val isPreset = seedPresets.any { it.second == seed }
    var picking by remember { mutableStateOf(!isPreset) }
    var restarts by remember { mutableIntStateOf(0) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        seedPresets.forEach { (nameKey, color) ->
            Tip(str(nameKey)) {
                Swatch(Color(color), seed == color, Modifier.settingHighlight(nameKey, CircleShape)) {
                    prefs.setKeyColor(color)
                    restarts++
                }
            }
        }
        Tip(str("theme_pick_color")) {
            Swatch(if (isPreset) s.surfaceContainerHighest else Color(seed), !isPreset, icon = Icons.Rounded.Palette) { picking = !picking }
        }
    }
    AnimatedVisibility(picking) {
        key(restarts) {
            ColorEditor(
                initial = Color(seed),
                onDraft = { ThemeState.previewKeyColor = it.toArgb() },
                onDone = { prefs.setKeyColor(it.toArgb()) },
            )
        }
    }
}

@Composable
private fun Swatch(color: Color, isSelected: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    val mark = ThemeColors.readable(color, listOf(color))
    Box(
        modifier.size(48.dp).border(3.dp, if (isSelected) s.primary else Color.Transparent, CircleShape)
            .padding(if (isSelected) 6.dp else 0.dp).clip(CircleShape).background(color)
            .clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand).semantics { selected = isSelected },
        Alignment.Center,
    ) {
        if (icon != null) Icon(icon, str("theme_pick_color"), Modifier.size(20.dp), tint = mark)
        else if (isSelected) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = mark)
    }
}

// ---------------------------------------------------------------- the Material 3 style

@Composable
private fun StyleCard(prefs: PlayerPreferences, theme: KittyTheme, seed: Int, isDark: Boolean, prefix: String) {
    SettingsCard(str("theme_style_title"), highlightKey = "pref_color_style_title") {
        Muted(str("theme_style_sub"))
        val current = parseMaterialKolorPaletteStyle(theme.style)
        // Each style painted with what it really makes of the current colour. Nine whole schemes are worked out for
        // that, so off the UI thread: the whole app is taking on the new colours at that very moment.
        val tiles by produceState(emptyMap<PaletteStyle, TileColors>(), seed, isDark, theme.pureBlack, theme.spec) {
            value = withContext(Dispatchers.Default) {
                PaletteStyle.entries.associateWith { previewScheme(isDark, theme.pureBlack, seed, it.name, null, emptyMap(), theme.spec).tile() }
            }
        }
        val waiting = MaterialTheme.colorScheme.tile()
        AdaptiveGrid(PaletteStyle.entries, minWidth = 210.dp, spacing = 10.dp, maxColumns = 3) { style ->
            ThemeTile(
                name = style.name.replace(Regex("(?<=[a-z])(?=[A-Z])"), " "),
                description = str("theme_style_" + style.name.lowercase()),
                colors = tiles[style] ?: waiting,
                shapes = styleShapes.getValue(style),
                isSelected = style == current,
                height = 172.dp,
            ) { prefs.setColorStyle(prefix + style.name) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).settingHighlight("pref_color_spec_title")) {
                Text(str("theme_spec_title"), style = MaterialTheme.typography.titleSmall)
                Text(str("theme_spec_sub"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ExpressiveConnectedButtonGroup(
                options = MaterialKolorColorSpecOptions,
                selectedOption = normalizedMaterialKolorColorSpecName(theme.spec),
                onOptionSelected = prefs::setColorSpec,
                labelProvider = { Text(it.removePrefix("SPEC_")) },
            )
        }
    }
}

private fun ColorScheme.tile() = TileColors(secondaryContainer, ThemeColors.readable(onSurface, listOf(secondaryContainer)), primary, onPrimary, tertiary, primaryContainer)

// ---------------------------------------------------------------- ready-made palettes

@Composable
private fun Palettes(current: String?, isDark: Boolean, onApply: (ThemePalette) -> Unit) {
    var showAll by remember { mutableStateOf(false) }
    val shown = remember(showAll, current) {
        val all = ThemePalettes.all
        if (showAll) all else all.take(FEW_PALETTES) + all.drop(FEW_PALETTES).filter { it.id == current }
    }
    AdaptiveGrid(shown, minWidth = 170.dp, spacing = 10.dp, maxColumns = 4) { palette ->
        val side = if (palette.has(isDark)) isDark else !isDark
        ThemeTile(
            name = palette.name,
            description = null,
            colors = remember(palette, side) {
                val ground = palette.color("surface_container", side)
                TileColors(
                    ground, ThemeColors.readable(palette.color("on_surface", side), listOf(ground)),
                    palette.color("primary", side), palette.color("on_primary", side), palette.color("tertiary", side), palette.color("secondary", side),
                )
            },
            // Always the same one for a given palette, whatever is shown around it.
            shapes = paletteShapes[ThemePalettes.all.indexOf(palette) % paletteShapes.size],
            isSelected = palette.id == current,
            height = 132.dp,
        ) { onApply(palette) }
    }
    PillButton(
        if (showAll) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
        if (showAll) str("theme_palettes_less") else str("theme_palettes_all", ThemePalettes.all.size),
        colors = tonalButton(),
    ) { showAll = !showAll }
}

// ---------------------------------------------------------------- one colour at a time

@Composable
private fun SlotsCard(prefs: PlayerPreferences, theme: KittyTheme, isDark: Boolean) {
    val slots = theme.slots(isDark)
    var editing by remember { mutableStateOf<ColorSlot?>(null) }
    var restarts by remember { mutableIntStateOf(0) }
    val scheme = MaterialTheme.colorScheme
    fun store(change: Map<ColorSlot, Color>) = prefs.setThemeColors(isDark, ThemeColors.encode(change))

    SettingsCard(str("theme_slots_title"), highlightKey = "theme_slots_title") {
        Muted(str("theme_slots_sub"))
        AdaptiveGrid(ColorSlot.entries, minWidth = 84.dp, spacing = 4.dp, maxColumns = 8) {
            ColorBlob(it.of(scheme), str(it.labelKey), it == editing, it in slots) { editing = if (editing == it) null else it }
        }
        editing?.let { slot ->
            key(slot, theme.palette, theme.seed, theme.style, theme.mode, restarts) {
                ColorEditor(
                    initial = slot.of(scheme),
                    onDraft = { ThemeState.previewSlots = slots + (slot to it) },
                    onDone = { store(slots + (slot to it)) },
                    onReset = if (slot in slots) ({ restarts++; store(slots - slot) }) else null,
                )
            }
        }
        if (slots.isNotEmpty()) {
            PillButton(Icons.Rounded.RestartAlt, str("theme_slots_reset"), colors = tonalButton()) { restarts++; store(emptyMap()) }
        }
    }
}

/** Hex and three sliders. [onDraft] follows the pointer, [onDone] is the choice itself. */
@Composable
private fun ColorEditor(
    initial: Color,
    onDraft: (Color) -> Unit,
    onDone: (Color) -> Unit,
    onReset: (() -> Unit)? = null,
) {
    val start = remember { initial.toArgb().toHsv() }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var saturation by remember { mutableFloatStateOf(start[1]) }
    var brightness by remember { mutableFloatStateOf(start[2]) }
    var hex by remember { mutableStateOf(ThemeColors.hex(initial)) }
    fun at(h: Float = hue, s: Float = saturation, b: Float = brightness) = Color(hsvToSeedArgb(h, s, b))
    fun show(color: Color) {
        val hsv = color.toArgb().toHsv()
        hue = hsv[0]; saturation = hsv[1]; brightness = hsv[2]
    }
    // The app eases into new colours: until the editor is used, it follows this one to where it ends up.
    var touched by remember { mutableStateOf(false) }
    LaunchedEffect(initial) { if (!touched) { show(initial); hex = ThemeColors.hex(initial) } }
    fun moved() { touched = true; hex = ThemeColors.hex(at()); onDraft(at()) }

    val s = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(at()))
            TextField(
                value = hex,
                onValueChange = { typed ->
                    touched = true
                    hex = typed.trim().take(7)
                    // Six digits, so that a half-typed colour is not taken for a short one.
                    if (hex.removePrefix("#").length == 6) ThemeColors.parseHex(hex)?.let { show(it); onDraft(it); onDone(it) }
                },
                isError = ThemeColors.parseHex(hex) == null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = s.surfaceContainerHighest, unfocusedContainerColor = s.surfaceContainerHighest, errorContainerColor = s.surfaceContainerHighest,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
                ),
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.weight(1f).trackTextInput(),
            )
            if (onReset != null) {
                Tip(str("btn_reset")) {
                    FilledTonalIconButton(onReset, modifier = Modifier.size(52.dp), shapes = IconButtonDefaults.shapes()) { Icon(Icons.Rounded.RestartAlt, str("btn_reset")) }
                }
            }
        }
        GradientSlider(str("color_hue_label"), hue, 0f..360f, (0..12).map { at(h = it * 30f, s = 0.75f, b = 0.95f) }, { hue = it; moved() }) { onDone(at()) }
        GradientSlider(str("color_saturation_label"), saturation, 0f..1f, listOf(at(s = 0f), at(s = 1f)), { saturation = it; moved() }) { onDone(at()) }
        GradientSlider(str("color_brightness_label"), brightness, 0f..1f, listOf(Color.Black, at(b = 1f)), { brightness = it; moved() }) { onDone(at()) }
    }
}
