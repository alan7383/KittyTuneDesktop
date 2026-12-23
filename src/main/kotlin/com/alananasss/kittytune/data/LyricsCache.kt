package com.alananasss.kittytune.data

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.ui.player.lyrics.LyricLine
import com.alananasss.kittytune.ui.player.lyrics.LyricSinger
import com.alananasss.kittytune.ui.player.lyrics.LyricsUtils
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Disk cache for resolved lyrics, keyed by track.
 *
 * Resolving lyrics costs up to a dozen HTTP round trips: several generated queries, each hitting
 * two providers, then a second pass for translation. Doing that from scratch on every play is why
 * lyrics arrived ten seconds late and why the screen flashed "unavailable" in the meantime
 * (issue #33). A hit here is a single small file read, so the lyrics are on screen in the same
 * frame the track starts.
 *
 * An entry records the provider preference it was resolved under, because that changes the *content*, not just the
 * presentation. The words are kept as the provider sent them: machine translation and romanisation have a cache of their
 * own (see [com.alananasss.kittytune.data.translation.TranslationCache]). They used to be written in here, so one refused
 * request left the song "translated" with nothing for ninety days (issue #215).
 *
 * Misses are cached too, with a much shorter life: a track with no lyrics anywhere should not pay
 * for the full search on every play, but lyrics do get uploaded, so the answer has to expire.
 */
object LyricsCache {

    /** A resolved lookup: either the lyrics, or the recorded fact that there were none. */
    data class Entry(
        val found: Boolean,
        val lines: List<LyricLine> = emptyList(),
        val plain: String? = null,
        /** Which provider the content came from, for the "wrong lyrics" affordance. */
        val provider: String? = null,
        val providerPreference: String? = null,
        /** Only set in entries written before translations had their own cache; those are resolved again. */
        val translationLang: String? = null,
        val romanized: Boolean = false,
        val savedAtMs: Long = System.currentTimeMillis(),
        /**
         * Stamped with [CURRENT_SCHEMA] by [put]; anything else was resolved by rules since changed. Zero by
         * default, so a file written before the field existed reads as old.
         */
        val schema: Int = 0,
        /** The song's Musixmatch id when the lyrics are from there, to look its community translations up. */
        val mxmTrackId: Long? = null,
    ) {
        @Suppress("SENSELESS_COMPARISON")
        fun sanitized(): Entry {
            val cleanPlain = plain?.let { p ->
                if (com.alananasss.kittytune.ui.player.lyrics.LyricsUtils.isYamlContent(p)) {
                    com.alananasss.kittytune.ui.player.lyrics.LyricsUtils.extractPlainLyricsFromYaml(p)
                } else p
            }?.takeIf { it.isNotBlank() }
            val rawLines: List<LyricLine>? = lines
            val cleanLines = (rawLines ?: emptyList()).map { line ->
                var updated = line
                if (updated.words == null) {
                    updated = updated.copy(words = emptyList())
                }
                if (updated.singer == null) {
                    updated = updated.copy(singer = LyricSinger.DEFAULT)
                }
                updated
            }
            return copy(lines = cleanLines, plain = cleanPlain)
        }
    }

    /**
     * Older entries are resolved again. Version 4 refreshes caches written while LRCLIB's word timings
     * were stripped or excluded from provider ranking.
     */
    private const val CURRENT_SCHEMA = 4

    // 24 entries is enough for upcoming + recently-played; anything older reloads from disk in
    // <5 ms. The previous 64 was wasteful for word-synced / enhanced lyrics (TTML, QRC) which can
    // be 50-150 KB per entry — 64 × 150 KB = ~10 MB worst case. 24 × 150 KB = ~3.6 MB (audit
    // Phase 2 RAM gain).
    private const val MAX_MEMORY_ENTRIES = 24
    private val FOUND_TTL_MS = 90L * 24 * 60 * 60 * 1000 // 90 days
    private val MISS_TTL_MS = 12L * 60 * 60 * 1000 // 12 hours

    private val gson = Gson()
    private val entryType = object : TypeToken<Entry>() {}.type

    private val dir: File by lazy { File(AppDirs.cacheDir, "lyrics").apply { mkdirs() } }

    /** Insertion-ordered so the oldest read is the one evicted; guarded by [memory] itself. */
    private val memory = ConcurrentHashMap<Long, Entry>()
    private val memoryOrder = ArrayDeque<Long>()

    /**
     * @return the cached lookup for [trackId] if it was resolved under the same preference and
     *   has not expired, otherwise null.
     */
    fun get(
        trackId: Long,
        providerPreference: String?,
    ): Entry? {
        val entry = memory[trackId] ?: readFromDisk(trackId)?.also { remember(trackId, it) } ?: return null
        if (entry.schema != CURRENT_SCHEMA) return null
        if (entry.providerPreference != providerPreference) return null
        if (entry.translationLang != null || entry.romanized) return null
        // Older entries could store an unparsed TTML document as "plain": treat them as a miss
        // so the track is resolved again instead of displaying raw <tt> tags.
        if (entry.lines.isEmpty() && entry.plain?.let(LyricsUtils::looksLikeTtml) == true) return null
        val ttl = if (entry.found) FOUND_TTL_MS else MISS_TTL_MS
        if (System.currentTimeMillis() - entry.savedAtMs > ttl) return null
        return entry
    }

    /**
     * Lightweight synced-lyrics lookup regardless of translation/romanization settings, used by
     * Automix's [com.alananasss.kittytune.audio.automix.LyricsIntroGuard] (#22) so smart intro skip
     * never jumps over the opening lines of a song.
     */
    fun getAnySyncedLines(trackId: Long): List<LyricLine>? {
        val entry = memory[trackId] ?: readFromDisk(trackId) ?: return null
        if (!entry.found || entry.lines.isEmpty()) return null
        if (System.currentTimeMillis() - entry.savedAtMs > FOUND_TTL_MS) return null
        return entry.lines
    }

    fun put(trackId: Long, entry: Entry) {
        val cleanEntry = entry.sanitized().copy(schema = CURRENT_SCHEMA)
        remember(trackId, cleanEntry)
        runCatching { File(dir, "$trackId.json").writeText(gson.toJson(cleanEntry)) }
    }

    /** Drops the entry for one track, so the next play resolves it again from the network. */
    fun invalidate(trackId: Long) {
        memory.remove(trackId)
        synchronized(memoryOrder) { memoryOrder.remove(trackId) }
        runCatching { File(dir, "$trackId.json").delete() }
    }

    fun clear() {
        memory.clear()
        synchronized(memoryOrder) { memoryOrder.clear() }
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    private fun readFromDisk(trackId: Long): Entry? = runCatching {
        val file = File(dir, "$trackId.json")
        if (!file.exists()) return null
        gson.fromJson<Entry>(file.readText(), entryType)?.takeIf { it.isWellFormed() }?.sanitized()
    }.getOrNull()

    /**
     * Gson fills fields by reflection and will happily leave a Kotlin non-null property null when
     * the JSON is truncated or saved by an older version. Sanitizing ensures default values are
     * present so callers never encounter an unexpected null.
     */
    @Suppress("SENSELESS_COMPARISON")
    private fun Entry.isWellFormed(): Boolean = runCatching {
        lines != null && lines.all { it != null && it.text != null }
    }.getOrDefault(false)

    private fun remember(trackId: Long, entry: Entry) {
        memory[trackId] = entry
        synchronized(memoryOrder) {
            memoryOrder.remove(trackId)
            memoryOrder.addLast(trackId)
            while (memoryOrder.size > MAX_MEMORY_ENTRIES) {
                memory.remove(memoryOrder.removeFirst())
            }
        }
    }
}
