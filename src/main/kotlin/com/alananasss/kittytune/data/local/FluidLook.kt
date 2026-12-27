package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.core.Prefs

/**
 * What the full player's Apple Music background is made of.
 *
 * - [ARTWORK]: four turning copies of the sleeve, twisted and blurred. The default.
 * - [MESH]: the sleeve melted down to its colours and poured over a bending sheet.
 * - [SILK]: folds of cloth in the sleeve's colours.
 * - [SAND]: dunes of metallic sand in the sleeve's colours.
 */
enum class FluidScene { ARTWORK, MESH, SILK, SAND }

/**
 * Every choice about the Apple Music background. The amounts are multipliers of what each scene was drawn to
 * look like, so 1 is always the intended look and a value means the same thing whichever scene is chosen.
 */
data class FluidLook(
    val scene: FluidScene = FluidScene.ARTWORK,
    val speed: Float = 1f,
    /** How far the sheet bends, the sleeve twists, the cloth folds or the dunes rise. */
    val shape: Float = 1f,
    val saturation: Float = 1f,
    val brightness: Float = 1f,
    /** [FluidScene.ARTWORK] only: the others have no picture left to blur. */
    val blur: Float = 1f,
    val vignette: Float = 0f,
    /** How much the field moves with the bass; 0 turns it off. */
    val beat: Float = 0f,
    /** How much darker it gets while the lyrics are on screen. */
    val lyricsDim: Float = 0f,
    /** Light running along the folds and the crests ([FluidScene.SILK], [FluidScene.SAND]). */
    val sheen: Float = 0.5f,
    val grain: Float = 0.6f,
    val sparkle: Float = 0.6f,
    /** The colours without the movement. */
    val isStill: Boolean = false,
) {
    fun coerced() = copy(
        speed = speed.coerceIn(SPEED),
        shape = shape.coerceIn(SHAPE),
        saturation = saturation.coerceIn(SATURATION),
        brightness = brightness.coerceIn(BRIGHTNESS),
        blur = blur.coerceIn(BLUR),
        vignette = vignette.coerceIn(UNIT),
        beat = beat.coerceIn(UNIT),
        lyricsDim = lyricsDim.coerceIn(DIM),
        sheen = sheen.coerceIn(UNIT),
        grain = grain.coerceIn(UNIT),
        sparkle = sparkle.coerceIn(UNIT),
    )

    /** The same mood in another scene; amounts set by hand are kept as they are. */
    fun withScene(scene: FluidScene): FluidLook {
        val mood = FluidMood.of(this)
        return copy(scene = scene).let { mood?.applyTo(it) ?: it }
    }

    companion object {
        /** The turning sleeves with nothing added: the background as it was before it could be changed. */
        val DEFAULT = FluidLook()

        /** [scene] as it was drawn to look. The turning sleeves want nothing on top; the others were made with these. */
        fun of(scene: FluidScene): FluidLook =
            if (scene == FluidScene.ARTWORK) DEFAULT else FluidLook(scene, vignette = 0.5f, beat = 0.5f, lyricsDim = 0.15f)

        val SPEED = 0.2f..3f
        val SHAPE = 0f..2f
        val SATURATION = 0f..2f
        val BRIGHTNESS = 0.4f..1.6f
        val BLUR = 0.2f..2f
        val UNIT = 0f..1f
        val DIM = 0f..0.6f

        /** Not `fluid_*` floats alone: the backup needs their names to keep a whole number a float. */
        internal val FLOAT_KEYS = setOf(
            "full_player_fluid_speed", "full_player_fluid_shape", "full_player_fluid_saturation",
            "full_player_fluid_brightness", "full_player_fluid_blur", "full_player_fluid_vignette",
            "full_player_fluid_beat", "full_player_fluid_lyrics_dim", "full_player_fluid_sheen",
            "full_player_fluid_grain", "full_player_fluid_sparkle",
        )

        fun load(): FluidLook = FluidLook(
            scene = FluidScene.entries.firstOrNull { it.name == Prefs.getString("full_player_fluid_scene", null) } ?: DEFAULT.scene,
            speed = Prefs.getFloat("full_player_fluid_speed", DEFAULT.speed),
            shape = Prefs.getFloat("full_player_fluid_shape", DEFAULT.shape),
            saturation = Prefs.getFloat("full_player_fluid_saturation", DEFAULT.saturation),
            brightness = Prefs.getFloat("full_player_fluid_brightness", DEFAULT.brightness),
            blur = Prefs.getFloat("full_player_fluid_blur", DEFAULT.blur),
            vignette = Prefs.getFloat("full_player_fluid_vignette", DEFAULT.vignette),
            beat = Prefs.getFloat("full_player_fluid_beat", DEFAULT.beat),
            lyricsDim = Prefs.getFloat("full_player_fluid_lyrics_dim", DEFAULT.lyricsDim),
            sheen = Prefs.getFloat("full_player_fluid_sheen", DEFAULT.sheen),
            grain = Prefs.getFloat("full_player_fluid_grain", DEFAULT.grain),
            sparkle = Prefs.getFloat("full_player_fluid_sparkle", DEFAULT.sparkle),
            isStill = Prefs.getBoolean("full_player_fluid_still", DEFAULT.isStill),
        ).coerced()

        fun save(look: FluidLook) {
            Prefs.putString("full_player_fluid_scene", look.scene.name)
            Prefs.putFloat("full_player_fluid_speed", look.speed)
            Prefs.putFloat("full_player_fluid_shape", look.shape)
            Prefs.putFloat("full_player_fluid_saturation", look.saturation)
            Prefs.putFloat("full_player_fluid_brightness", look.brightness)
            Prefs.putFloat("full_player_fluid_blur", look.blur)
            Prefs.putFloat("full_player_fluid_vignette", look.vignette)
            Prefs.putFloat("full_player_fluid_beat", look.beat)
            Prefs.putFloat("full_player_fluid_lyrics_dim", look.lyricsDim)
            Prefs.putFloat("full_player_fluid_sheen", look.sheen)
            Prefs.putFloat("full_player_fluid_grain", look.grain)
            Prefs.putFloat("full_player_fluid_sparkle", look.sparkle)
            Prefs.putBoolean("full_player_fluid_still", look.isStill)
        }
    }
}

/** Ready-made moods. They set the amounts and leave the scene alone. */
enum class FluidMood(val labelKey: String) {
    CALM("fluid_mood_calm"),
    BALANCED("fluid_mood_balanced"),
    VIVID("fluid_mood_vivid"),
    CLUB("fluid_mood_club");

    fun applyTo(look: FluidLook): FluidLook = FluidLook.of(look.scene).copy(isStill = look.isStill).let {
        when (this) {
            CALM -> it.copy(speed = 0.5f, shape = 0.8f, saturation = 0.85f, brightness = 0.85f, beat = 0f, lyricsDim = 0.2f, sparkle = 0.3f)
            BALANCED -> it
            VIVID -> it.copy(speed = 1.2f, shape = 1.25f, saturation = 1.35f, brightness = 1.15f, vignette = 0.35f, sheen = 0.7f, lyricsDim = 0.1f)
            CLUB -> it.copy(speed = 1.8f, shape = 1.4f, saturation = 1.4f, vignette = 0.7f, beat = 1f, sheen = 0.8f, sparkle = 1f)
        }
    }

    companion object {
        /** The mood these amounts are, or null once one of them has been moved. */
        fun of(look: FluidLook): FluidMood? = entries.firstOrNull { it.applyTo(look) == look }
    }
}
