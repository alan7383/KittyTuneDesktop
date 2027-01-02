package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.runtime.Composable
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.FullPlayerBgStyle
import com.alananasss.kittytune.data.local.FullPlayerHeartSide
import com.alananasss.kittytune.data.local.FullPlayerInfoAlign
import com.alananasss.kittytune.data.local.FullPlayerLayout
import com.alananasss.kittytune.data.local.FullPlayerTheme
import com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle
import com.alananasss.kittytune.data.local.LyricsAlignment
import com.alananasss.kittytune.data.local.LyricsFont
import com.alananasss.kittytune.data.local.LyricsLook
import com.alananasss.kittytune.data.local.LyricsSurfaceMode
import com.alananasss.kittytune.ui.player.PlayerViewModel
import kotlin.math.roundToInt

/** The settings that exist once per lyrics view, read and written for the view the panel was opened from. */
internal class ModeKnobs(private val vm: PlayerViewModel, private val isFullScreen: Boolean, private val isSidebar: Boolean) {
    private fun <T> pick(fullScreen: T, sidebar: T, central: T): T = when {
        isFullScreen -> fullScreen
        isSidebar -> sidebar
        else -> central
    }

    val isCentral: Boolean get() = !isFullScreen && !isSidebar
    val defaultFontSize: Float get() = pick(42f, 22f, 42f)
    val defaultVerticalOffset: Float get() = pick(0.38f, 0.36f, 0.38f)
    val maxLineSpacing: Float get() = pick(64f, 48f, 48f)
    val maxHorizontalMargin: Float get() = pick(160f, 64f, 64f)

    var font: LyricsFont
        get() = pick(vm.lyricsFullScreenFont, vm.lyricsSidebarFont, vm.lyricsFont)
        set(v) = pick({ vm.updateLyricsFullScreenFont(v) }, { vm.updateLyricsSidebarFont(v) }, { vm.updateLyricsFont(v) })()

    var fontSize: Float
        get() = pick(vm.lyricsFullScreenFontSize, vm.lyricsSidebarFontSize, vm.lyricsFontSize)
        set(v) = pick({ vm.updateLyricsFullScreenFontSize(v) }, { vm.updateLyricsSidebarFontSize(v) }, { vm.updateLyricsFontSize(v) })()

    var centralPosition: LyricsAlignment
        get() = vm.lyricsCentralPosition
        set(v) = vm.updateLyricsCentralPosition(v)

    var alignment: LyricsAlignment
        get() = pick(vm.lyricsFullScreenAlignment, vm.lyricsSidebarAlignment, vm.lyricsAlignment)
        set(v) = pick({ vm.updateLyricsFullScreenAlignment(v) }, { vm.updateLyricsSidebarAlignment(v) }, { vm.updateLyricsAlignment(v) })()

    var lineSpacing: Float
        get() = pick(vm.lyricsFullScreenLineSpacing, vm.lyricsSidebarLineSpacing, vm.lyricsLineSpacing)
        set(v) = pick({ vm.updateLyricsFullScreenLineSpacing(v) }, { vm.updateLyricsSidebarLineSpacing(v) }, { vm.updateLyricsLineSpacing(v) })()

    var horizontalMargin: Float
        get() = pick(vm.lyricsFullScreenHorizontalMargin, vm.lyricsSidebarHorizontalMargin, vm.lyricsHorizontalMargin)
        set(v) = pick({ vm.updateLyricsFullScreenHorizontalMargin(v) }, { vm.updateLyricsSidebarHorizontalMargin(v) }, { vm.updateLyricsHorizontalMargin(v) })()

    var verticalOffset: Float
        get() = pick(vm.lyricsFullScreenVerticalOffset, vm.lyricsSidebarVerticalOffset, vm.lyricsVerticalOffset)
        set(v) = pick({ vm.updateLyricsFullScreenVerticalOffset(v) }, { vm.updateLyricsSidebarVerticalOffset(v) }, { vm.updateLyricsVerticalOffset(v) })()

    var activeScale: Float
        get() = pick(vm.lyricsFullScreenActiveScale, vm.lyricsSidebarActiveScale, vm.lyricsActiveScale)
        set(v) = pick({ vm.updateLyricsFullScreenActiveScale(v) }, { vm.updateLyricsSidebarActiveScale(v) }, { vm.updateLyricsActiveScale(v) })()

    var lineBlur: Boolean
        get() = pick(vm.lyricsFullScreenLineBlurEnabled, vm.lyricsSidebarLineBlurEnabled, vm.lyricsLineBlurEnabled)
        set(v) = pick({ vm.updateLyricsFullScreenLineBlurEnabled(v) }, { vm.updateLyricsSidebarLineBlurEnabled(v) }, { vm.updateLyricsLineBlurEnabled(v) })()

    var wordSync: Boolean
        get() = pick(vm.lyricsFullScreenWordSyncEnabled, vm.lyricsSidebarWordSyncEnabled, vm.isWordSyncEnabled)
        set(v) = pick({ vm.toggleFullScreenWordSync(v) }, { vm.toggleSidebarWordSync(v) }, { vm.toggleWordSync(v) })()

    var appleEffect: Boolean
        get() = pick(vm.lyricsFullScreenAppleMusicEffectEnabled, vm.lyricsSidebarAppleMusicEffectEnabled, vm.isAppleMusicEffectEnabled)
        set(v) = pick({ vm.toggleFullScreenAppleMusicEffect(v) }, { vm.toggleSidebarAppleMusicEffect(v) }, { vm.toggleAppleMusicEffect(v) })()

    var duetView: Boolean
        get() = pick(vm.lyricsFullScreenDuetViewEnabled, vm.lyricsSidebarDuetViewEnabled, vm.isDuetViewEnabled)
        set(v) = pick({ vm.toggleFullScreenDuetView(v) }, { vm.toggleSidebarDuetView(v) }, { vm.toggleDuetView(v) })()

    var splitBackingVocals: Boolean
        get() = pick(vm.lyricsFullScreenSplitBackingVocals, vm.lyricsSidebarSplitBackingVocals, vm.lyricsSplitBackingVocals)
        set(v) = pick({ vm.updateLyricsFullScreenSplitBackingVocals(v) }, { vm.updateLyricsSidebarSplitBackingVocals(v) }, { vm.updateLyricsSplitBackingVocals(v) })()

    var revealWords: Boolean
        get() = pick(vm.lyricsFullScreenRevealWords, vm.lyricsSidebarRevealWords, vm.lyricsRevealWords)
        set(v) = pick({ vm.updateLyricsFullScreenRevealWords(v) }, { vm.updateLyricsSidebarRevealWords(v) }, { vm.updateLyricsRevealWords(v) })()

    var sweepEnabled: Boolean
        get() = pick(vm.lyricsFullScreenSweepEnabled, vm.lyricsSidebarSweepEnabled, vm.lyricsSweepEnabled)
        set(v) = pick({ vm.updateLyricsFullScreenSweepEnabled(v) }, { vm.updateLyricsSidebarSweepEnabled(v) }, { vm.updateLyricsSweepEnabled(v) })()

    var instrumentalIndicator: InstrumentalIndicatorStyle
        get() = pick(vm.lyricsFullScreenInstrumentalIndicatorStyle, vm.lyricsSidebarInstrumentalIndicatorStyle, vm.instrumentalIndicatorStyle)
        set(v) = pick({ vm.updateLyricsFullScreenInstrumentalIndicatorStyle(v) }, { vm.updateLyricsSidebarInstrumentalIndicatorStyle(v) }, { vm.updateInstrumentalIndicatorStyle(v) })()

    var lrcBounce: Boolean
        get() = pick(vm.lyricsFullScreenLrcBounceEnabled, vm.lyricsSidebarLrcBounceEnabled, vm.lyricsLrcBounceEnabled)
        set(v) = pick({ vm.updateLyricsFullScreenLrcBounceEnabled(v) }, { vm.updateLyricsSidebarLrcBounceEnabled(v) }, { vm.updateLyricsLrcBounceEnabled(v) })()

    var bounceFactor: Float
        get() = pick(vm.lyricsFullScreenBounceFactor, vm.lyricsSidebarBounceFactor, vm.lyricsBounceFactor)
        set(v) = pick({ vm.updateLyricsFullScreenBounceFactor(v) }, { vm.updateLyricsSidebarBounceFactor(v) }, { vm.updateLyricsBounceFactor(v) })()

    private val surface = pick(LyricsSurfaceMode.FULLSCREEN, LyricsSurfaceMode.SIDEBAR, LyricsSurfaceMode.CENTRAL)

    var look: LyricsLook
        get() = vm.lyricsLook(surface)
        set(v) = vm.updateLyricsLook(surface, v)

    var glowFactor: Float
        get() = pick(vm.lyricsFullScreenGlowFactor, vm.lyricsSidebarGlowFactor, vm.lyricsGlowFactor)
        set(v) = pick({ vm.updateLyricsFullScreenGlowFactor(v) }, { vm.updateLyricsSidebarGlowFactor(v) }, { vm.updateLyricsGlowFactor(v) })()

    var fillTransitionWidth: Float
        get() = pick(vm.lyricsFullScreenFillTransitionWidth, vm.lyricsSidebarFillTransitionWidth, vm.lyricsFillTransitionWidth)
        set(v) = pick({ vm.updateLyricsFullScreenFillTransitionWidth(v) }, { vm.updateLyricsSidebarFillTransitionWidth(v) }, { vm.updateLyricsFillTransitionWidth(v) })()

    var romanization: Boolean
        get() = pick(vm.lyricsFullScreenRomanizationEnabled, vm.lyricsSidebarRomanizationEnabled, vm.isRomanizationEnabled)
        set(v) = pick({ vm.toggleFullScreenRomanization(v) }, { vm.toggleSidebarRomanization(v) }, { vm.toggleRomanization(v) })()

    var translation: Boolean
        get() = pick(vm.lyricsFullScreenTranslationEnabled, vm.lyricsSidebarTranslationEnabled, vm.isLyricsTranslationEnabled)
        set(v) = pick({ vm.toggleFullScreenLyricsTranslation(v) }, { vm.toggleSidebarLyricsTranslation(v) }, { vm.toggleLyricsTranslation(v) })()

    /** The name of the view these settings belong to. */
    val viewLabel: String get() = str(pick("lyrics_mode_fullscreen", "lyrics_mode_sidebar", "lyrics_mode_central"))

    fun resetTypography() = vm.resetLyricsTypography(isFullScreen = isFullScreen, isSidebar = isSidebar)
}

@Composable
internal fun bgStyleLabel(style: FullPlayerBgStyle): String = when (style) {
    FullPlayerBgStyle.APPLE_MUSIC -> str("full_player_bg_apple_music")
    FullPlayerBgStyle.BLUR -> str("full_player_bg_blur")
    FullPlayerBgStyle.GRADIENT -> str("full_player_bg_gradient")
    FullPlayerBgStyle.PURE_BLACK -> str("full_player_bg_pure_black")
}

@Composable
internal fun infoAlignLabel(align: FullPlayerInfoAlign): String = when (align) {
    FullPlayerInfoAlign.START -> str("full_player_align_left")
    FullPlayerInfoAlign.CENTER -> str("full_player_align_centre")
    FullPlayerInfoAlign.END -> str("full_player_align_right")
}

@Composable
internal fun heartSideLabel(side: FullPlayerHeartSide): String = when (side) {
    FullPlayerHeartSide.START -> str("full_player_align_left")
    FullPlayerHeartSide.END -> str("full_player_align_right")
}

@Composable
internal fun themeLabel(theme: FullPlayerTheme): String = when (theme) {
    FullPlayerTheme.APPLE_MUSIC -> str("full_player_theme_apple_music")
    FullPlayerTheme.SONORA -> str("full_player_theme_sonora")
    FullPlayerTheme.MATERIAL_3 -> str("full_player_theme_material")
    FullPlayerTheme.RELIEF -> str("full_player_theme_relief")
}

@Composable
internal fun layoutLabel(layout: FullPlayerLayout): String = when (layout) {
    FullPlayerLayout.LYRICS_RIGHT -> str("full_player_layout_right")
    FullPlayerLayout.LYRICS_LEFT -> str("full_player_layout_left")
    FullPlayerLayout.LYRICS_CENTRED -> str("full_player_layout_centred")
    FullPlayerLayout.COVER_AND_LINE -> str("full_player_layout_single_line")
}

/** "3" rather than "3.0", and "2.5" when it is not whole. */
internal fun wheelLinesText(lines: Float): String {
    val rounded = kotlin.math.round(lines * 2f) / 2f
    return if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString()
}

/** "1.25×", with a decimal only when there is one. */
internal fun autoScrollSpeedText(speed: Float): String {
    val rounded = kotlin.math.round(speed * 100f) / 100f
    return (if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString()) + "×"
}

@Composable
internal fun indicatorLabel(style: InstrumentalIndicatorStyle): String = when (style) {
    InstrumentalIndicatorStyle.DOTS -> str("pref_instrumental_dots")
    InstrumentalIndicatorStyle.CIRCLE -> str("pref_instrumental_circle")
    InstrumentalIndicatorStyle.NOTE_WAVE -> str("pref_instrumental_note_wave")
    InstrumentalIndicatorStyle.OFF -> str("pref_instrumental_off")
}

@Composable
internal fun alignmentLabel(alignment: LyricsAlignment): String = when (alignment) {
    LyricsAlignment.LEFT -> str("align_left")
    LyricsAlignment.CENTER -> str("align_center_simple")
    LyricsAlignment.RIGHT -> str("align_right")
}

internal fun percent(value: Float) = "${(value * 100).roundToInt()}%"
