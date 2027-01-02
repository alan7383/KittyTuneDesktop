@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AlignHorizontalLeft
import androidx.compose.material.icons.automirrored.rounded.AlignHorizontalRight
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.graphics.shapes.RoundedPolygon
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.FluidLook
import com.alananasss.kittytune.data.local.FluidMood
import com.alananasss.kittytune.data.local.FluidScene
import com.alananasss.kittytune.data.local.FullPlayerBgStyle
import com.alananasss.kittytune.data.local.FullPlayerHeartSide
import com.alananasss.kittytune.data.local.FullPlayerInfoAlign
import com.alananasss.kittytune.data.local.FullPlayerLayout
import com.alananasss.kittytune.data.local.FullPlayerTheme
import com.alananasss.kittytune.data.local.FullPlayerTransitionColor
import com.alananasss.kittytune.data.local.InstrumentalIndicatorStyle
import com.alananasss.kittytune.data.local.LyricsAlignment
import com.alananasss.kittytune.data.local.LyricsFont
import com.alananasss.kittytune.data.local.LyricsLook
import com.alananasss.kittytune.data.local.PlayerPreferences
import com.alananasss.kittytune.data.local.ReliefLook
import com.alananasss.kittytune.ui.player.PlayerViewModel
import java.text.Normalizer
import kotlin.math.roundToInt

/** The pages of the panel, each about one thing. [ESSENTIALS] is laid out by hand; the others list their settings. */
internal enum class QuickPage(val labelKey: String, val icon: ImageVector, val shape: RoundedPolygon, val isFullScreenOnly: Boolean = false) {
    ESSENTIALS("quick_page_essentials", Icons.Rounded.Bolt, MaterialShapes.Cookie9Sided),
    TRANSLATION("quick_page_translation", Icons.Rounded.Translate, MaterialShapes.Clover4Leaf),
    TEXT("quick_page_text", Icons.Rounded.FormatSize, MaterialShapes.Cookie7Sided),
    MOTION("quick_page_motion", Icons.Rounded.Animation, MaterialShapes.Sunny),
    LOOK("lyrics_quick_tab_look", Icons.Rounded.Palette, MaterialShapes.Flower, isFullScreenOnly = true),
    SCREEN("lyrics_mode_fullscreen", Icons.Rounded.Fullscreen, MaterialShapes.Cookie6Sided, isFullScreenOnly = true),
    SOURCES("quick_page_sources", Icons.Rounded.Source, MaterialShapes.Clover8Leaf),
}

/** One setting: where it lives, the words it is found by, and its row. */
internal class QuickEntry(
    val key: String,
    val page: QuickPage,
    val section: String?,
    /** For those who know what they want: folded away at the end of its page. */
    val isFine: Boolean,
    words: List<String?>,
    val row: @Composable (Shape) -> Unit,
) {
    private val haystack = plainWords((words + section + str(page.labelKey)).filterNotNull().joinToString(" "))

    fun matches(query: String): Boolean = plainWords(query).split(' ').all { it in haystack }
}

/** Lower case and without accents, so "defilement" finds "Défilement". */
internal fun plainWords(text: String): String =
    Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD).replace(MARKS, "").replace(SPACES, " ")

private val MARKS = Regex("\\p{Mn}+")
private val SPACES = Regex("\\s+")

/** What the rows need besides the player: the dialogs they open and the few settings it does not hold as state. */
internal class QuickActions(
    val translationService: String,
    val languageName: String,
    val sources: String,
    val oneLine: Boolean,
    val setOneLine: (Boolean) -> Unit,
    val preferLocal: Boolean,
    val setPreferLocal: (Boolean) -> Unit,
    val pickLanguage: () -> Unit,
    val pickService: () -> Unit,
    val openSources: () -> Unit,
    val searchLyrics: () -> Unit,
)

private class QuickEntries {
    val all = mutableListOf<QuickEntry>()
    private var page = QuickPage.ESSENTIALS
    private var section: String? = null

    fun page(page: QuickPage, content: () -> Unit) {
        this.page = page
        section = null
        content()
    }

    fun section(key: String?) {
        section = key?.let { str(it) }
    }

    fun row(key: String, words: List<String?>, isFine: Boolean = false, row: @Composable (Shape) -> Unit) {
        all += QuickEntry(key, page, if (isFine) null else section, isFine, words, row)
    }

    fun switch(icon: ImageVector, key: String, subtitle: String?, checked: Boolean, isFine: Boolean = false, onChange: (Boolean) -> Unit) {
        val title = str(key)
        val note = subtitle?.let { str(it) }
        row(key, listOf(title, note), isFine) { QuickSwitch(it, icon, title, note, checked, onChange) }
    }

    fun slider(
        icon: ImageVector,
        key: String,
        value: Float,
        text: String,
        range: ClosedFloatingPointRange<Float>,
        default: Float,
        steps: Int = 0,
        subtitle: String? = null,
        isFine: Boolean = false,
        onChange: (Float) -> Unit,
    ) {
        val title = str(key)
        val note = subtitle?.let { str(it) }
        row(key, listOf(title, note), isFine) { QuickSlider(it, icon, title, note, value, text, range, default, steps, onChange) }
    }

    fun <T> buttons(
        icon: ImageVector,
        key: String,
        options: List<T>,
        selected: T?,
        label: @Composable (T) -> String,
        optionIcon: ((T) -> ImageVector)? = null,
        isFine: Boolean = false,
        onSelect: (T) -> Unit,
    ) {
        val title = str(key)
        row(key, listOf(title), isFine) { shape -> QuickChoice(shape, icon, title) { QuickButtons(options, selected, label, optionIcon, onSelect) } }
    }

    fun <T> sketches(
        icon: ImageVector,
        key: String,
        options: List<T>,
        selected: T,
        label: @Composable (T) -> String,
        sketch: @Composable (T) -> Unit,
        onSelect: (T) -> Unit,
    ) {
        val title = str(key)
        row(key, listOf(title)) { shape ->
            QuickChoice(shape, icon, title) {
                SketchChoices(options, selected, label, onSelect, columns = if (LocalQuickIsWide.current) 4 else 2, sketch = sketch)
            }
        }
    }

    fun link(icon: ImageVector, key: String, value: String?, onClick: () -> Unit) {
        val title = str(key)
        row(key, listOf(title, value)) { QuickLink(it, icon, title, value, onClick) }
    }
}

/**
 * Every setting of the panel, in the order the pages show them.
 *
 * One list and not a composable per page, so that the search looks through the very rows the pages are made of: a
 * setting added here is on its page and can be found, with nothing else to write.
 */
internal fun quickEntries(vm: PlayerViewModel, knobs: ModeKnobs, isFullScreen: Boolean, actions: QuickActions): List<QuickEntry> = QuickEntries().apply {
    val look = knobs.look
    fun change(edit: LyricsLook.() -> LyricsLook) {
        knobs.look = knobs.look.edit()
    }

    page(QuickPage.ESSENTIALS) {
        row("lyrics_sync", listOf(str("lyrics_sync"), str("lyrics_sync_drift_title"), str("lyrics_sync_drift_hint"))) { QuickSync(vm) }
    }

    page(QuickPage.TRANSLATION) {
        switch(Icons.Rounded.Translate, "pref_lyrics_translation_title", "pref_lyrics_translation_sub", knobs.translation) { knobs.translation = it }
        if (knobs.translation) row("translation_status_title", listOf(str("translation_status_title"))) { QuickTranslationStatus(it, Icons.Rounded.Lyrics, vm) }
        link(Icons.Rounded.Language, "pref_lyrics_translation_lang", actions.languageName, actions.pickLanguage)
        link(Icons.Rounded.AutoAwesome, "translation_provider", actions.translationService, actions.pickService)
        section("quick_tile_pronunciation")
        switch(Icons.Rounded.SortByAlpha, "pref_lyrics_romanization", "pref_lyrics_romanization_sub", knobs.romanization) { knobs.romanization = it }
        if (knobs.translation && knobs.romanization) {
            switch(Icons.Rounded.SwapVert, "lyrics_look_romanization_first", null, look.isRomanizationFirst) { change { copy(isRomanizationFirst = it) } }
        }
        section("pref_lyrics_size")
        slider(Icons.Rounded.FormatSize, "lyrics_look_sub_size", look.subSize, percent(look.subSize), LyricsLook.SUB_SIZE, LyricsLook.DEFAULT.subSize, steps = 10) {
            change { copy(subSize = it) }
        }
    }

    page(QuickPage.TEXT) {
        slider(Icons.Rounded.FormatSize, "pref_lyrics_size", knobs.fontSize, "${knobs.fontSize.roundToInt()} sp", 12f..100f, knobs.defaultFontSize, steps = 43) {
            knobs.fontSize = it
        }
        slider(
            Icons.Rounded.FormatBold, "lyrics_look_weight", look.fontWeight.toFloat(), look.fontWeight.toString(),
            LyricsLook.WEIGHT.first.toFloat()..LyricsLook.WEIGHT.last.toFloat(), LyricsLook.DEFAULT.fontWeight.toFloat(), steps = 5,
        ) { change { copy(fontWeight = (it / 100f).roundToInt() * 100) } }
        buttons(
            Icons.Rounded.TextFields, "pref_lyrics_font_title", listOf(LyricsFont.APPLE, LyricsFont.APP_DEFAULT), knobs.font,
            label = { str(if (it == LyricsFont.APPLE) "pref_lyrics_font_apple_short" else "pref_lyrics_font_app_default_short") },
        ) { knobs.font = it }
        section("quick_sec_placement")
        val sides = listOf(LyricsAlignment.LEFT, LyricsAlignment.CENTER, LyricsAlignment.RIGHT)
        buttons(
            Icons.Rounded.FormatAlignCenter, "pref_lyrics_align", sides, knobs.alignment, label = { alignmentLabel(it) },
            optionIcon = {
                when (it) {
                    LyricsAlignment.LEFT -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                    LyricsAlignment.CENTER -> Icons.Rounded.FormatAlignCenter
                    LyricsAlignment.RIGHT -> Icons.AutoMirrored.Rounded.FormatAlignRight
                }
            },
        ) { knobs.alignment = it }
        if (knobs.isCentral) buttons(
            Icons.Rounded.ViewWeek, "pref_lyrics_position_title", sides, knobs.centralPosition, label = { alignmentLabel(it) },
            optionIcon = {
                when (it) {
                    LyricsAlignment.LEFT -> Icons.AutoMirrored.Rounded.AlignHorizontalLeft
                    LyricsAlignment.CENTER -> Icons.Rounded.AlignHorizontalCenter
                    LyricsAlignment.RIGHT -> Icons.AutoMirrored.Rounded.AlignHorizontalRight
                }
            },
        ) { knobs.centralPosition = it }
        slider(
            Icons.Rounded.FormatLineSpacing, "pref_lyrics_line_spacing_title", knobs.lineSpacing, "${knobs.lineSpacing.roundToInt()} dp",
            0f..knobs.maxLineSpacing, 0f, steps = (knobs.maxLineSpacing / 2f).toInt() - 1,
        ) { knobs.lineSpacing = it }
        section("quick_sec_other_lines")
        switch(Icons.Rounded.BlurOn, "pref_lyrics_line_blur_title", "pref_lyrics_line_blur_desc", knobs.lineBlur) { knobs.lineBlur = it }
        if (knobs.lineBlur) slider(
            Icons.Rounded.BlurLinear, "lyrics_look_blur", look.blurStrength, percent(look.blurStrength), LyricsLook.BLUR, LyricsLook.DEFAULT.blurStrength,
        ) { change { copy(blurStrength = it) } }
        slider(
            Icons.Rounded.Opacity, "lyrics_look_resting", look.restingOpacity, percent(look.restingOpacity), LyricsLook.RESTING, LyricsLook.DEFAULT.restingOpacity,
        ) { change { copy(restingOpacity = it) } }
        switch(Icons.Rounded.VisibilityOff, "lyrics_look_hide_passed", "lyrics_look_hide_passed_desc", look.hidePassed) { change { copy(hidePassed = it) } }

        slider(
            Icons.Rounded.ZoomOutMap, "pref_lyrics_active_scale_title", knobs.activeScale, percent(knobs.activeScale), 1f..1.3f, 1f, steps = 5,
            subtitle = "pref_lyrics_active_scale_desc", isFine = true,
        ) { knobs.activeScale = it }
        slider(
            Icons.Rounded.SwapHoriz, "lyrics_look_letter_spacing", look.letterSpacing, String.format("%+.1f%%", look.letterSpacing / 10f),
            LyricsLook.SPACING, LyricsLook.DEFAULT.letterSpacing, steps = 29, isFine = true,
        ) { change { copy(letterSpacing = it) } }
        slider(
            Icons.Rounded.WidthNormal, "pref_lyrics_horizontal_margin_title", knobs.horizontalMargin, "${knobs.horizontalMargin.roundToInt()} dp",
            0f..knobs.maxHorizontalMargin, 0f, steps = (knobs.maxHorizontalMargin / 8f).toInt() - 1, isFine = true,
        ) { knobs.horizontalMargin = it }
        slider(
            Icons.Rounded.VerticalAlignCenter, "pref_lyrics_vertical_offset_title", knobs.verticalOffset, percent(knobs.verticalOffset),
            0.2f..0.6f, knobs.defaultVerticalOffset, steps = 19, isFine = true,
        ) { knobs.verticalOffset = it }
        val reset = str("pref_lyrics_reset_typography")
        row("pref_lyrics_reset_typography", listOf(reset), isFine = true) { QuickLink(it, Icons.Rounded.RestartAlt, reset, null) { knobs.resetTypography() } }
    }

    page(QuickPage.MOTION) {
        switch(Icons.Rounded.Mic, "pref_lyrics_word_sync", "pref_lyrics_word_sync_sub", knobs.wordSync) { knobs.wordSync = it }
        if (knobs.wordSync) switch(Icons.Rounded.AutoAwesome, "pref_lyrics_apple_effect", "pref_lyrics_apple_effect_sub", knobs.appleEffect) { knobs.appleEffect = it }
        switch(Icons.Rounded.Lyrics, "pref_lyrics_line_animation", "pref_lyrics_line_animation_sub", knobs.sweepEnabled) { knobs.sweepEnabled = it }
        switch(Icons.Rounded.Animation, "pref_lyrics_reveal_words_title", "pref_lyrics_reveal_words_sub", knobs.revealWords) { knobs.revealWords = it }
        section("pref_lyrics_effects_category")
        slider(Icons.Rounded.LightMode, "pref_lyrics_glow_factor_title", knobs.glowFactor, percent(knobs.glowFactor), 0f..2f, 1f, steps = 19) { knobs.glowFactor = it }
        slider(Icons.Rounded.Height, "pref_lyrics_bounce_factor_title", knobs.bounceFactor, percent(knobs.bounceFactor), 0f..2f, 1f, steps = 19) { knobs.bounceFactor = it }
        slider(
            Icons.Rounded.Waves, "lyrics_look_cascade", look.cascade, percent(look.cascade), LyricsLook.CASCADE, LyricsLook.DEFAULT.cascade, steps = 24,
            subtitle = "lyrics_look_cascade_desc",
        ) { change { copy(cascade = it) } }
        if (isFullScreen) switch(Icons.Rounded.WbSunny, "lyrics_look_luminous", "lyrics_look_luminous_desc", look.isLuminous) { change { copy(isLuminous = it) } }
        section("quick_sec_voices")
        switch(Icons.Rounded.Groups, "pref_lyrics_duet_title", "pref_lyrics_duet_desc", knobs.duetView) { knobs.duetView = it }
        switch(Icons.Rounded.RecordVoiceOver, "pref_lyrics_backing_title", "pref_lyrics_backing_sub", knobs.splitBackingVocals) { knobs.splitBackingVocals = it }
        if (knobs.splitBackingVocals) slider(
            Icons.Rounded.FormatSize, "lyrics_look_backing_size", look.backingSize, percent(look.backingSize), LyricsLook.BACKING_SIZE, LyricsLook.DEFAULT.backingSize,
        ) { change { copy(backingSize = it) } }
        buttons(
            Icons.Rounded.GraphicEq, "pref_instrumental_indicator", InstrumentalIndicatorStyle.entries, knobs.instrumentalIndicator, label = { indicatorLabel(it) },
        ) { knobs.instrumentalIndicator = it }

        switch(Icons.Rounded.Animation, "pref_lyrics_lrc_bounce_title", "pref_lyrics_lrc_bounce_desc", knobs.lrcBounce, isFine = true) { knobs.lrcBounce = it }
        switch(Icons.Rounded.Timer, "lyrics_look_anticipate", "lyrics_look_anticipate_desc", look.isAnticipating, isFine = true) { change { copy(isAnticipating = it) } }
        slider(
            Icons.Rounded.Speed, "lyrics_look_spring", look.springSpeed, percent(look.springSpeed), LyricsLook.SPRING, LyricsLook.DEFAULT.springSpeed,
            steps = 15, isFine = true,
        ) { change { copy(springSpeed = it) } }
        slider(
            Icons.Rounded.Gradient, "pref_lyrics_fill_transition_title", knobs.fillTransitionWidth, percent(knobs.fillTransitionWidth / 8f), 2f..24f, 8f,
            steps = 10, isFine = true,
        ) { knobs.fillTransitionWidth = it }
    }

    if (isFullScreen) {
        val isApple = vm.fullPlayerTheme == FullPlayerTheme.APPLE_MUSIC
        page(QuickPage.LOOK) {
            // The look of the whole screen first: the rest of these choices depend on it.
            buttons(Icons.Rounded.Palette, "full_player_theme", FullPlayerTheme.entries, vm.fullPlayerTheme, label = { themeLabel(it) }) { vm.updateFullPlayerTheme(it) }
            if (vm.fullPlayerTheme == FullPlayerTheme.MATERIAL_3) {
                switch(Icons.Rounded.ColorLens, "full_player_material_app_colors", "full_player_material_app_colors_desc", vm.fullPlayerMaterialAppColors) {
                    vm.updateFullPlayerMaterialAppColors(it)
                }
            }
            if (vm.fullPlayerTheme == FullPlayerTheme.RELIEF) reliefRows(vm)
            // The other looks draw their own backgrounds; only Apple Music sits on the chosen one.
            if (isApple) {
                sketches(
                    Icons.Rounded.Wallpaper, "full_player_bg_style", FullPlayerBgStyle.entries, vm.fullPlayerBgStyle,
                    label = { bgStyleLabel(it) }, sketch = { BackgroundSketch(it) },
                ) { if (it == FullPlayerBgStyle.APPLE_MUSIC) vm.restoreAppleMusicBackground() else vm.updateFullPlayerBgStyle(it) }
                if (vm.fullPlayerBgStyle == FullPlayerBgStyle.APPLE_MUSIC) fluidRows(vm)
            }
        }
        page(QuickPage.SCREEN) {
            if (isApple) {
                sketches(
                    Icons.Rounded.Dashboard, "full_player_layout", FullPlayerLayout.entries, vm.fullPlayerLayout,
                    label = { layoutLabel(it) }, sketch = { LayoutSketch(it) },
                ) { vm.updateFullPlayerLayout(it) }
                buttons(Icons.Rounded.FormatAlignCenter, "full_player_info_align", FullPlayerInfoAlign.entries, vm.fullPlayerInfoAlign, label = { infoAlignLabel(it) }) {
                    vm.updateFullPlayerInfoAlign(it)
                }
                // Only centred text leaves the heart a choice; at either edge it takes the other one.
                if (vm.fullPlayerInfoAlign == FullPlayerInfoAlign.CENTER) {
                    buttons(Icons.Rounded.Favorite, "full_player_heart_side", FullPlayerHeartSide.entries, vm.fullPlayerHeartSide, label = { heartSideLabel(it) }) {
                        vm.updateFullPlayerHeartSide(it)
                    }
                }
                section("quick_sec_cover")
                slider(Icons.Rounded.ZoomIn, "full_player_cover_zoom", vm.fullPlayerCoverScale, percent(vm.fullPlayerCoverScale), 0.9f..2.0f, 1f, steps = 21) {
                    vm.updateFullPlayerCoverScale(it)
                }
                switch(Icons.Rounded.BlurOn, "full_player_cover_feather", "full_player_cover_feather_desc", vm.fullPlayerCoverFeather) { vm.updateFullPlayerCoverFeather(it) }
                if (vm.fullPlayerCoverFeather) slider(
                    Icons.Rounded.BlurLinear, "full_player_cover_feather_amount", vm.fullPlayerCoverFeatherAmount, percent(vm.fullPlayerCoverFeatherAmount), 0f..1f, 0.6f, steps = 19,
                ) { vm.updateFullPlayerCoverFeatherAmount(it) }
            }
            section("quick_sec_shown")
            switch(Icons.Rounded.GraphicEq, "pref_full_player_source_title", "pref_full_player_source_desc", vm.fullPlayerSourceIndicatorEnabled) {
                vm.updateFullPlayerSourceIndicatorEnabled(it)
            }
            // The full screen's own say over the two badges beside the title; the panel and the bar keep theirs.
            switch(Icons.Rounded.Verified, "full_player_show_source_logo", "full_player_show_source_logo_desc", vm.fullPlayerShowSourceLogo) { vm.updateFullPlayerShowSourceLogo(it) }
            switch(Icons.Rounded.HighQuality, "full_player_show_codec", "full_player_show_codec_desc", vm.fullPlayerShowCodec) { vm.updateFullPlayerShowCodec(it) }
            switch(Icons.Rounded.Forum, "full_player_show_moments", "full_player_show_moments_desc", vm.fullPlayerShowMoments) { vm.updateFullPlayerShowMoments(it) }
            switch(Icons.Rounded.DarkMode, "pref_screensaver_title", "pref_screensaver_desc", vm.fullPlayerScreensaverEnabled) { vm.updateFullPlayerScreensaverEnabled(it) }
            section("quick_sec_opening")
            switch(Icons.Rounded.Fullscreen, "full_player_transition_enabled", "full_player_transition_enabled_desc", vm.fullPlayerTransitionEnabled) {
                vm.updateFullPlayerTransitionEnabled(it)
            }
            if (vm.fullPlayerTransitionEnabled) {
                switch(Icons.Rounded.Palette, "full_player_transition_adaptive", "full_player_transition_adaptive_desc", vm.fullPlayerAdaptiveTransitionColor) {
                    vm.updateFullPlayerAdaptiveTransitionColor(it)
                }
                if (vm.fullPlayerAdaptiveTransitionColor) buttons(
                    Icons.Rounded.Wallpaper, "full_player_transition_source", FullPlayerTransitionColor.entries, vm.fullPlayerTransitionColor,
                    label = { str(if (it == FullPlayerTransitionColor.BACKGROUND) "full_player_transition_background" else "full_player_transition_cover") },
                ) { vm.updateFullPlayerTransitionColor(it) }
            }
        }
    }

    page(QuickPage.SOURCES) {
        section("pref_lyrics_providers_category")
        link(Icons.Rounded.ManageSearch, "lyrics_manual_search", null, actions.searchLyrics)
        link(Icons.Rounded.SwapVert, "pref_lyrics_order", actions.sources, actions.openSources)
        switch(Icons.Rounded.FolderOpen, "pref_lyrics_local", "pref_lyrics_local_sub", actions.preferLocal, onChange = actions.setPreferLocal)
        section("lyrics_quick_scrolling")
        if (vm.isPlainAutoScrollEnabled) {
            // One slider for both scopes: the switch under it decides whether the number belongs to this song or
            // to every song (issue #33).
            val perTrack = vm.trackAutoScrollSpeed != null
            val speed = vm.effectivePlainAutoScrollSpeed
            slider(Icons.Rounded.Speed, "pref_lyrics_autoscroll_speed", speed, autoScrollSpeedText(speed), 0.25f..4f, 1.5f, steps = 14) {
                if (perTrack) vm.setTrackAutoScrollSpeed(it) else vm.updatePlainAutoScrollSpeed(it)
            }
            switch(Icons.Rounded.MusicNote, "pref_lyrics_speed_this_track", "pref_lyrics_speed_this_track_sub", perTrack) { on ->
                if (on) vm.setTrackAutoScrollSpeed(speed) else vm.clearTrackAutoScrollSpeed()
            }
        }
        slider(
            Icons.Rounded.Mouse, "pref_lyrics_wheel_step", vm.lyricsWheelLines, str("pref_lyrics_wheel_step_value", wheelLinesText(vm.lyricsWheelLines)),
            PlayerPreferences.LYRICS_WHEEL_LINES_MIN..PlayerPreferences.LYRICS_WHEEL_LINES_MAX, 3f, steps = 21, subtitle = "pref_lyrics_wheel_step_sub",
        ) { vm.updateLyricsWheelLines(it) }
        section("lyrics_content_title")
        switch(Icons.Rounded.Tag, "pref_lyrics_hide_section_tags", "pref_lyrics_hide_section_tags_sub", vm.hidePlainSectionTags) { vm.updateHidePlainSectionTags(it) }
        switch(Icons.Rounded.Subtitles, "pref_lyrics_one_line_title", "pref_lyrics_one_line_sub", actions.oneLine, onChange = actions.setOneLine)
        if (actions.oneLine) switch(Icons.Rounded.MusicNote, "pref_lyrics_one_line_idle_note", "pref_lyrics_one_line_idle_note_sub", vm.oneLineIdleNote) { vm.updateOneLineIdleNote(it) }
    }
}.all

/** How the map of the Relief look moves, and what it is drawn with. */
private fun QuickEntries.reliefRows(vm: PlayerViewModel) {
    val look = vm.reliefLook
    val asDrawn = ReliefLook.DEFAULT
    fun amount(
        icon: ImageVector, key: String, value: Float, range: ClosedFloatingPointRange<Float>, default: Float,
        subtitle: String? = null, isFine: Boolean = false, edit: ReliefLook.(Float) -> ReliefLook,
    ) = slider(icon, key, value, percent(value), range, default, subtitle = subtitle, isFine = isFine) { vm.updateReliefLook(vm.reliefLook.edit(it)) }

    switch(Icons.Rounded.ColorLens, "full_player_material_app_colors", "relief_app_colors_desc", look.isAppColors) { vm.updateReliefLook(vm.reliefLook.copy(isAppColors = it)) }
    switch(Icons.Rounded.PauseCircle, "relief_still", "fluid_still_desc", look.isStill) { vm.updateReliefLook(vm.reliefLook.copy(isStill = it)) }
    if (!look.isStill) {
        switch(Icons.Rounded.Animation, "relief_smooth", "relief_smooth_desc", look.isSmooth) { vm.updateReliefLook(vm.reliefLook.copy(isSmooth = it)) }
        amount(Icons.Rounded.GraphicEq, "relief_reaction", look.reaction, ReliefLook.AMOUNT, asDrawn.reaction, subtitle = "fluid_beat_desc") { copy(reaction = it) }
        amount(Icons.Rounded.Speed, "fluid_speed", look.speed, ReliefLook.SPEED, asDrawn.speed) { copy(speed = it) }
        // Both come from the sound.
        if (look.reaction > 0f) {
            amount(Icons.Rounded.Waves, "relief_rings", look.rings, ReliefLook.AMOUNT, asDrawn.rings, subtitle = "relief_rings_desc", isFine = true) { copy(rings = it) }
            amount(Icons.Rounded.Animation, "relief_spin", look.spin, ReliefLook.AMOUNT, asDrawn.spin, subtitle = "relief_spin_desc", isFine = true) { copy(spin = it) }
        }
    }
    amount(Icons.Rounded.Gradient, "relief_lines", look.lines, ReliefLook.LINES, asDrawn.lines, isFine = true) { copy(lines = it) }
    amount(Icons.Rounded.Palette, "fluid_saturation", look.saturation, ReliefLook.SATURATION, asDrawn.saturation, isFine = true) { copy(saturation = it) }
    amount(Icons.Rounded.HighQuality, "relief_sharpness", look.sharpness, ReliefLook.SHARPNESS, asDrawn.sharpness, subtitle = "relief_sharpness_desc", isFine = true) { copy(sharpness = it) }
}

/** What the Apple Music background is made of: the scene, a mood, then each amount on its own. */
private fun QuickEntries.fluidRows(vm: PlayerViewModel) {
    val fluid = vm.fluidLook
    val asDrawn = FluidLook.of(fluid.scene)
    fun amount(
        icon: ImageVector, key: String, value: Float, range: ClosedFloatingPointRange<Float>, default: Float,
        isFine: Boolean, subtitle: String? = null, edit: FluidLook.(Float) -> FluidLook,
    ) = slider(icon, key, value, percent(value), range, default, subtitle = subtitle, isFine = isFine) { vm.updateFluidLook(vm.fluidLook.edit(it)) }

    sketches(
        Icons.Rounded.Waves, "fluid_scene", FluidScene.entries, fluid.scene,
        label = { str("fluid_scene_${it.name.lowercase()}") }, sketch = { FluidSceneSketch(it) },
    ) { vm.updateFluidLook(fluid.withScene(it)) }
    buttons(Icons.Rounded.AutoAwesome, "fluid_mood", FluidMood.entries, FluidMood.of(fluid), label = { str(it.labelKey) }) { vm.updateFluidLook(it.applyTo(fluid)) }
    switch(Icons.Rounded.PauseCircle, "fluid_still", "fluid_still_desc", fluid.isStill) { vm.updateFluidLook(fluid.copy(isStill = it)) }
    if (!fluid.isStill) amount(Icons.Rounded.Speed, "fluid_speed", fluid.speed, FluidLook.SPEED, asDrawn.speed, isFine = true) { copy(speed = it) }
    if (!fluid.isStill) amount(Icons.Rounded.GraphicEq, "fluid_beat", fluid.beat, FluidLook.UNIT, asDrawn.beat, isFine = true, subtitle = "fluid_beat_desc") { copy(beat = it) }
    amount(Icons.Rounded.Animation, "fluid_shape", fluid.shape, FluidLook.SHAPE, asDrawn.shape, isFine = true) { copy(shape = it) }
    amount(Icons.Rounded.Palette, "fluid_saturation", fluid.saturation, FluidLook.SATURATION, asDrawn.saturation, isFine = true) { copy(saturation = it) }
    amount(Icons.Rounded.LightMode, "fluid_brightness", fluid.brightness, FluidLook.BRIGHTNESS, asDrawn.brightness, isFine = true) { copy(brightness = it) }
    amount(Icons.Rounded.Gradient, "fluid_vignette", fluid.vignette, FluidLook.UNIT, asDrawn.vignette, isFine = true) { copy(vignette = it) }
    amount(Icons.Rounded.Lyrics, "fluid_lyrics_dim", fluid.lyricsDim, FluidLook.DIM, asDrawn.lyricsDim, isFine = true) { copy(lyricsDim = it) }
    // Only what the chosen scene has.
    if (fluid.scene == FluidScene.ARTWORK) amount(Icons.Rounded.BlurOn, "fluid_blur", fluid.blur, FluidLook.BLUR, asDrawn.blur, isFine = true) { copy(blur = it) }
    if (fluid.scene == FluidScene.SILK || fluid.scene == FluidScene.SAND) amount(Icons.Rounded.AutoAwesome, "fluid_sheen", fluid.sheen, FluidLook.UNIT, asDrawn.sheen, isFine = true) { copy(sheen = it) }
    if (fluid.scene == FluidScene.SAND) amount(Icons.Rounded.Grain, "fluid_grain", fluid.grain, FluidLook.UNIT, asDrawn.grain, isFine = true) { copy(grain = it) }
    if (fluid.scene == FluidScene.SAND) amount(Icons.Rounded.AutoAwesome, "fluid_sparkle", fluid.sparkle, FluidLook.UNIT, asDrawn.sparkle, isFine = true) { copy(sparkle = it) }
}
