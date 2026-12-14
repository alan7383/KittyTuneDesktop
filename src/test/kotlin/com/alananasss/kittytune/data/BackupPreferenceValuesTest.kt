package com.alananasss.kittytune.data

import com.google.gson.JsonParser
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupPreferenceValuesTest {
    @Test
    fun legacyValuesKeepTheirReadersTypes() {
        val raw = JsonParser.parseString(
            """{"cached_user_id":9007199254740993,"last_used_playlist_id":-42,"haptics_contrast":0.75,"lyrics_sidebar_active_scale":1.25,"repeat_mode":2,"custom_float":0.35}"""
        ).asJsonObject
        val values = BackupPreferenceValues.decodeToPrefs(raw)
        assertEquals(9007199254740993L, (values["cached_user_id"] as JsonPrimitive).longOrNull)
        assertEquals(-42L, (values["last_used_playlist_id"] as JsonPrimitive).longOrNull)
        assertEquals(0.75f, (values["haptics_contrast"] as JsonPrimitive).floatOrNull)
        assertEquals(1.25f, (values["lyrics_sidebar_active_scale"] as JsonPrimitive).floatOrNull)
        assertEquals(0.35f, (values["custom_float"] as JsonPrimitive).floatOrNull)
        assertEquals(2, (values["repeat_mode"] as JsonPrimitive).intOrNull)
    }

    @Test
    fun newNumericKeysRoundTripWithTypeHints() {
        val types = BackupPreferenceValues.types(
            mapOf(
                "future" to JsonPrimitive(Long.MAX_VALUE),
                "decimal" to JsonPrimitive(0.125f),
            )
        )
        val raw = JsonParser.parseString("""{"future":9223372036854775807,"decimal":0.125}""").asJsonObject
        val decoded = BackupPreferenceValues.decodeToPrefs(raw, types)
        assertEquals(Long.MAX_VALUE, (decoded["future"] as JsonPrimitive).longOrNull)
        assertEquals(0.125f, (decoded["decimal"] as JsonPrimitive).floatOrNull)
    }
}
