package com.alananasss.kittytune

import com.alananasss.kittytune.core.Strings
import com.alananasss.kittytune.core.pluralStr
import com.alananasss.kittytune.core.str
import com.alananasss.kittytune.data.local.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

class LocalizationParityTest {

    private val languages = AppLanguage.entries.filter { it != AppLanguage.SYSTEM }.map { it.code }

    private fun loadKeys(lang: String): Map<String, String> {
        val file = File("src/main/resources/i18n/strings-$lang.xml")
        assertTrue("Resource file strings-$lang.xml should exist", file.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val result = mutableMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            val name = el.getAttribute("name")
            val text = el.textContent
            assertFalse("Duplicate localization key in $lang: $name", result.containsKey(name))
            assertFalse("Empty localization string in $lang: $name", text.isBlank())
            result[name] = text
        }
        return result
    }

    private fun loadPlurals(lang: String): Map<String, Map<String, String>> {
        val file = File("src/main/resources/i18n/strings-$lang.xml")
        assertTrue("Resource file strings-$lang.xml should exist", file.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("plurals")
        val result = mutableMapOf<String, Map<String, String>>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            val name = el.getAttribute("name")
            assertFalse("Duplicate plurals key in $lang: $name", result.containsKey(name))
            val items = el.getElementsByTagName("item")
            val forms = mutableMapOf<String, String>()
            for (j in 0 until items.length) {
                val item = items.item(j) as Element
                val quantity = item.getAttribute("quantity")
                val text = item.textContent
                assertFalse("Empty quantity attribute in $lang/$name", quantity.isBlank())
                assertFalse("Duplicate quantity '$quantity' in $lang/$name", forms.containsKey(quantity))
                assertFalse("Empty plural form in $lang/$name[$quantity]", text.isBlank())
                forms[quantity] = text
            }
            assertTrue("Plurals $lang/$name must define at least one form", forms.isNotEmpty())
            result[name] = forms
        }
        return result
    }

    @Test
    fun testAllLanguagesHaveFullParityWithEnglish() {
        val enStrings = loadKeys("en")
        assertTrue("English strings should not be empty", enStrings.isNotEmpty())

        for (lang in languages) {
            if (lang == "en") continue
            val langStrings = loadKeys(lang)
            val missing = enStrings.keys - langStrings.keys
            assertTrue(
                "Language '$lang' is missing ${missing.size} keys from strings-en.xml: ${missing.take(10)}",
                missing.isEmpty()
            )
            val extra = langStrings.keys - enStrings.keys
            assertTrue("Language '$lang' contains keys absent from English: ${extra.take(10)}", extra.isEmpty())
        }
    }

    @Test
    fun testTranslationFormatArgumentsMatchEnglish() {
        val pattern = Regex("""(?<![0-9])%(?:(\d+)\$)?([-#+0,(<]*)(\d+)?(?:\.\d+)?([tT][a-zA-Z]|[a-zA-Z%])""")
        fun arguments(value: String): List<String> {
            var implicit = 0
            var previous = 0
            return pattern.findAll(value).mapNotNull { match ->
                val kind = match.groupValues[4].lowercase()
                if (kind == "%" || kind == "n") return@mapNotNull null
                val slot = match.groupValues[1].toIntOrNull()
                    ?: if ("<" in match.groupValues[2]) previous else ++implicit
                previous = slot
                "$slot:$kind"
            }.sorted().toList()
        }
        val english = loadKeys("en")
        for (lang in languages - "en") {
            val translated = loadKeys(lang)
            for ((key, value) in english) {
                assertEquals("Format arguments differ: $lang/$key", arguments(value), arguments(translated.getValue(key)))
            }
        }
    }

    @Test
    fun testEveryOnboardingStringIsTranslated() {
        val english = loadKeys("en").filterKeys { it.startsWith("onboard_") }
        assertTrue(english.isNotEmpty())
        for (lang in languages - "en") {
            val translated = loadKeys(lang)
            for ((key, text) in english) {
                assertFalse("Empty onboarding translation: $lang/$key", translated[key].isNullOrBlank())
                if (key != "onboard_discord_label") assertNotEquals("Untranslated onboarding text: $lang/$key", text, translated[key])
            }
        }
    }

    @Test
    fun testVietnameseScreenshotKeysAreTranslated() {
        val viStrings = loadKeys("vi")
        val enStrings = loadKeys("en")

        val keysToCheck = listOf(
            "pref_info_half",
            "pref_info_half_remember",
            "pref_auto_update_subtitle",
            "pref_custom_font",
            "pref_custom_font_subtitle",
            "pref_sidebar_hover_expand",
            "pref_sidebar_hover_expand_sub"
        )

        for (key in keysToCheck) {
            assertTrue("strings-vi.xml should contain $key", viStrings.containsKey(key))
            assertFalse("strings-vi.xml value for $key should not be blank", viStrings[key].isNullOrBlank())
            // Ensure it's not simply the English string copy-pasted
            assertNotEquals("strings-vi.xml for $key should not equal English fallback", enStrings[key], viStrings[key])
        }
    }

    @Test
    fun testStringsResolutionInAllLanguages() {
        val previousLang = Strings.appLanguage
        try {
            for (lang in languages) {
                Strings.appLanguage = lang
                assertEquals(lang, Strings.resolvedLanguage)

                // Test volume and like
                val vol = str("volume_title")
                assertFalse("volume_title in $lang should not be empty", vol.isBlank())
                assertNotEquals("volume_title", vol)

                val like = str("player_like")
                assertFalse("player_like in $lang should not be empty", like.isBlank())
                assertNotEquals("player_like", like)
            }
        } finally {
            Strings.appLanguage = previousLang
        }
    }

    @Test
    fun testBrazilianPortugueseSelectionAndSystemLocale() {
        val previousLanguage = Strings.appLanguage
        val previousLocale = Locale.getDefault()
        val previousDisplayLocale = Locale.getDefault(Locale.Category.DISPLAY)
        val previousFormatLocale = Locale.getDefault(Locale.Category.FORMAT)
        val brazil = Locale.forLanguageTag("pt-BR")
        try {
            Locale.setDefault(Locale.US)
            Strings.appLanguage = AppLanguage.BRAZILIAN_PORTUGUESE.code
            assertEquals(brazil, Strings.locale())
            assertEquals("pt-BR,pt;q=0.9,en;q=0.8", Strings.getAcceptLanguage())
            assertEquals("Português (Brasil)", str(AppLanguage.BRAZILIAN_PORTUGUESE.labelKey))
            assertEquals("Bom dia", str("home_greeting_morning"))
            assertEquals("Mix de KittyTune", str("artist_preset_mix", "KittyTune"))

            Strings.appLanguage = AppLanguage.SYSTEM.code
            Locale.setDefault(brazil)
            assertEquals("pt-BR", Strings.resolvedLanguage)
            assertEquals("Bom dia", str("home_greeting_morning"))

            Locale.setDefault(Locale.forLanguageTag("pt-PT"))
            assertEquals("en", Strings.resolvedLanguage)
        } finally {
            Locale.setDefault(previousLocale)
            Locale.setDefault(Locale.Category.DISPLAY, previousDisplayLocale)
            Locale.setDefault(Locale.Category.FORMAT, previousFormatLocale)
            Strings.appLanguage = previousLanguage
        }
    }

    @Test
    fun testPlayerDesignStringsInAllLanguages() {
        val previousLang = Strings.appLanguage
        val playerDesignKeys = listOf(
            "pref_player_design",
            "pref_player_design_sub",
            "player_preview_title",
            "player_preview_sub",
            "player_shape_title",
            "player_shape_desc",
            "player_shape_default",
            "player_shape_rounded",
            "player_shape_floating",
            "pref_volume_slider_title",
            "player_buttons_title",
            "player_button_lyrics",
            "player_button_shuffle",
            "player_button_repeat",
            "player_advanced_title",
            "pref_seek_wheel",
            "pref_show_remaining_time",
            "pref_show_remaining_time_desc"
        )
        try {
            for (lang in languages) {
                Strings.appLanguage = lang
                assertEquals(lang, Strings.resolvedLanguage)

                for (key in playerDesignKeys) {
                    val resolved = str(key)
                    assertFalse("$key in $lang should not be blank", resolved.isBlank())
                    assertNotEquals("$key should be localized, not return key in $lang", key, resolved)
                }
            }
        } finally {
            Strings.appLanguage = previousLang
        }
    }

    @Test
    fun testAllLanguagesHavePluralParityAndFormsWithEnglish() {
        val enPlurals = loadPlurals("en")
        assertTrue("English plurals should not be empty", enPlurals.isNotEmpty())
        val argPattern = Regex("""(?<![0-9])%(?:(\d+)\$)?([-#+0,(<]*)(\d+)?(?:\.\d+)?([tT][a-zA-Z]|[a-zA-Z%])""")
        fun arguments(value: String): List<String> {
            var implicit = 0
            var previous = 0
            return argPattern.findAll(value).mapNotNull { match ->
                val kind = match.groupValues[4].lowercase()
                if (kind == "%" || kind == "n") return@mapNotNull null
                val slot = match.groupValues[1].toIntOrNull()
                    ?: if ("<" in match.groupValues[2]) previous else ++implicit
                previous = slot
                "$slot:$kind"
            }.sorted().toList()
        }
        val requiredQuantities = mapOf(
            "ru" to setOf("one", "few", "many", "other"),
            "en" to setOf("one", "other"),
            "fr" to setOf("one", "other"),
            "de" to setOf("one", "other"),
            "pt-BR" to setOf("one", "other"),
            "hu" to setOf("other"),
            "tr" to setOf("other"),
            "vi" to setOf("other"),
        )
        for (lang in languages) {
            val langPlurals = loadPlurals(lang)
            val missing = enPlurals.keys - langPlurals.keys
            assertTrue("Language '$lang' is missing plurals: $missing", missing.isEmpty())
            val extra = langPlurals.keys - enPlurals.keys
            assertTrue("Language '$lang' has extra plurals: $extra", extra.isEmpty())
            val needed = requiredQuantities.getValue(lang)
            for ((key, enForms) in enPlurals) {
                val enArgs = arguments(enForms.getValue("other"))
                val forms = langPlurals.getValue(key)
                val missingForms = needed - forms.keys
                assertTrue("Language '$lang'/$key is missing plural forms $missingForms", missingForms.isEmpty())
                for ((qty, text) in forms) {
                    assertEquals("Plural format args differ: $lang/$key[$qty]", enArgs, arguments(text))
                }
            }
        }
    }

    @Test
    fun testTrackCountPluralizationAcrossLanguages() {
        val previousLang = Strings.appLanguage
        try {
            Strings.appLanguage = "ru"
            val expectedNom = mapOf(
                0 to "0 треков",
                1 to "1 трек",
                2 to "2 трека",
                4 to "4 трека",
                5 to "5 треков",
                11 to "11 треков",
                12 to "12 треков",
                14 to "14 треков",
                20 to "20 треков",
                21 to "21 трек",
                22 to "22 трека",
                25 to "25 треков",
                31 to "31 трек",
                101 to "101 трек",
                111 to "111 треков",
            )
            for ((count, expected) in expectedNom) {
                assertEquals("playlist_num_tracks for $count", expected, pluralStr("playlist_num_tracks", count))
            }
            assertEquals("Добавить 21 трек в…", pluralStr("add_to_playlist_title_multi", 21))
            assertEquals("Добавить 22 трека в…", pluralStr("add_to_playlist_title_multi", 22))
            assertEquals("Добавить 11 треков в…", pluralStr("add_to_playlist_title_multi", 11))
            assertEquals("21 трек на основе DJ — в очереди.", pluralStr("mix_done", 21, 21, "DJ"))
            assertEquals("Готово: 15 из 21 трека в плейлисте «Mix»", pluralStr("vk_import_done", 21, 15, 21, "Mix"))
            assertEquals("Готово: 5 из 5 треков в плейлисте «Mix»", pluralStr("vk_import_done", 5, 5, 5, "Mix"))
            assertEquals("21 трек в кэше · 4.2 МБ", pluralStr("karaoke_cache_stats", 21, 21, "4.2"))
            assertEquals(
                "Плейлист заполнен: SoundCloud хранит не более 500 треков в плейлисте, поэтому 21 трек не добавлен.",
                pluralStr("playlist_full_tracks_not_added", 21)
            )

            Strings.appLanguage = "fr"
            assertEquals("0 titre", pluralStr("playlist_num_tracks", 0))
            assertEquals("1 titre", pluralStr("playlist_num_tracks", 1))
            assertEquals("2 titres", pluralStr("playlist_num_tracks", 2))
            assertEquals("21 titres", pluralStr("playlist_num_tracks", 21))

            Strings.appLanguage = "en"
            assertEquals("0 tracks", pluralStr("playlist_num_tracks", 0))
            assertEquals("1 track", pluralStr("playlist_num_tracks", 1))
            assertEquals("21 tracks", pluralStr("playlist_num_tracks", 21))

            Strings.appLanguage = "pt-BR"
            assertEquals("1 faixa", pluralStr("playlist_num_tracks", 1))
            assertEquals("21 faixas", pluralStr("playlist_num_tracks", 21))

            Strings.appLanguage = "de"
            assertEquals("1 Titel", pluralStr("playlist_num_tracks", 1))
            assertEquals("21 Titel", pluralStr("playlist_num_tracks", 21))
            assertEquals("Fertig: 1 von 1 Titel in der Playlist „Mix“", pluralStr("vk_import_done", 1, 1, 1, "Mix"))
            assertEquals("Fertig: 2 von 21 Titeln in der Playlist „Mix“", pluralStr("vk_import_done", 21, 2, 21, "Mix"))

            for (lang in listOf("hu", "tr", "vi")) {
                Strings.appLanguage = lang
                val one = pluralStr("playlist_num_tracks", 1)
                val twentyOne = pluralStr("playlist_num_tracks", 21)
                assertTrue("$lang/playlist_num_tracks(1) should contain 1: $one", one.contains("1"))
                assertTrue("$lang/playlist_num_tracks(21) should contain 21: $twentyOne", twentyOne.contains("21"))
            }
        } finally {
            Strings.appLanguage = previousLang
        }
    }
}
