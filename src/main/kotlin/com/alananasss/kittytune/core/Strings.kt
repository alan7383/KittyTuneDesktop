package com.alananasss.kittytune.core

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Desktop replacement for Android string resources.
 * Loads the catalogs in resources/i18n/ and resolves Android-style positional formats (%1$s, %d, ...).
 */
object Strings {

    /** A language tag or "system". */
    private var _appLanguage = androidx.compose.runtime.mutableStateOf("system")
    var appLanguage: String
        get() = _appLanguage.value
        set(value) {
            _appLanguage.value = value
            cache.clear()
        }

    private class Catalog(
        val strings: Map<String, String>,
        val plurals: Map<String, Map<String, String>>,
    )

    private val catalogs = ConcurrentHashMap<String, Catalog>()
    private val cache = ConcurrentHashMap<String, String>()

    /**
     * The locale to format dates and numbers with.
     *
     * The app's own language setting, not [Locale.getDefault]. Formatting followed the JVM default,
     * so a French app on an English system printed "25 Aug 2026" under a "Date d'ajout" header
     * (issue #33).
     */
    fun locale(): Locale = Locale.forLanguageTag(effectiveLang())

    /** The language tag in use after resolving "system". */
    val resolvedLanguage: String
        get() = effectiveLang()

    fun getAcceptLanguage(): String {
        return when (effectiveLang()) {
            "fr" -> "fr-FR,fr;q=0.9,en;q=0.8"
            "de" -> "de-DE,de;q=0.9,en;q=0.8"
            "hu" -> "hu-HU,hu;q=0.9,en;q=0.8"
            "ru" -> "ru-RU,ru;q=0.9,en;q=0.8"
            "vi" -> "vi-VN,vi;q=0.9,en;q=0.8"
            "tr" -> "tr-TR,tr;q=0.9,en;q=0.8"
            "pt-BR" -> "pt-BR,pt;q=0.9,en;q=0.8"
            "en" -> "en-US,en;q=0.9"
            else -> {
                val defaultLocale = Locale.getDefault()
                val lang = defaultLocale.language.ifBlank { "en" }
                val country = defaultLocale.country
                if (country.isNotBlank()) {
                    "$lang-$country,$lang;q=0.9,en;q=0.8"
                } else {
                    "$lang;q=0.9,en;q=0.8"
                }
            }
        }
    }

    private fun effectiveLang(): String = when (appLanguage) {
        "fr", "en", "de", "hu", "ru", "vi", "tr", "pt-BR" -> appLanguage
        else -> defaultLanguage(Locale.getDefault())
    }

    private fun defaultLanguage(locale: Locale): String = when (locale.language) {
        "fr", "de", "hu", "ru", "vi", "tr" -> locale.language
        "pt" -> if (locale.country == "BR") "pt-BR" else "en"
        else -> "en"
    }

    private fun catalog(lang: String): Catalog = catalogs.getOrPut(lang) {
        val stream = Strings::class.java.getResourceAsStream("/i18n/strings-$lang.xml")
            ?: return@getOrPut Catalog(emptyMap(), emptyMap())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stream)
        val stringNodes = doc.getElementsByTagName("string")
        val strings = buildMap {
            for (i in 0 until stringNodes.length) {
                val el = stringNodes.item(i) as Element
                val name = el.getAttribute("name")
                put(name, unescape(el.textContent))
            }
        }
        val pluralNodes = doc.getElementsByTagName("plurals")
        val plurals = buildMap {
            for (i in 0 until pluralNodes.length) {
                val el = pluralNodes.item(i) as Element
                val name = el.getAttribute("name")
                val itemNodes = el.getElementsByTagName("item")
                val forms = buildMap {
                    for (j in 0 until itemNodes.length) {
                        val item = itemNodes.item(j) as Element
                        val quantity = item.getAttribute("quantity")
                        if (quantity.isNotBlank()) {
                            put(quantity, unescape(item.textContent))
                        }
                    }
                }
                if (forms.isNotEmpty()) put(name, forms)
            }
        }
        Catalog(strings, plurals)
    }

    private fun table(lang: String): Map<String, String> = catalog(lang).strings

    private fun pluralTable(lang: String): Map<String, Map<String, String>> = catalog(lang).plurals

    internal fun pluralCategory(lang: String, count: Long): String {
        val n = kotlin.math.abs(count)
        return when (lang) {
            "ru" -> {
                val mod10 = n % 10L
                val mod100 = n % 100L
                when {
                    mod10 == 1L && mod100 != 11L -> "one"
                    mod10 in 2L..4L && mod100 !in 12L..14L -> "few"
                    else -> "many"
                }
            }
            "fr", "pt-BR" -> if (n == 0L || n == 1L) "one" else "other"
            "en", "de" -> if (n == 1L) "one" else "other"
            else -> "other"
        }
    }

    private fun unescape(raw: String): String = raw
        .removeSurrounding("\"")
        .replace("\\'", "'")
        .replace("\\\"", "\"")
        .replace("\\n", "\n")
        .replace("\\@", "@")
        .replace("\\?", "?")

    /** Equivalent of stringResource(R.string.key). Falls back to English, then to the key itself. */
    fun get(key: String): String {
        val lang = effectiveLang()
        return cache.getOrPut("$lang:$key") {
            table(lang)[key]
                ?: table("en")[key]
                ?: pluralTable(lang)[key]?.let { it["other"] ?: it.values.firstOrNull() }
                ?: pluralTable("en")[key]?.let { it["other"] ?: it.values.firstOrNull() }
                ?: key
        }
    }

    internal fun english(key: String): String = table("en")[key] ?: key

    /** Equivalent of stringResource(R.string.key, args...) with Android positional format support. */
    fun get(key: String, vararg args: Any?): String {
        val lang = effectiveLang()
        if (table(lang)[key] == null && table("en")[key] == null &&
            (pluralTable(lang)[key] != null || pluralTable("en")[key] != null)
        ) {
            val count = (args.firstOrNull() as? Number)?.toLong() ?: 0L
            return plural(key, count, *args)
        }
        val pattern = get(key)
        if (pattern == key && args.size == 1 && args[0] is String && !key.contains("%")) {
            return args[0] as String
        }
        return try {
            // Android uses java.util.Formatter syntax — same on JVM.
            String.format(pattern, *args)
        } catch (_: Exception) {
            pattern
        }
    }

    /** Equivalent of pluralStringResource(R.plurals.key, count, args...). */
    fun plural(key: String, count: Int, vararg args: Any?): String =
        plural(key, count.toLong(), *args)

    fun plural(key: String, count: Long, vararg args: Any?): String {
        val lang = effectiveLang()
        val pattern = pluralTable(lang)[key]?.let { forms ->
            forms[pluralCategory(lang, count)] ?: forms["other"] ?: forms.values.firstOrNull()
        } ?: pluralTable("en")[key]?.let { forms ->
            forms[pluralCategory("en", count)] ?: forms["other"] ?: forms.values.firstOrNull()
        } ?: table(lang)[key] ?: table("en")[key] ?: key
        val formatArgs = if (args.isEmpty()) arrayOf<Any?>(count) else args
        return try {
            String.format(pattern, *formatArgs)
        } catch (_: Exception) {
            pattern
        }
    }
}

/** Terse helper mirroring `stringResource(...)` call-sites: `str("app_name")`. */
fun str(key: String): String = Strings.get(key)
fun str(key: String, vararg args: Any?): String = Strings.get(key, *args)
fun pluralStr(key: String, count: Int, vararg args: Any?): String = Strings.plural(key, count, *args)
fun pluralStr(key: String, count: Long, vararg args: Any?): String = Strings.plural(key, count, *args)
