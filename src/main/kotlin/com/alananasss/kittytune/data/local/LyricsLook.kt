package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.core.Prefs

/**
 * The finer choices about one lyrics view, kept together because each view (centre, full screen, side panel) has
 * its own set. As with [FluidLook], amounts are multipliers wherever 1 can mean "as designed".
 */
data class LyricsLook(
    /** How fast the lines blur as they get further from the one being sung. */
    val blurStrength: Float = 1f,
    /** How visible the lines that are not being sung stay. */
    val restingOpacity: Float = 0.4f,
    val hidePassed: Boolean = false,
    val fontWeight: Int = 700,
    /** In thousandths of the letter size, as a type designer counts it. */
    val letterSpacing: Float = 0f,
    /** Translation and romanization, as a share of the words' size. */
    val subSize: Float = 0.55f,
    val isRomanizationFirst: Boolean = false,
    val backingSize: Float = 0.82f,
    /** The view moves to a line a moment before it is sung, using the quiet left by the line before. */
    val isAnticipating: Boolean = true,
    /** How briskly the lines spring into place. */
    val springSpeed: Float = 1f,
    /** How long each line waits for the one above before it moves; 0 moves them as one block. */
    val cascade: Float = 1f,
    /** Adds the words' light to the background instead of painting over it (full screen only). */
    val isLuminous: Boolean = false,
) {
    fun coerced() = copy(
        blurStrength = blurStrength.coerceIn(BLUR),
        restingOpacity = restingOpacity.coerceIn(RESTING),
        fontWeight = fontWeight.coerceIn(WEIGHT.first, WEIGHT.last),
        letterSpacing = letterSpacing.coerceIn(SPACING),
        subSize = subSize.coerceIn(SUB_SIZE),
        backingSize = backingSize.coerceIn(BACKING_SIZE),
        springSpeed = springSpeed.coerceIn(SPRING),
        cascade = cascade.coerceIn(CASCADE),
    )

    companion object {
        val DEFAULT = LyricsLook()
        val BLUR = 0.2f..2.5f
        val RESTING = 0.1f..0.9f
        val WEIGHT = 300..900
        val SPACING = -50f..100f
        val SUB_SIZE = 0.35f..0.9f
        val BACKING_SIZE = 0.5f..1f
        val SPRING = 0.4f..2f
        val CASCADE = 0f..2.5f

        internal val FLOAT_KEYS = LyricsSurfaceMode.entries.flatMap { mode ->
            listOf("blur_strength", "resting_opacity", "letter_spacing", "sub_size", "backing_size", "spring_speed", "cascade")
                .map { mode.keyPrefix + it }
        }.toSet()

        fun load(mode: LyricsSurfaceMode): LyricsLook {
            val at = mode.keyPrefix
            return LyricsLook(
                blurStrength = Prefs.getFloat("${at}blur_strength", DEFAULT.blurStrength),
                restingOpacity = Prefs.getFloat("${at}resting_opacity", DEFAULT.restingOpacity),
                hidePassed = Prefs.getBoolean("${at}hide_passed", DEFAULT.hidePassed),
                fontWeight = Prefs.getInt("${at}font_weight", DEFAULT.fontWeight),
                letterSpacing = Prefs.getFloat("${at}letter_spacing", DEFAULT.letterSpacing),
                subSize = Prefs.getFloat("${at}sub_size", DEFAULT.subSize),
                isRomanizationFirst = Prefs.getBoolean("${at}romanization_first", DEFAULT.isRomanizationFirst),
                backingSize = Prefs.getFloat("${at}backing_size", DEFAULT.backingSize),
                isAnticipating = Prefs.getBoolean("${at}anticipate", DEFAULT.isAnticipating),
                springSpeed = Prefs.getFloat("${at}spring_speed", DEFAULT.springSpeed),
                cascade = Prefs.getFloat("${at}cascade", DEFAULT.cascade),
                isLuminous = Prefs.getBoolean("${at}luminous", DEFAULT.isLuminous),
            ).coerced()
        }

        fun save(mode: LyricsSurfaceMode, look: LyricsLook) {
            val at = mode.keyPrefix
            Prefs.putFloat("${at}blur_strength", look.blurStrength)
            Prefs.putFloat("${at}resting_opacity", look.restingOpacity)
            Prefs.putBoolean("${at}hide_passed", look.hidePassed)
            Prefs.putInt("${at}font_weight", look.fontWeight)
            Prefs.putFloat("${at}letter_spacing", look.letterSpacing)
            Prefs.putFloat("${at}sub_size", look.subSize)
            Prefs.putBoolean("${at}romanization_first", look.isRomanizationFirst)
            Prefs.putFloat("${at}backing_size", look.backingSize)
            Prefs.putBoolean("${at}anticipate", look.isAnticipating)
            Prefs.putFloat("${at}spring_speed", look.springSpeed)
            Prefs.putFloat("${at}cascade", look.cascade)
            Prefs.putBoolean("${at}luminous", look.isLuminous)
        }
    }
}
