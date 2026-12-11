package com.alananasss.kittytune.ui.home

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.AtomicFiles
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File

/**
 * The home feed's offline copy, one file per interface language (`home_cache/<lang>.json`), read once at start-up.
 *
 * It was a `NamedPrefs("home_cache")` store: every language ever used kept its ~1 MB of JSON there, and a
 * NamedPrefs store stays in memory, whole, for the life of the process. Three languages came to about 5 MB of
 * strings held only so the next write could put them back in the file.
 */
internal object HomeCacheFiles {
    private val dir: File get() = File(AppDirs.dataDir, "home_cache")
    private val legacy: File get() = File(AppDirs.dataDir, "home_cache.json")
    private const val LEGACY_PREFIX = "cached_home_data_"

    private fun fileFor(lang: String) = File(dir, lang.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifEmpty { "default" } + ".json")

    @Synchronized
    fun <T> read(lang: String, parse: (java.io.Reader) -> T): T? {
        migrateLegacy()
        // Parsed as it is read: the whole text in memory first was several times the size of what is kept.
        return fileFor(lang).takeIf { it.exists() }?.bufferedReader()?.use(parse)
    }

    @Synchronized
    fun write(lang: String, json: String) {
        runCatching {
            dir.mkdirs()
            val target = fileFor(lang)
            val tmp = File(dir, target.name + ".tmp")
            tmp.writeText(json)
            AtomicFiles.replace(tmp, target)
        }
    }

    @Synchronized
    fun clear() {
        runCatching { legacy.delete() }
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    /** Splits the old shared store into per-language files, once. */
    private fun migrateLegacy() {
        val old = legacy
        if (!old.exists()) return
        runCatching {
            Json.parseToJsonElement(old.readText()).jsonObject.forEach { (key, value) ->
                if (!key.startsWith(LEGACY_PREFIX)) return@forEach
                val text = (value as? JsonPrimitive)?.contentOrNull ?: return@forEach
                val lang = key.removePrefix(LEGACY_PREFIX)
                if (!fileFor(lang).exists()) write(lang, text)
            }
        }
        runCatching { old.delete() }
    }
}
