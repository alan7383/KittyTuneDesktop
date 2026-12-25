package com.alananasss.kittytune.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.platform.Font
import com.alananasss.kittytune.R
import com.alananasss.kittytune.data.local.LyricsFont

val Typography = Typography()

// Only when the font cannot be had as a file (see BundledFontFile): every weight then copies it again.
// An object, not a top-level lazy: a lazy's initializer exists as soon as this file's class is loaded,
// and the native image would then embed the font it names even though it never runs there.
private object FontBytes {
    val data: ByteArray by lazy {
        FontBytes::class.java.getResourceAsStream(R.font.kittytune_flex)!!.use { it.readBytes() }
    }
}

/** One weight of the variable font, mapped from its file when there is one. */
@OptIn(ExperimentalTextApi::class)
private fun flexFont(
    identity: String,
    weight: androidx.compose.ui.text.font.FontWeight,
    variationSettings: FontVariation.Settings,
): androidx.compose.ui.text.font.Font {
    val file = BundledFontFile.kittyTuneFlex
    return when {
        file != null -> Font(file = file, weight = weight, variationSettings = variationSettings)
        // Native build without its font file (a damaged install): the default family, not a crash.
        com.alananasss.kittytune.core.NativeImageFlag.ACTIVE -> SystemFontFallback.font(weight)
        else -> Font(identity = identity, data = FontBytes.data, weight = weight, variationSettings = variationSettings)
    }
}

@OptIn(ExperimentalTextApi::class)
fun getDynamicTypography(
    useCustomFont: Boolean,
    wght: Int, wdth: Float, slnt: Float, rond: Float, grad: Float, opsz: Float
): Typography {
    if (!useCustomFont) return Typography

    val customFamily = FontFamily(
        listOf(
            androidx.compose.ui.text.font.FontWeight.W100,
            androidx.compose.ui.text.font.FontWeight.W200,
            androidx.compose.ui.text.font.FontWeight.W300,
            androidx.compose.ui.text.font.FontWeight.W400,
            androidx.compose.ui.text.font.FontWeight.W500,
            androidx.compose.ui.text.font.FontWeight.W600,
            androidx.compose.ui.text.font.FontWeight.W700,
            androidx.compose.ui.text.font.FontWeight.W800,
            androidx.compose.ui.text.font.FontWeight.W900
        ).map { fw ->
            val adjustedWeight = (wght + (fw.weight - 400)).coerceIn(100, 1000)
            flexFont(
                identity = "KittyTuneFlex-$fw-$adjustedWeight-$wdth-$slnt-$rond-$grad-$opsz",
                weight = fw,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(adjustedWeight),
                    FontVariation.width(wdth),
                    FontVariation.slant(slnt),
                    FontVariation.Setting("ROND", rond),
                    FontVariation.Setting("GRAD", grad),
                    FontVariation.Setting("opsz", opsz)
                )
            )
        }
    )

    val customFamilyRounded = FontFamily(
        listOf(
            androidx.compose.ui.text.font.FontWeight.W100,
            androidx.compose.ui.text.font.FontWeight.W200,
            androidx.compose.ui.text.font.FontWeight.W300,
            androidx.compose.ui.text.font.FontWeight.W400,
            androidx.compose.ui.text.font.FontWeight.W500,
            androidx.compose.ui.text.font.FontWeight.W600,
            androidx.compose.ui.text.font.FontWeight.W700,
            androidx.compose.ui.text.font.FontWeight.W800,
            androidx.compose.ui.text.font.FontWeight.W900
        ).map { fw ->
            val adjustedWeight = (wght + (fw.weight - 400)).coerceIn(100, 1000)
            flexFont(
                identity = "KittyTuneFlexRounded-$fw-$adjustedWeight-$wdth-$slnt-$grad-$opsz",
                weight = fw,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(adjustedWeight),
                    FontVariation.width(wdth),
                    FontVariation.slant(slnt),
                    FontVariation.Setting("ROND", 100f),
                    FontVariation.Setting("GRAD", grad),
                    FontVariation.Setting("opsz", opsz)
                )
            )
        }
    )

    return Typography(
        displayLarge = Typography.displayLarge.copy(fontFamily = customFamilyRounded),
        displayMedium = Typography.displayMedium.copy(fontFamily = customFamilyRounded),
        displaySmall = Typography.displaySmall.copy(fontFamily = customFamilyRounded),
        headlineLarge = Typography.headlineLarge.copy(fontFamily = customFamilyRounded),
        headlineMedium = Typography.headlineMedium.copy(fontFamily = customFamilyRounded),
        headlineSmall = Typography.headlineSmall.copy(fontFamily = customFamilyRounded),
        titleLarge = Typography.titleLarge.copy(fontFamily = customFamilyRounded),
        titleMedium = Typography.titleMedium.copy(fontFamily = customFamilyRounded),
        titleSmall = Typography.titleSmall.copy(fontFamily = customFamilyRounded),
        bodyLarge = Typography.bodyLarge.copy(fontFamily = customFamily),
        bodyMedium = Typography.bodyMedium.copy(fontFamily = customFamily),
        bodySmall = Typography.bodySmall.copy(fontFamily = customFamily),
        labelLarge = Typography.labelLarge.copy(fontFamily = customFamily),
        labelMedium = Typography.labelMedium.copy(fontFamily = customFamily),
        labelSmall = Typography.labelSmall.copy(fontFamily = customFamily)
    )
}

@OptIn(ExperimentalTextApi::class)
private fun loadLyricsFontFamily(): FontFamily =
    try {
        val weights = listOf(
            androidx.compose.ui.text.font.FontWeight.W100,
            androidx.compose.ui.text.font.FontWeight.W200,
            androidx.compose.ui.text.font.FontWeight.W300,
            androidx.compose.ui.text.font.FontWeight.W400,
            androidx.compose.ui.text.font.FontWeight.W500,
            androidx.compose.ui.text.font.FontWeight.W600,
            androidx.compose.ui.text.font.FontWeight.W700,
            androidx.compose.ui.text.font.FontWeight.W800,
            androidx.compose.ui.text.font.FontWeight.W900
        )
        val file = com.alananasss.kittytune.core.BundledResources.resolveFile("fonts/sfprodisplaybold.ttf")
        if (file != null) {
            FontFamily(weights.map { fw -> Font(file = file, weight = fw) })
        } else {
            val bytes = com.alananasss.kittytune.core.BundledResources.readBytes("fonts/sfprodisplaybold.ttf")
            if (bytes != null) {
                FontFamily(weights.map { fw -> Font(identity = "sfprodisplaybold-$fw", data = bytes, weight = fw) })
            } else {
                FontFamily.Default
            }
        }
    } catch (_: Exception) {
        FontFamily.Default
    }

val LyricsFontFamily: FontFamily by lazy(::loadLyricsFontFamily)

val LocalLyricsFontFamily = compositionLocalOf { LyricsFontFamily }

@Composable
fun rememberLyricsFontFamily(lyricsFont: LyricsFont): FontFamily {
    val appFontFamily = MaterialTheme.typography.headlineMedium.fontFamily ?: FontFamily.Default
    return remember(lyricsFont, appFontFamily) {
        when (lyricsFont) {
            LyricsFont.APPLE -> LyricsFontFamily
            LyricsFont.APP_DEFAULT -> appFontFamily
        }
    }
}


private object SystemFontFallback {
    @OptIn(ExperimentalTextApi::class)
    fun font(weight: androidx.compose.ui.text.font.FontWeight): androidx.compose.ui.text.font.Font =
        androidx.compose.ui.text.platform.SystemFont("Segoe UI", weight)
}

/**
 * Lazy variable-font presets derived from the bundled Google Sans Flex typeface (file-mapped via
 * [BundledFontFile], never eagerly embedded). Inspired by ii-p3drovfx's expressive display axes.
 *
 * Compose Desktop's `PlatformFont.cacheKey` hashes `(class, identity, weight.weight, style)` without
 * `variationSettings`, and `FileFont.identity` is the file path. Assigning unique weights outside
 * `W100..W900` prevents colliding with `getDynamicTypography`'s cached `W900` typeface while keeping
 * Skia's zero-copy file mapping intact.
 */
@OptIn(ExperimentalTextApi::class)
object ExpressiveFlexFonts {
    val CONDENSED_WEIGHT = androidx.compose.ui.text.font.FontWeight(861)
    val EDITORIAL_WEIGHT = androidx.compose.ui.text.font.FontWeight(901)
    val ROUNDED_WEIGHT = androidx.compose.ui.text.font.FontWeight(881)

    val condensedDigits: FontFamily by lazy {
        FontFamily(
            flexFont(
                identity = "KittyTuneFlex-CondensedDigits",
                weight = CONDENSED_WEIGHT,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(860),
                    FontVariation.width(52f),
                    FontVariation.Setting("ROND", 100f),
                    FontVariation.Setting("opsz", 144f),
                ),
            )
        )
    }

    val editorialItalic: FontFamily by lazy {
        FontFamily(
            flexFont(
                identity = "KittyTuneFlex-EditorialItalic",
                weight = EDITORIAL_WEIGHT,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(900),
                    FontVariation.width(78f),
                    FontVariation.slant(-10f),
                    FontVariation.Setting("ROND", 0f),
                    FontVariation.Setting("opsz", 144f),
                ),
            )
        )
    }

    val roundedDisplay: FontFamily by lazy {
        FontFamily(
            flexFont(
                identity = "KittyTuneFlex-RoundedDisplay",
                weight = ROUNDED_WEIGHT,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(880),
                    FontVariation.width(108f),
                    FontVariation.Setting("ROND", 100f),
                    FontVariation.Setting("opsz", 144f),
                ),
            )
        )
    }
}

/**
 * The digits of an alarm, from thin (off) to heavy (on) in even steps, so that a time swells into its bold cut
 * as its alarm is switched on. One cached cut per step: a new variation for every frame would be a new typeface.
 */
@OptIn(ExperimentalTextApi::class)
object AlarmDigitFonts {
    const val LAST = 8

    /** Not a weight any other cut of this font declares: the font cache tells cuts apart by their weight. */
    fun weight(step: Int) = androidx.compose.ui.text.font.FontWeight(241 + step * 76)

    private val families = List(LAST + 1) { step ->
        lazy {
            FontFamily(
                flexFont(
                    identity = "KittyTuneFlex-AlarmDigits-$step",
                    weight = weight(step),
                    variationSettings = FontVariation.Settings(
                        FontVariation.weight(240 + step * 76),
                        FontVariation.width(58f + step),
                        FontVariation.Setting("ROND", 100f),
                        FontVariation.Setting("opsz", 144f),
                    ),
                )
            )
        }
    }

    fun family(step: Int): FontFamily = families[step].value
}
