package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.core.Prefs

/**
 * Every choice about the map of the Relief full player. Most are fixed numbers in ii's music app, where the design
 * comes from. The amounts are multipliers of those, so 1 is always the look as it was drawn.
 */
data class ReliefLook(
    /** How fast the land drifts, and how far the music carries it. */
    val speed: Float = 1f,
    /** How much the map answers to the sound; at 0 it only drifts. */
    val reaction: Float = 1f,
    /** How tall the rings are that each kick sends out from the cover. */
    val rings: Float = 1f,
    /** How far drumsticks and claps turn the corners of the page. */
    val spin: Float = 1f,
    val lines: Float = 1f,
    val saturation: Float = 1f,
    /** The resolution of the map against the screen's. Finer costs the graphics card more. */
    val sharpness: Float = 0.75f,
    /** The app's theme in place of the cover's colour. */
    val isAppColors: Boolean = false,
    /** The map without the movement. */
    val isStill: Boolean = false,
    /** Drawn at the display's refresh rate; otherwise about 30 times a second, as in ii. */
    val isSmooth: Boolean = true,
) {
    fun coerced() = copy(
        speed = speed.coerceIn(SPEED),
        reaction = reaction.coerceIn(AMOUNT),
        rings = rings.coerceIn(AMOUNT),
        spin = spin.coerceIn(AMOUNT),
        lines = lines.coerceIn(LINES),
        saturation = saturation.coerceIn(SATURATION),
        sharpness = sharpness.coerceIn(SHARPNESS),
    )

    companion object {
        val DEFAULT = ReliefLook()

        val SPEED = 0.2f..3f
        val AMOUNT = 0f..2f
        val LINES = 0.2f..1.6f
        val SATURATION = 0f..1.5f
        val SHARPNESS = 0.5f..1f

        /** The backup needs their names to keep a whole number a float. */
        internal val FLOAT_KEYS = setOf(
            "full_player_relief_speed", "full_player_relief_reaction", "full_player_relief_rings", "full_player_relief_spin",
            "full_player_relief_lines", "full_player_relief_saturation", "full_player_relief_sharpness",
        )

        fun load(): ReliefLook = ReliefLook(
            speed = Prefs.getFloat("full_player_relief_speed", DEFAULT.speed),
            reaction = Prefs.getFloat("full_player_relief_reaction", DEFAULT.reaction),
            rings = Prefs.getFloat("full_player_relief_rings", DEFAULT.rings),
            spin = Prefs.getFloat("full_player_relief_spin", DEFAULT.spin),
            lines = Prefs.getFloat("full_player_relief_lines", DEFAULT.lines),
            saturation = Prefs.getFloat("full_player_relief_saturation", DEFAULT.saturation),
            sharpness = Prefs.getFloat("full_player_relief_sharpness", DEFAULT.sharpness),
            isAppColors = Prefs.getBoolean("full_player_relief_app_colors", DEFAULT.isAppColors),
            isStill = Prefs.getBoolean("full_player_relief_still", DEFAULT.isStill),
            isSmooth = Prefs.getBoolean("full_player_relief_smooth", DEFAULT.isSmooth),
        ).coerced()

        fun save(look: ReliefLook) {
            Prefs.putFloat("full_player_relief_speed", look.speed)
            Prefs.putFloat("full_player_relief_reaction", look.reaction)
            Prefs.putFloat("full_player_relief_rings", look.rings)
            Prefs.putFloat("full_player_relief_spin", look.spin)
            Prefs.putFloat("full_player_relief_lines", look.lines)
            Prefs.putFloat("full_player_relief_saturation", look.saturation)
            Prefs.putFloat("full_player_relief_sharpness", look.sharpness)
            Prefs.putBoolean("full_player_relief_app_colors", look.isAppColors)
            Prefs.putBoolean("full_player_relief_still", look.isStill)
            Prefs.putBoolean("full_player_relief_smooth", look.isSmooth)
        }
    }
}
