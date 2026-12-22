package com.alananasss.kittytune.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.alananasss.kittytune.data.local.AppThemeMode
import com.alananasss.kittytune.data.theme.SlotColors
import com.alananasss.kittytune.data.theme.ThemePalette
import com.alananasss.kittytune.data.theme.ThemePalettes
import com.alananasss.kittytune.data.theme.madeReadable
import com.alananasss.kittytune.data.theme.withSlots
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme
import com.materialkolor.scheme.DynamicScheme

object ThemeState {
    var previewKeyColor by mutableStateOf<Int?>(null)

    /** The hand-set colours while one of them is being dragged, shown before they are saved. */
    var previewSlots by mutableStateOf<SlotColors?>(null)

    /** Dominant color extracted from the current track artwork (null = none). */
    var coverSeedColor by mutableStateOf<Int?>(null)

    /**
     * Several of the artwork's colours, brightest first, for the full player's moving background.
     *
     * Separate from [coverSeedColor] because they answer different questions: the seed is "what colour is this
     * record", which is what a Material palette wants, and this is "what colours are *in* it", which is what
     * a mesh gradient wants. Deriving the second from the first is what produced a flat grey rectangle for a
     * black sleeve (issue #33).
     *
     * Empty until a cover has been read, and empty again for a track with no real artwork.
     */
    var coverMeshColors by mutableStateOf<List<Int>>(emptyList())
}

internal val KittyTuneDefaultSeedColor = Color(0xFF1565C0)

/**
 * How long the palette takes to travel to a new cover's colour. Long enough to read as a
 * transition rather than a flash, short enough that the app has finished changing before you have
 * finished looking at the new track.
 */
private const val SEED_TRANSITION_MS = 450

/** The near-black the player draws its icons in once a cover is bright enough to need it. */
internal val DarkContentColor = Color(0xFF1D1B20)

private const val CONTENT_FLIP_LOW = 0.28f
private const val CONTENT_FLIP_HIGH = 0.52f

/**
 * The icon colour to draw on top of [background], blended rather than switched.
 *
 * Use this instead of comparing `background.luminance()` to a threshold whenever [background] is itself
 * animated: because the input is a lerp, the result follows the fill frame by frame and no separate
 * animation is needed. Still correct on a static background, where it simply returns white or
 * [DarkContentColor].
 */
internal fun blendedContentColorOn(background: Color): Color {
    val progress = ((background.luminance() - CONTENT_FLIP_LOW) / (CONTENT_FLIP_HIGH - CONTENT_FLIP_LOW))
        .coerceIn(0f, 1f)
    return androidx.compose.ui.graphics.lerp(Color.White, DarkContentColor, progress)
}

internal val MaterialKolorColorSpecOptions = listOf("SPEC_2025", "SPEC_2021")

/** The colour style that follows Windows' accent. A palette style can come after it: "Windows Accent Vibrant". */
internal const val WINDOWS_ACCENT = "Windows Accent"

internal fun parseMaterialKolorPaletteStyle(colorStyle: String): PaletteStyle {
    val name = colorStyle.trim().removePrefix(WINDOWS_ACCENT).trim()
    return PaletteStyle.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
        ?: if (colorStyle.startsWith(WINDOWS_ACCENT)) PaletteStyle.Fidelity else PaletteStyle.Expressive
}

internal fun parseMaterialKolorColorSpec(colorSpec: String): ColorSpec.SpecVersion =
    when (colorSpec.trim().uppercase()) {
        "SPEC_2021", "2021", "MATERIAL_2021" -> ColorSpec.SpecVersion.SPEC_2021
        "SPEC_2025", "2025", "MATERIAL_2025", "DEFAULT" -> ColorSpec.SpecVersion.SPEC_2025
        else -> ColorSpec.SpecVersion.SPEC_2025
    }

internal fun normalizedMaterialKolorColorSpecName(colorSpec: String): String =
    when (parseMaterialKolorColorSpec(colorSpec)) {
        ColorSpec.SpecVersion.SPEC_2021 -> "SPEC_2021"
        ColorSpec.SpecVersion.SPEC_2025 -> "SPEC_2025"
    }

@Composable
internal fun rememberSoundTuneColorScheme(
    useDarkTheme: Boolean,
    dynamicColor: Boolean,
    trackDynamicColor: Boolean = false,
    pureBlack: Boolean,
    keyColor: Int,
    colorStyle: String,
    colorSpec: String,
    palette: String? = null,
    slots: SlotColors = emptyMap(),
): ColorScheme {
    // Artwork seed is only used when track-based dynamic color is enabled.
    val coverSeed = if (trackDynamicColor) ThemeState.coverSeedColor else null

    val wantsWindowsAccent = colorStyle.contains("windows", ignoreCase = true)
    if (!wantsWindowsAccent) {
        com.alananasss.kittytune.data.theme.WindowsThemeManager.stopWatching()
    }
    val isWindowsHost = remember { System.getProperty("os.name").lowercase().contains("win") }

    // The cover and the key colour being dragged both win over a ready-made palette and the hand-set colours.
    val ownColors = coverSeed == null && ThemeState.previewKeyColor == null
    val chosenPalette = if (ownColors) ThemePalettes.byId(palette) else null

    val base = when {
        chosenPalette != null -> remember(chosenPalette, useDarkTheme, pureBlack) {
            paletteScheme(chosenPalette, useDarkTheme, pureBlack)
        }
        coverSeed == null && colorStyle.contains("end4", ignoreCase = true) -> {
            val end4Colors by com.alananasss.kittytune.data.theme.End4ThemeManager.colorsMap.collectAsState()
            @Suppress("UNUSED_VARIABLE")
            val unused = end4Colors
            val fallbackScheme = rememberDynamicColorScheme(
                seedColor = KittyTuneDefaultSeedColor,
                isDark = useDarkTheme,
                isAmoled = pureBlack,
                style = PaletteStyle.Expressive,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
                platform = DynamicScheme.Platform.PHONE,
            )
            com.alananasss.kittytune.data.theme.End4ThemeManager.buildColorScheme(fallbackScheme, pureBlack && useDarkTheme)
        }
        coverSeed == null && wantsWindowsAccent && isWindowsHost -> {
            com.alananasss.kittytune.data.theme.WindowsThemeManager.startWatching()
            val winColor by com.alananasss.kittytune.data.theme.WindowsThemeManager.accentColor.collectAsState()
            val effectiveWinColor = ThemeState.previewKeyColor?.let { Color(it) } ?: winColor ?: KittyTuneDefaultSeedColor
            val specVersion = remember(colorSpec) { parseMaterialKolorColorSpec(colorSpec) }

            rememberDynamicColorScheme(
                seedColor = effectiveWinColor,
                isDark = useDarkTheme,
                isAmoled = pureBlack,
                style = parseMaterialKolorPaletteStyle(colorStyle),
                specVersion = specVersion,
                platform = DynamicScheme.Platform.PHONE,
                modifyColorScheme = { scheme ->
                    if (pureBlack && useDarkTheme) scheme.withAmoledSurfaces() else scheme
                }
            )
        }
        else -> {
            val style = remember(colorStyle) { parseMaterialKolorPaletteStyle(colorStyle) }
            val specVersion = remember(colorSpec) { parseMaterialKolorColorSpec(colorSpec) }

            val effectiveKeyColor = ThemeState.previewKeyColor ?: keyColor
            // The whole palette is seeded from the current track's dominant artwork colour, falling
            // back to the user's key colour when there is none.
            val seedColor = remember(effectiveKeyColor, coverSeed, useDarkTheme) {
                when {
                    coverSeed != null -> Color(coverSeed)
                    effectiveKeyColor != 0 -> Color(effectiveKeyColor)
                    else -> KittyTuneDefaultSeedColor
                }
            }

            rememberDynamicColorScheme(
                seedColor = seedColor,
                isDark = useDarkTheme,
                isAmoled = pureBlack,
                style = style,
                specVersion = specVersion,
                platform = DynamicScheme.Platform.PHONE,
                modifyColorScheme = { scheme ->
                    if (pureBlack && useDarkTheme) scheme.withAmoledSurfaces() else scheme
                }
            )
        }
    }

    val shownSlots = ThemeState.previewSlots ?: slots
    val target = if (ownColors && shownSlots.isNotEmpty()) remember(base, shownSlots) { base.withSlots(shownSlots) } else base

    // Only a new cover eases in. Every step of that composes the whole app again, 40 ms each, which is far too slow
    // to follow a pointer in the colour picker and made every click on a colour or a style stutter.
    return target.easedInto(instant = coverSeed == null || ThemeState.previewKeyColor != null)
}

/** [palette] on the asked side; a palette without one gets a scheme generated from its main colour. */
internal fun paletteScheme(palette: ThemePalette, isDark: Boolean, pureBlack: Boolean): ColorScheme {
    val generated = dynamicColorScheme(
        seedColor = palette.seed(),
        isDark = isDark,
        isAmoled = pureBlack,
        style = PaletteStyle.TonalSpot,
    )
    val scheme = palette.applyTo(generated, isDark).madeReadable()
    return if (pureBlack && isDark) scheme.withAmoledSurfaces() else scheme
}

/** The scheme these settings give, worked out in one go: for thumbnails, which show looks that are not in use. */
internal fun previewScheme(
    isDark: Boolean,
    pureBlack: Boolean,
    keyColor: Int,
    colorStyle: String,
    palette: String?,
    slots: SlotColors,
    colorSpec: String = "SPEC_2025",
): ColorScheme {
    val base = ThemePalettes.byId(palette)?.let { paletteScheme(it, isDark, pureBlack) } ?: dynamicColorScheme(
        seedColor = com.alananasss.kittytune.data.theme.WindowsThemeManager.accentColor.value?.takeIf { colorStyle.startsWith(WINDOWS_ACCENT) }
            ?: if (keyColor != 0) Color(keyColor) else KittyTuneDefaultSeedColor,
        isDark = isDark,
        isAmoled = pureBlack,
        style = parseMaterialKolorPaletteStyle(colorStyle),
        specVersion = parseMaterialKolorColorSpec(colorSpec),
        platform = DynamicScheme.Platform.PHONE,
    ).let { if (pureBlack && isDark) it.withAmoledSurfaces() else it }
    return base.withSlots(slots)
}

/**
 * Smoothly interpolates between [unselectedColor] and [selectedColor] by animating only the 0..1
 * state factor rather than the resolved colors themselves.
 *
 * Wrapping `MaterialTheme.colorScheme` tokens in `animateColorAsState` causes buttons, tabs, and
 * pills to restart their tween on every frame of a dynamic theme transition and lag behind the
 * background surfaces. Animating only the scalar progress keeps controls synchronized with theme
 * changes while preserving smooth selection and hover animations.
 */
@Composable
fun animatePaletteColor(
    selected: Boolean,
    selectedColor: Color,
    unselectedColor: Color,
    animationSpec: AnimationSpec<Float> = spring(),
    label: String = "paletteColor",
): Color {
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = animationSpec,
        label = label,
    )
    return androidx.compose.ui.graphics.lerp(unselectedColor, selectedColor, progress)
}

/**
 * Eases the palette towards this scheme instead of repainting the app in a single frame.
 *
 * The interpolation is over the resolved colours, not over the seed. Building a scheme from a seed
 * costs about 5 ms here, a third of a 60 Hz frame, so animating the seed would mean paying that on
 * every frame of the transition. Both ends of the interpolation are schemes materialkolor built, so
 * lerping between them stays coherent while costing a lerp per slot.
 */
@Composable
private fun ColorScheme.easedInto(instant: Boolean): ColorScheme {
    val spec: AnimationSpec<Color> = remember(instant) {
        if (instant) snap() else tween(durationMillis = SEED_TRANSITION_MS, easing = FastOutSlowInEasing)
    }

    @Composable
    fun ease(color: Color, label: String): Color =
        animateColorAsState(targetValue = color, animationSpec = spec, label = label).value

    return copy(
        primary = ease(primary, "primary"),
        onPrimary = ease(onPrimary, "onPrimary"),
        primaryContainer = ease(primaryContainer, "primaryContainer"),
        onPrimaryContainer = ease(onPrimaryContainer, "onPrimaryContainer"),
        inversePrimary = ease(inversePrimary, "inversePrimary"),
        secondary = ease(secondary, "secondary"),
        onSecondary = ease(onSecondary, "onSecondary"),
        secondaryContainer = ease(secondaryContainer, "secondaryContainer"),
        onSecondaryContainer = ease(onSecondaryContainer, "onSecondaryContainer"),
        tertiary = ease(tertiary, "tertiary"),
        onTertiary = ease(onTertiary, "onTertiary"),
        tertiaryContainer = ease(tertiaryContainer, "tertiaryContainer"),
        onTertiaryContainer = ease(onTertiaryContainer, "onTertiaryContainer"),
        background = ease(background, "background"),
        onBackground = ease(onBackground, "onBackground"),
        surface = ease(surface, "surface"),
        onSurface = ease(onSurface, "onSurface"),
        surfaceVariant = ease(surfaceVariant, "surfaceVariant"),
        onSurfaceVariant = ease(onSurfaceVariant, "onSurfaceVariant"),
        surfaceTint = ease(surfaceTint, "surfaceTint"),
        inverseSurface = ease(inverseSurface, "inverseSurface"),
        inverseOnSurface = ease(inverseOnSurface, "inverseOnSurface"),
        error = ease(error, "error"),
        onError = ease(onError, "onError"),
        errorContainer = ease(errorContainer, "errorContainer"),
        onErrorContainer = ease(onErrorContainer, "onErrorContainer"),
        outline = ease(outline, "outline"),
        outlineVariant = ease(outlineVariant, "outlineVariant"),
        scrim = ease(scrim, "scrim"),
        surfaceBright = ease(surfaceBright, "surfaceBright"),
        surfaceDim = ease(surfaceDim, "surfaceDim"),
        surfaceContainer = ease(surfaceContainer, "surfaceContainer"),
        surfaceContainerHigh = ease(surfaceContainerHigh, "surfaceContainerHigh"),
        surfaceContainerHighest = ease(surfaceContainerHighest, "surfaceContainerHighest"),
        surfaceContainerLow = ease(surfaceContainerLow, "surfaceContainerLow"),
        surfaceContainerLowest = ease(surfaceContainerLowest, "surfaceContainerLowest"),
        primaryFixed = ease(primaryFixed, "primaryFixed"),
        primaryFixedDim = ease(primaryFixedDim, "primaryFixedDim"),
        onPrimaryFixed = ease(onPrimaryFixed, "onPrimaryFixed"),
        onPrimaryFixedVariant = ease(onPrimaryFixedVariant, "onPrimaryFixedVariant"),
        secondaryFixed = ease(secondaryFixed, "secondaryFixed"),
        secondaryFixedDim = ease(secondaryFixedDim, "secondaryFixedDim"),
        onSecondaryFixed = ease(onSecondaryFixed, "onSecondaryFixed"),
        onSecondaryFixedVariant = ease(onSecondaryFixedVariant, "onSecondaryFixedVariant"),
        tertiaryFixed = ease(tertiaryFixed, "tertiaryFixed"),
        tertiaryFixedDim = ease(tertiaryFixedDim, "tertiaryFixedDim"),
        onTertiaryFixed = ease(onTertiaryFixed, "onTertiaryFixed"),
        onTertiaryFixedVariant = ease(onTertiaryFixedVariant, "onTertiaryFixedVariant"),
    )
}

private fun ColorScheme.withAmoledSurfaces(): ColorScheme =
    copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceContainerLow = Color.Black,
        surfaceContainer = Color.Black,
        surfaceContainerHigh = Color(0xFF121212),
        surfaceContainerHighest = Color(0xFF181818)
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SoundTuneTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    trackDynamicColor: Boolean = false,
    pureBlack: Boolean = false,
    keyColor: Int = 0,
    colorStyle: String = "System",
    colorSpec: String = "SPEC_2025",
    palette: String? = null,
    darkSlots: SlotColors = emptyMap(),
    lightSlots: SlotColors = emptyMap(),
    typography: androidx.compose.material3.Typography = Typography,
    content: @Composable () -> Unit,
) {
    val systemInDark = isSystemInDarkTheme()

    val useDarkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> systemInDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = rememberSoundTuneColorScheme(
        useDarkTheme = useDarkTheme,
        dynamicColor = dynamicColor,
        trackDynamicColor = trackDynamicColor,
        pureBlack = pureBlack,
        keyColor = keyColor,
        colorStyle = colorStyle,
        colorSpec = colorSpec,
        palette = palette,
        slots = if (useDarkTheme) darkSlots else lightSlots,
    )

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        typography = remember(typography) { typography.withDesktopTextRendering() },
        // Menus, tooltips and snackbars use the extra-small shape; the stock 4 dp made every dropdown look
        // square next to the app's 16–28 dp cards, so they all get the same softer corner.
        shapes = androidx.compose.material3.Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        ),
        content = content,
        motionScheme = MotionScheme.expressive(),
    )
}
