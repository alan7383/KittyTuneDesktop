package com.alananasss.kittytune.data

import com.google.gson.JsonObject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.math.floor

internal object BackupPreferenceValues {
    private val playerFloats = setOf(
        "ai_score_threshold",
        "font_grad",
        "font_opsz",
        "font_rond",
        "font_slnt",
        "font_wdth",
        "full_player_cover_feather_amount",
        "full_player_cover_scale",
        "haptics_contrast",
        "haptics_strength",
        "lyrics_active_scale",
        "lyrics_bounce_factor",
        "lyrics_fill_transition_width",
        "lyrics_font_size",
        "lyrics_fullscreen_active_scale",
        "lyrics_fullscreen_bounce_factor",
        "lyrics_fullscreen_fill_transition_width",
        "lyrics_fullscreen_font_size",
        "lyrics_fullscreen_glow_factor",
        "lyrics_fullscreen_horizontal_margin",
        "lyrics_fullscreen_line_spacing",
        "lyrics_fullscreen_vertical_offset",
        "lyrics_glow_factor",
        "lyrics_horizontal_margin",
        "lyrics_line_spacing",
        "lyrics_sidebar_active_scale",
        "lyrics_sidebar_bounce_factor",
        "lyrics_sidebar_fill_transition_width",
        "lyrics_sidebar_font_size",
        "lyrics_sidebar_glow_factor",
        "lyrics_sidebar_horizontal_margin",
        "lyrics_sidebar_line_spacing",
        "lyrics_sidebar_vertical_offset",
        "lyrics_vertical_offset",
        "lyrics_wheel_lines",
        "seek_wheel_seconds",
    ) + com.alananasss.kittytune.data.local.FluidLook.FLOAT_KEYS +
        com.alananasss.kittytune.data.local.ReliefLook.FLOAT_KEYS +
        com.alananasss.kittytune.data.local.LyricsLook.FLOAT_KEYS
    private val playerLongs = setOf(
        "app_first_launch_time",
        "cached_user_id",
        "last_position",
        "last_used_playlist_id",
        "support_banner_remind_later_until",
    )

    fun types(snapshot: Map<String, JsonElement>): Map<String, String> = snapshot.mapValues { (key, v) ->
        val p = v as? JsonPrimitive ?: return@mapValues "other"
        when {
            p.isString -> "other"
            p.booleanOrNull != null -> "other"
            p.longOrNull != null -> {
                val n = p.longOrNull!!
                when {
                    key in playerFloats -> "float"
                    key in playerLongs || key.startsWith("time_") -> "long"
                    n.toInt().toLong() != n -> "long"
                    else -> "int"
                }
            }
            p.doubleOrNull != null -> "float"
            else -> "other"
        }
    }

    fun decodeToPrefs(
        values: JsonObject,
        types: Map<String, String> = emptyMap(),
        excludedKeys: Set<String> = emptySet(),
    ): Map<String, JsonElement> = buildMap {
        val sep = 31.toChar().toString()
        for ((key, value) in values.entrySet()) {
            if (key in excludedKeys || value.isJsonNull) continue
            val elem: JsonElement? = when {
                value.isJsonArray -> JsonPrimitive(value.asJsonArray.mapNotNull { runCatching { it.asString }.getOrNull() }.joinToString(sep))
                value.isJsonPrimitive && value.asJsonPrimitive.isBoolean -> JsonPrimitive(value.asBoolean)
                value.isJsonPrimitive && value.asJsonPrimitive.isString -> JsonPrimitive(value.asString)
                value.isJsonPrimitive && value.asJsonPrimitive.isNumber -> {
                    val d = value.asDouble
                    val kind = types[key] ?: when {
                        key in playerLongs || key.startsWith("time_") -> "long"
                        key in playerFloats -> "float"
                        floor(d) != d -> "float"
                        else -> "int"
                    }
                    when (kind) {
                        "long" -> JsonPrimitive(value.asLong)
                        "float" -> JsonPrimitive(value.asFloat)
                        else -> {
                            val asLong = value.asLong
                            if (asLong.toInt().toLong() == asLong) JsonPrimitive(asLong.toInt()) else JsonPrimitive(asLong)
                        }
                    }
                }
                else -> null
            }
            if (elem != null) put(key, elem)
        }
    }

    fun snapshotToPlainMap(snapshot: Map<String, JsonElement>): Map<String, Any?> = snapshot.mapValues { (_, v) ->
        val p = v as? JsonPrimitive ?: return@mapValues v.toString()
        when {
            p.isString -> p.contentOrNull
            p.booleanOrNull != null -> p.booleanOrNull
            p.longOrNull != null -> p.longOrNull
            p.doubleOrNull != null -> p.doubleOrNull
            else -> p.contentOrNull
        }
    }
}
