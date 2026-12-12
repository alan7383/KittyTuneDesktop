package com.alananasss.kittytune.ui.player.lyrics

import androidx.compose.runtime.Immutable
import com.alananasss.kittytune.data.lyrics.parsers.QRCParser
import com.alananasss.kittytune.data.lyrics.parsers.TTMLParser
import com.alananasss.kittytune.data.network.LrcLibResponse
import com.mpatric.mp3agic.Mp3File
import org.yaml.snakeyaml.Yaml
import java.io.File
import java.util.regex.Pattern

@Immutable
data class LyricWord(
    val text: String,
    val startTime: Long,
    val endTime: Long,
    val isBackground: Boolean = false,
    val backgroundPhrase: Int? = null,
) {
    val word: String get() = text
}

enum class LyricSinger {
    DEFAULT,
    SINGER_1,
    SINGER_2,
    BOTH
}

@Immutable
data class LyricLine(
    val text: String,
    val startTime: Long,
    val endTime: Long,
    val words: List<LyricWord> = emptyList(),
    val translation: String? = null,
    val romanization: String? = null,
    val singer: LyricSinger? = LyricSinger.DEFAULT,
    val isBackground: Boolean = false,
    val isInstrumental: Boolean = false,
    val durationMs: Long = 0L,
    val agent: String? = null
)

internal fun LyricLine.resolvedRawSinger(): LyricSinger =
    singer?.takeIf { it != LyricSinger.DEFAULT } ?: when (agent?.trim()?.lowercase()) {
        "v2", "singer2", "2" -> LyricSinger.SINGER_2
        "v1", "singer1", "1" -> LyricSinger.SINGER_1
        "both", "group", "all", "v1000", "v2000", "3", "v3" -> LyricSinger.BOTH
        else -> LyricSinger.DEFAULT
    }

internal fun LyricLine.isLeadVocal(): Boolean =
    !isInstrumental && !isBackground && text.isNotBlank() &&
        (words.isEmpty() || words.any { !it.isBackground && it.text.isNotBlank() })

/** Require separately attributed lead lines on each side before changing the song's alignment. */
internal fun hasDuetSecondSinger(lines: List<LyricLine>): Boolean {
    var hasFirst = false
    var hasSecond = false
    for (line in lines) {
        if (!line.isLeadVocal()) continue
        when (line.resolvedRawSinger()) {
            LyricSinger.SINGER_1 -> hasFirst = true
            LyricSinger.SINGER_2 -> hasSecond = true
            else -> Unit
        }
        if (hasFirst && hasSecond) return true
    }
    return false
}

internal fun LyricLine.effectiveDuetSinger(hasDuetLayout: Boolean): LyricSinger =
    if (hasDuetLayout) resolvedRawSinger() else LyricSinger.DEFAULT

fun isRtlText(text: String): Boolean {
    for (ch in text) {
        when (Character.getDirectionality(ch)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE -> return true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT,
            Character.DIRECTIONALITY_LEFT_TO_RIGHT_EMBEDDING,
            Character.DIRECTIONALITY_LEFT_TO_RIGHT_OVERRIDE -> return false
        }
    }
    return false
}

fun String.toLyricsWrappingUnits(): List<String> {
    if (isEmpty()) return emptyList()

    val units = mutableListOf<String>()
    val currentWord = StringBuilder()
    val characterIterator = java.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT)
    characterIterator.setText(this)

    fun flushCurrentWord() {
        if (currentWord.isNotEmpty()) {
            units += currentWord.toString()
            currentWord.clear()
        }
    }

    var start = characterIterator.first()
    var end = characterIterator.next()
    while (end != java.text.BreakIterator.DONE) {
        val grapheme = substring(start, end)
        val codePoint = grapheme.codePointAt(0)
        when {
            grapheme.all(Char::isWhitespace) -> {
                currentWord.append(grapheme)
                flushCurrentWord()
            }
            codePoint.isCjkCodePoint() -> {
                flushCurrentWord()
                units += grapheme
            }
            else -> {
                currentWord.append(grapheme)
            }
        }
        start = end
        end = characterIterator.next()
    }
    flushCurrentWord()

    return units
}

private fun Int.isCjkCodePoint(): Boolean =
    when (Character.UnicodeScript.of(this)) {
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HANGUL,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA -> true
        else -> false
    }

private val NoSpaceAfterChars: Set<Char> = setOf('(', '[', '{', '«', '‹', '“', '‘')

fun shouldAppendWordSpace(
    current: String,
    next: String,
): Boolean {
    if (current.isEmpty() || next.isEmpty()) return false
    val last = current.last()
    val first = next.first()
    if (last.isWhitespace() || first.isWhitespace()) return false
    if (!first.isLetterOrDigit()) return false
    return last !in NoSpaceAfterChars
}

/** Fix stray spaces and repeated commas without changing lyric words or other punctuation. */
fun String.normalizeLyricCommas(): String = LYRIC_COMMAS.replace(this, ",")

private val LYRIC_COMMAS = Regex("""(?<=\S)\h*,(?:\h*,)*|,(?:\h*,)+""")

fun formatLyricWordContents(lineText: String, words: List<LyricWord>): List<String> {
    val decoded = words.map { LyricsUtils.decodeHtmlEntities(it.word) }
    val line = LyricsUtils.decodeHtmlEntities(lineText).normalizeLyricCommas().trim()
    alignLyricWords(line, decoded)?.let { return it }

    val hasExplicitSpaces = decoded.any {
        it.firstOrNull()?.isWhitespace() == true || it.lastOrNull()?.isWhitespace() == true
    }
    val contents = if (hasExplicitSpaces) decoded else decoded.mapIndexed { index, word ->
        val next = decoded.getOrNull(index + 1).orEmpty()
        if (shouldAppendWordSpace(word, next)) "$word " else word
    }
    return normalizeLyricWordCommas(contents)
}

private fun Char.isLyricSeparator(): Boolean = isWhitespace() || this == ','

/** Keep the line's spelling and spacing when the timed segments describe the same text in order. */
private fun alignLyricWords(line: String, words: List<String>): List<String>? {
    val letters = line.indices.filterNot { line[it].isLyricSeparator() }
    if (letters.isEmpty()) return null
    val lineText = letters.joinToString("") { line[it].toString() }
    val timedText = words.joinToString("").filterNot { it.isLyricSeparator() }
    if (!lineText.equals(timedText, ignoreCase = true)) return null

    var textOffset = 0
    var letterOffset = 0
    return words.map { word ->
        val count = word.count { !it.isLyricSeparator() }
        if (count == 0) {
            ""
        } else {
            letterOffset += count
            val end = letters.getOrElse(letterOffset) { line.length }
            line.substring(textOffset, end).also { textOffset = end }
        }
    }
}

/** Retain one string per timing slot, even when a punctuation-only slot disappears. */
internal fun normalizeLyricWordCommas(contents: List<String>): List<String> {
    val joined = contents.joinToString("")
    val runs = LYRIC_COMMAS.findAll(joined).filter { it.value.length > 1 }.toList()
    if (runs.isEmpty()) return contents

    val removed = BooleanArray(joined.length)
    for (run in runs) {
        val firstComma = joined.indexOf(',', run.range.first)
        for (index in run.range) {
            removed[index] = index != firstComma
        }
    }
    var offset = 0
    return contents.map { content ->
        buildString {
            for (char in content) {
                if (!removed[offset]) append(char)
                offset++
            }
        }
    }
}

object LyricsUtils {

    private val LRC_PATTERN = Pattern.compile("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})\\](.*)")
    
    private val ENHANCED_WORD_PATTERN = Pattern.compile("<(\\d{2}):(\\d{2})\\.(\\d{2,3})>([^<]*)")

    private val NUMERIC_ENTITY_REGEX = Regex("&#(x)?([0-9a-fA-F]+);")
    private val TTML_ROOT_REGEX = Regex("""<(?:[A-Za-z_][\w.-]*:)?tt(?:\s|>)""", RegexOption.IGNORE_CASE)
    private const val MAX_TTML_DETECTION_CHARS = 4096

    private val LRC_TIMESTAMP = Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]""")
    private val ENHANCED_TIMESTAMP = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
    private val LRC_HEADER_TAG = Regex("""\[(?i:ar|ti|al|au|by|re|ve|length|offset|id|lr|la|#):.*]""")
    private val WEB_ADDRESS =
        Regex("""(?i)(https?://\S+|www\.\S+|\b[\w-]+\.(?:com|net|org|ru|io|info|me|cc|co|xyz)\b\S*)""")
    private val WATERMARK_WORDS =
        Regex("""(?i)\b(lyrics?|lrc|generator|made|created|synced|synchronized|by|with|from|at|on|provided|powered|visit)\b""")
    private val NOT_A_WORD = Regex("""[^\p{L}\p{Nd}]+""")

    /**
     * A line some lyrics files carry that is not part of the song: the site or tool that made the file,
     * "—-www.LRCgenerator.com—-", "Lyrics by RentAnAdviser.com", "https://…". A line counts when it holds a
     * web address and little else: at most three words once the address is taken out.
     */
    fun isWatermarkLine(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !WEB_ADDRESS.containsMatchIn(trimmed)) return false
        val rest = trimmed.replace(WEB_ADDRESS, " ").replace(WATERMARK_WORDS, " ")
            .split(NOT_A_WORD).filter { it.isNotBlank() }
        return rest.size <= 3
    }

    private val PLAIN_SECTION_TAG_LINE = Regex("""^\s*\[[^\]\r\n]{1,80}\]\s*$""")
    private val PLAIN_REPEAT_MARKER = Regex("""^\[\s*(?:x\s*\d+|\d+\s*x)\s*\]$""", RegexOption.IGNORE_CASE)
    private val EXCESS_BLANK_LINES = Regex("""\n{3,}""")

    /**
     * Removes bracketed section headers (e.g. `[Intro]`, `[Куплет]`, `[текст песни]`) from
     * plain/unsynced lyrics when [hideSectionTags] is enabled, preserving vocal repeat tags like `[x2]`.
     */
    fun formatPlainLyricsForDisplay(raw: String, hideSectionTags: Boolean): String {
        val decoded = decodeHtmlEntities(raw)
        if (!hideSectionTags || decoded.isBlank()) return decoded.trim('\n')
        return decoded.lines()
            .filterNot { line ->
                val trimmed = line.trim()
                PLAIN_SECTION_TAG_LINE.matches(trimmed) && !PLAIN_REPEAT_MARKER.matches(trimmed)
            }
            .joinToString("\n")
            .replace(EXCESS_BLANK_LINES, "\n\n")
            .trim('\n')
    }

    /**
     * Words to show as plain text: LRC timestamps and `[ar:…]`-style header tags taken out, watermark lines
     * dropped. A file whose timings do not advance ends up here, and used to show its `[00:00.00]` stamps.
     */
    fun cleanPlainLyrics(raw: String): String {
        if (raw.isBlank()) return raw
        return raw.lines()
            .filterNot { LRC_HEADER_TAG.matches(it.trim()) }
            .map { it.replace(LRC_TIMESTAMP, "").replace(ENHANCED_TIMESTAMP, "") }
            .filterNot { isWatermarkLine(it) }
            .joinToString("\n")
            .trim('\n')
    }

    /**
     * Whether parsed lines carry real timings. A provider can stamp every line with the same time (often
     * `[00:00.00]`), or nearly every line: shown as synced, such a sheet sits on its first line for the whole
     * song while saying it is synchronised (issue #66). At least half the lines have to start at a moment of
     * their own, and the stamps have to get past the first second.
     */
    fun hasRealTimings(lines: List<LyricLine>): Boolean {
        val sung = lines.filter { !it.isInstrumental && it.text.isNotBlank() }
        if (sung.size < 2) return sung.size == 1 && sung[0].startTime > 0L
        val distinctStarts = sung.map { it.startTime }.distinct()
        if (distinctStarts.size * 2 < sung.size) return false
        return sung.maxOf { it.startTime } >= 1_000L
    }

    fun decodeHtmlEntities(text: String): String {
        if (!text.contains('&')) return text
        var out = text
        if (out.contains("&apos;")) out = out.replace("&apos;", "'")
        if (out.contains("&quot;")) out = out.replace("&quot;", "\"")
        if (out.contains("&lt;")) out = out.replace("&lt;", "<")
        if (out.contains("&gt;")) out = out.replace("&gt;", ">")
        if (out.contains("&nbsp;")) out = out.replace("&nbsp;", " ")
        if (out.contains("&copy;")) out = out.replace("&copy;", "©")
        if (out.contains("&trade;")) out = out.replace("&trade;", "™")
        if (out.contains("&ndash;")) out = out.replace("&ndash;", "–")
        if (out.contains("&mdash;")) out = out.replace("&mdash;", "—")
        if (out.contains("&bull;")) out = out.replace("&bull;", "•")
        if (out.contains("&hellip;")) out = out.replace("&hellip;", "…")

        if (out.contains("&#")) {
            out = NUMERIC_ENTITY_REGEX.replace(out) { match ->
                val isHex = match.groupValues[1].isNotEmpty()
                val digits = match.groupValues[2]
                val codePoint = digits.toIntOrNull(if (isHex) 16 else 10)
                if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                    String(Character.toChars(codePoint))
                } else {
                    match.value
                }
            }
        }

        if (out.contains("&amp;")) {
            out = out.replace("&amp;", "&")
            if (out.contains("&#") || out.contains("&quot;") || out.contains("&apos;") || out.contains("&lt;") || out.contains("&gt;")) {
                return decodeHtmlEntities(out)
            }
        }

        return out
    }

    /**
     * Which line is the current one at [positionMs]: the last one that has started.
     *
     * Deliberately not "the first line whose interval contains the position". Word-synced results
     * carry each line's real start and end, so their intervals leave gaps over instrumental breaks
     * and occasionally overlap each other; containment then picked an earlier line than the one
     * actually being sung and the view jumped backwards (issue #33). Last-started is monotone in
     * [positionMs] by construction, which is the property that matters here.
     *
     * @return the line index, or -1 before the first line starts.
     */
    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int =
        lines.indexOfLast { positionMs >= it.startTime }

    /**
     * Where a click on [line] should move the playhead, or null when it should move nothing.
     *
     * ## Why this is shared, and why it can answer "nowhere"
     *
     * Both lyrics views had their own copy of this arithmetic and the two disagreed: the panel
     * subtracted [lyricsOffsetMs] and the full screen did not, so with a non-zero offset clicking the
     * line the full screen was highlighting jumped somewhere else. Same sum, one place.
     *
     * The clamp is the interesting half. It used to be `coerceIn(0, duration - 1)`, which turns two
     * different situations into a wrong answer:
     *
     *  - **A duration that is not known yet.** A track's duration is nullable in the API and the engine reports
     *    nothing until the stream opens, so `duration` is legitimately 0 for a while. `duration - 1`
     *    coerced up to 0 then made the upper bound *zero*, and every click on every line seeked to the
     *    start of the track. That is the report — "when you click on the text, playback starts from the
     *    very beginning" — reintroduced by the clamp that was meant to fix it.
     *  - **A line that starts after this track ends.** A sheet matched from a longer song carries
     *    timestamps past the end. Clamping those to `duration - 1` seeks to the final millisecond,
     *    where the decoder immediately sees EOF: the track "finishes", and the queue moves on or
     *    repeat-one starts it again from the beginning. Also the report, by a longer route.
     *
     * So an unknown duration clamps nothing, and a line past the end returns null — the caller does
     * not seek and playback simply continues, which is what was asked for.
     *
     * @param lyricsOffsetMs the offset shifting the lyrics against the audio. The position that makes
     *   [line] current is its start minus that offset.
     * @param durationMs this track's length, or 0 while it is still unknown.
     */
    fun seekTargetFor(line: LyricLine, lyricsOffsetMs: Long, durationMs: Long): Long? {
        val target = line.startTime - lyricsOffsetMs
        if (durationMs > 0L && target >= durationMs) return null
        return target.coerceAtLeast(0L)
    }

    fun insertInstrumentalBreaks(lines: List<LyricLine>): List<LyricLine> {
        if (lines.isEmpty()) return lines
        val result = mutableListOf<LyricLine>()
        if (lines.first().startTime > 5000L) {
            result.add(
                LyricLine(
                    text = "",
                    startTime = 0L,
                    endTime = lines.first().startTime,
                    isInstrumental = true,
                    durationMs = lines.first().startTime
                )
            )
        }
        for (i in lines.indices) {
            val current = lines[i]
            result.add(current)
            if (i < lines.size - 1) {
                val next = lines[i + 1]
                val gap = next.startTime - current.endTime
                if (gap >= 4000L) {
                    result.add(
                        LyricLine(
                            text = "",
                            startTime = current.endTime,
                            endTime = next.startTime,
                            isInstrumental = true,
                            durationMs = gap
                        )
                    )
                }
            }
        }
        return result
    }

    /** True when [content] is TTML (Apple Music, BetterLyrics, YouLyPlus…), not LRC or plain text. */
    fun looksLikeTtml(content: String): Boolean {
        val trimmed = content.removePrefix("\uFEFF").trimStart()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("<?xml")) return true
        return TTML_ROOT_REGEX.containsMatchIn(trimmed.take(MAX_TTML_DETECTION_CHARS))
    }

    fun parseLyricsContent(content: String, totalDurationMs: Long): List<LyricLine> {
        // TTML is XML and must be parsed as such, never through the LRC/plain-text path. Decoding
        // HTML entities first would turn valid XML entities ("R&amp;B", "&lt;3") into bare & / <,
        // make the document invalid, and let callers fall back to showing the raw <tt> markup.
        val raw = content.removePrefix("\uFEFF").trim()
        val parsed = when {
            looksLikeTtml(raw) -> {
                parseTtml(raw, totalDurationMs)
            }
            else -> {
                // Some feeds HTML-escape the whole TTML document: decode once, then retry as XML.
                val decoded = decodeHtmlEntities(raw)
                when {
                    decoded != raw && looksLikeTtml(decoded) -> {
                        parseTtml(decoded, totalDurationMs)
                    }
                    QRCParser.isQrc(raw) -> {
                        parseQrc(raw, totalDurationMs)
                    }
                    isYamlContent(raw) -> {
                        parseLyricsFile(content, totalDurationMs)
                    }
                    else -> {
                        parseLrc(content, totalDurationMs)
                    }
                }
            }
        }
        val withoutWatermarks = parsed.filterNot { isWatermarkLine(it.text) }
        if (!hasRealTimings(withoutWatermarks)) return emptyList()
        return insertInstrumentalBreaks(withoutWatermarks)
    }

    fun parseTtml(ttml: String, totalDurationMs: Long): List<LyricLine> {
        val parsedLines = TTMLParser.parseTTML(ttml)
        if (parsedLines.isEmpty()) return emptyList()
        return parsedLines.map { line ->
            val words = line.words.filter { it.text.isNotEmpty() }.map { word ->
                LyricWord(
                    text = word.text,
                    startTime = (word.startTime * 1000.0).toLong(),
                    endTime = (word.endTime * 1000.0).toLong(),
                    isBackground = word.isBackground,
                    backgroundPhrase = word.backgroundPhrase,
                )
            }
            LyricLine(
                text = line.text,
                startTime = (line.startTime * 1000.0).toLong(),
                endTime = (line.endTime * 1000.0).toLong(),
                words = words,
                translation = line.providerTranslationText,
                romanization = line.providerRomanizedText,
                singer = when (line.agent?.lowercase()?.trim()) {
                    "v1", "singer1", "1" -> LyricSinger.SINGER_1
                    "v2", "singer2", "2" -> LyricSinger.SINGER_2
                    "both", "all", "group", "v1000", "v2000", "3", "v3" -> LyricSinger.BOTH
                    else -> LyricSinger.DEFAULT
                },
                isBackground = line.isBackground,
                agent = line.agent
            )
        }
    }

    fun parseQrc(qrc: String, totalDurationMs: Long): List<LyricLine> {
        val parsedLines = QRCParser.parseQrc(qrc)
        if (parsedLines.isEmpty()) return emptyList()
        return parsedLines.map { line ->
            val words = line.words.filter { it.text.isNotEmpty() }.map { word ->
                LyricWord(
                    text = word.text,
                    startTime = (word.startTime * 1000.0).toLong(),
                    endTime = (word.endTime * 1000.0).toLong(),
                )
            }
            LyricLine(
                text = line.text,
                startTime = (line.startTime * 1000.0).toLong(),
                endTime = (line.endTime * 1000.0).toLong(),
                words = words,
                singer = when (line.agent?.lowercase()?.trim()) {
                    "v1", "singer1", "1" -> LyricSinger.SINGER_1
                    "v2", "singer2", "2" -> LyricSinger.SINGER_2
                    "both", "all", "group", "v1000", "v2000", "3", "v3" -> LyricSinger.BOTH
                    else -> LyricSinger.DEFAULT
                },
                agent = line.agent
            )
        }
    }

    fun isYamlContent(content: String?): Boolean {
        if (content.isNullOrBlank()) return false
        val trimmed = content.trim().removePrefix("---").trim()
        return trimmed.startsWith("version:") || (trimmed.startsWith("metadata:") && trimmed.contains("lines:"))
    }

    fun extractPlainLyricsFromYaml(yamlContent: String): String? {
        val trimmed = yamlContent.trim().removePrefix("---").trim()
        if (!isYamlContent(trimmed)) return null
        return try {
            val yaml = Yaml()
            val data = yaml.load<Map<String, Any>>(trimmed)
            (data["plain"] as? String)?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Determines whether [translation] is identical or near-identical to [original].
     * Filters out duplicate subtitles, identical machine translation echo lines,
     * and minor punctuation/whitespace variances (e.g. trailing periods or casing).
     */
    fun isDuplicateTranslation(original: String?, translation: String?): Boolean {
        if (original.isNullOrBlank() || translation.isNullOrBlank()) return false
        val o = original.trim()
        val t = translation.trim()
        if (o.equals(t, ignoreCase = true)) return true
        val normO = o.filter { it.isLetterOrDigit() }.lowercase()
        val normT = t.filter { it.isLetterOrDigit() }.lowercase()
        return normO.isNotEmpty() && normO == normT
    }

    private fun parseLyricsFile(yamlContent: String, totalDurationMs: Long): List<LyricLine> {
        val parsedLines = mutableListOf<LyricLine>()
        try {
            val yaml = Yaml()
            val data = yaml.load<Map<String, Any>>(yamlContent)
            val linesData = data["lines"] as? List<Map<String, Any>> ?: return emptyList()

            for (lineMap in linesData) {
                val text = lineMap["text"] as? String ?: continue
                val startMs = (lineMap["start_ms"] as? Number)?.toLong() ?: continue
                val endMs = (lineMap["end_ms"] as? Number)?.toLong() ?: totalDurationMs

                val words = mutableListOf<LyricWord>()
                val wordsData = lineMap["words"] as? List<Map<String, Any>>
                if (wordsData != null) {
                    val tempWords = wordsData.mapNotNull { wordMap ->
                        val wordText = wordMap["text"] as? String ?: return@mapNotNull null
                        val wordStartMs = (wordMap["start_ms"] as? Number)?.toLong() ?: return@mapNotNull null
                        val wordEndMs = (wordMap["end_ms"] as? Number)?.toLong()
                        ParsedYamlWord(wordText, wordStartMs, wordEndMs)
                    }
                    for (i in tempWords.indices) {
                        val word = tempWords[i]
                        val inferredEnd = word.explicitEndMs ?: tempWords.getOrNull(i + 1)?.startMs ?: endMs
                        words.add(LyricWord(word.text, word.startMs, inferredEnd.coerceAtLeast(word.startMs)))
                    }
                }
                val singer = when ((lineMap["singer"] as? String)?.lowercase() ?: (lineMap["singer"] as? Number)?.toString()) {
                    "1", "singer1", "v1" -> LyricSinger.SINGER_1
                    "2", "singer2", "v2" -> LyricSinger.SINGER_2
                    "both", "3", "v3", "group" -> LyricSinger.BOTH
                    else -> LyricSinger.DEFAULT
                }
                // A backing vocal: written as a line of its own by the lyrics editor.
                val background = lineMap["background"] == true
                parsedLines.add(
                    LyricLine(
                        text, startMs, endMs,
                        if (background) words.map { it.copy(isBackground = true) } else words,
                        singer = singer,
                        isBackground = background,
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return parsedLines
    }

    fun parseLrc(lrcContent: String, totalDurationMs: Long): List<LyricLine> {
        val lines = lrcContent.split("\n")
        val parsedLines = mutableListOf<ParsedLineTemp>()

        for (line in lines) {
            val matcher = LRC_PATTERN.matcher(line.trim())
            if (matcher.matches()) {
                val min = matcher.group(1)?.toLong() ?: 0
                val sec = matcher.group(2)?.toLong() ?: 0
                val msStr = matcher.group(3) ?: "00"
                val ms = if (msStr.length == 2) msStr.toLong() * 10 else msStr.toLong()

                val rawText = matcher.group(4)?.trim() ?: ""
                val startTime = (min * 60 * 1000) + (sec * 1000) + ms

                var singer = LyricSinger.DEFAULT
                var processedText = rawText
                val lower = rawText.trim().lowercase()
                when {
                    lower.startsWith("v1:") || lower.startsWith("[v1]") || lower.startsWith("(v1)") || lower.startsWith("[singer1]") || lower.startsWith("(singer1)") || lower.startsWith("[singer 1]") || lower.startsWith("(singer 1)") || lower.startsWith("singer 1:") || lower.startsWith("singer1:") -> {
                        singer = LyricSinger.SINGER_1
                        processedText = processedText.trim().replaceFirst(Regex("^(?i)(v1:|\\[v1\\]|\\(v1\\)|\\[singer1\\]|\\(singer1\\)|\\[singer 1\\]|\\(singer 1\\)|singer 1:|singer1:)\\s*"), "")
                    }
                    lower.startsWith("v2:") || lower.startsWith("[v2]") || lower.startsWith("(v2)") || lower.startsWith("[singer2]") || lower.startsWith("(singer2)") || lower.startsWith("[singer 2]") || lower.startsWith("(singer 2)") || lower.startsWith("singer 2:") || lower.startsWith("singer2:") -> {
                        singer = LyricSinger.SINGER_2
                        processedText = processedText.trim().replaceFirst(Regex("^(?i)(v2:|\\[v2\\]|\\(v2\\)|\\[singer2\\]|\\(singer2\\)|\\[singer 2\\]|\\(singer 2\\)|singer 2:|singer2:)\\s*"), "")
                    }
                    lower.startsWith("v3:") || lower.startsWith("[v3]") || lower.startsWith("(v3)") || lower.startsWith("[both]") || lower.startsWith("[all]") || lower.startsWith("(both)") || lower.startsWith("(all)") -> {
                        singer = LyricSinger.BOTH
                        processedText = processedText.trim().replaceFirst(Regex("^(?i)(v3:|\\[v3\\]|\\(v3\\)|\\[both\\]|\\[all\\]|\\(both\\)|\\(all\\))\\s*"), "")
                    }
                    lower.startsWith("[bg:") && lower.endsWith("]") -> {
                        singer = LyricSinger.SINGER_2
                        processedText = processedText.trim().removePrefix("[bg:").removeSuffix("]").trim()
                    }
                }
                
                val words = mutableListOf<LyricWord>()
                var cleanText = processedText
                if (processedText.contains("<")) {
                    val wordMatcher = ENHANCED_WORD_PATTERN.matcher(processedText)
                    // First pass: collect all <time>text matches
                    val patternWords = mutableListOf<LyricWord>()
                    while (wordMatcher.find()) {
                        val wMin = wordMatcher.group(1)?.toLong() ?: 0
                        val wSec = wordMatcher.group(2)?.toLong() ?: 0
                        val wMsStr = wordMatcher.group(3) ?: "00"
                        val wMs = if (wMsStr.length == 2) wMsStr.toLong() * 10 else wMsStr.toLong()
                        val wText = wordMatcher.group(4) ?: ""
                        val wTime = (wMin * 60 * 1000) + (wSec * 1000) + wMs
                        patternWords.add(LyricWord(wText, wTime, 0L))
                    }
                    if (patternWords.isNotEmpty()) {
                        val extractedWords = mutableListOf<LyricWord>()
                        // Recover any text that appears before the first <time> tag.
                        // In the A2-extension LRC format used by sources like SimpMusic /
                        // Musixmatch richSyncLyrics, the first syllable of a line is written
                        // directly after the closing ] without its own timestamp prefix:
                        //   [00:10.12]P<00:10.20>aris is <00:10.80>burning
                        // Without this recovery, "P" is silently dropped.
                        val firstTagIndex = processedText.indexOf('<')
                        if (firstTagIndex > 0) {
                            val leadingText = processedText.substring(0, firstTagIndex)
                            if (leadingText.isNotEmpty()) {
                                extractedWords.add(LyricWord(leadingText, startTime, 0L))
                            }
                        }
                        extractedWords.addAll(patternWords)
                        cleanText = extractedWords.joinToString("") { it.text }.trim()
                        for (i in extractedWords.indices) {
                            val current = extractedWords[i]
                            val nextTime = if (i < extractedWords.size - 1) extractedWords[i + 1].startTime else 0L
                            words.add(current.copy(endTime = nextTime))
                        }
                    }
                }

                if (cleanText.isNotEmpty()) {
                    parsedLines.add(ParsedLineTemp(cleanText, startTime, words, singer))
                }
            }
        }

        if (parsedLines.isEmpty()) return emptyList()

        return parsedLines.mapIndexed { index, current ->
            val nextTime = if (index < parsedLines.size - 1) {
                parsedLines[index + 1].startTime
            } else {
                totalDurationMs
            }
            
            val updatedWords = current.words.map { word ->
                if (word.endTime == 0L) word.copy(endTime = nextTime) else word
            }
            
            LyricLine(current.text, current.startTime, nextTime, updatedWords, singer = current.singer)
        }
    }

    data class ParsedLrcLibLyrics(
        val lines: List<LyricLine>,
        val plain: String?,
        val rawContent: String?,
    )

    /** Keeps word timings only when they cover the text in order and within the line's time range. */
    internal fun validateLrcLibWordTimings(lines: List<LyricLine>): List<LyricLine> = lines.map { line ->
        val words = line.words
        if (words.isEmpty()) return@map line

        val usable = words.count { it.text.isNotBlank() } >= 2 &&
            words.joinToString("") { it.text }.trim() == line.text.trim() &&
            words.all { it.startTime >= line.startTime && it.endTime > it.startTime && it.endTime <= line.endTime } &&
            words.zipWithNext().all { (word, next) -> word.endTime <= next.startTime }
        if (usable) line else line.copy(words = emptyList())
    }

    internal fun parseLrcLibPayload(response: LrcLibResponse, totalDurationMs: Long): ParsedLrcLibLyrics =
        parseLrcLibPayload(
            syncedLyrics = response.syncedLyrics,
            lyricsfile = response.lyricsfile,
            plainLyrics = response.plainLyrics,
            totalDurationMs = totalDurationMs,
            hasWordSync = response.hasWordSync,
        )

    /** LRCLIB returns Lyricsfile alongside its legacy LRC. Prefer validated word timings when present. */
    fun parseLrcLibPayload(
        syncedLyrics: String?,
        lyricsfile: String?,
        plainLyrics: String?,
        totalDurationMs: Long,
        hasWordSync: Boolean? = null,
    ): ParsedLrcLibLyrics {
        val syncedRaw = syncedLyrics?.takeIf { it.isNotBlank() }
        val syncedLines = syncedRaw?.let { validateLrcLibWordTimings(parseLyricsContent(it, totalDurationMs)) }.orEmpty()
        val yamlRaw = lyricsfile?.takeIf { it.isNotBlank() }
        val plain = plainLyrics?.takeIf { it.isNotBlank() }
            ?: yamlRaw?.let { extractPlainLyricsFromYaml(it) }
        val yamlLines = yamlRaw?.takeIf { hasWordSync != false || syncedLines.isEmpty() }
            ?.let { validateLrcLibWordTimings(parseLyricsContent(it, totalDurationMs)) }.orEmpty()

        return when {
            yamlLines.any { it.words.isNotEmpty() } -> ParsedLrcLibLyrics(yamlLines, plain, yamlRaw)
            syncedLines.isNotEmpty() -> ParsedLrcLibLyrics(syncedLines, plain, syncedRaw)
            yamlLines.isNotEmpty() -> ParsedLrcLibLyrics(yamlLines, plain, yamlRaw)
            else -> ParsedLrcLibLyrics(emptyList(), plain, plain ?: syncedRaw)
        }
    }

    private data class ParsedYamlWord(
        val text: String,
        val startMs: Long,
        val explicitEndMs: Long?,
    )

    private data class ParsedLineTemp(
        val text: String,
        val startTime: Long,
        val words: List<LyricWord> = emptyList(),
        val singer: LyricSinger = LyricSinger.DEFAULT
    )

    /**
     * Filters synced [lines] against an active [com.alananasss.kittytune.audio.TrackTrim],
     * dropping lines/words inside cut segments and tightening straddling boundaries so
     * playback jumps cleanly to the next kept lyric line.
     */
    fun filterLyricsForTrim(
        lines: List<LyricLine>,
        trim: com.alananasss.kittytune.audio.TrackTrim,
        fallbackDurationMs: Long = 0L,
    ): List<LyricLine> {
        if (lines.isEmpty()) return lines
        if (trim.segments.isEmpty() && trim.mode == com.alananasss.kittytune.audio.TrimMode.CUT) {
            return lines
        }
        val maxLineEnd = lines.maxOf { maxOf(it.endTime, it.startTime + it.durationMs.coerceAtLeast(0L)) }
        val maxTrimEnd = trim.segments.maxOfOrNull { it.endMs } ?: 0L
        val maxEndMs = maxOf(fallbackDurationMs, maxLineEnd, maxTrimEnd) + 60_000L
        val keptIntervals = trim.keptIntervals(maxEndMs)
        if (keptIntervals.isEmpty()) return emptyList()
        if (keptIntervals.size == 1 && keptIntervals[0].first == 0L && keptIntervals[0].second >= maxEndMs) {
            return lines
        }

        fun overlapMs(startMs: Long, endMs: Long, interval: Pair<Long, Long>): Long =
            (minOf(endMs, interval.second) - maxOf(startMs, interval.first)).coerceAtLeast(0L)

        fun totalOverlapMs(startMs: Long, endMs: Long): Long =
            keptIntervals.sumOf { overlapMs(startMs, endMs, it) }

        val filtered = ArrayList<LyricLine>(lines.size)
        for (i in lines.indices) {
            val line = lines[i]
            val lineStart = line.startTime
            val nextStart = lines.getOrNull(i + 1)?.startTime ?: maxEndMs
            val lineEnd = when {
                line.endTime > lineStart -> line.endTime
                line.durationMs > 0L -> lineStart + line.durationMs
                line.words.isNotEmpty() -> maxOf(line.words.last().endTime, line.words.last().startTime + 250L)
                else -> minOf(nextStart, lineStart + 5_000L).coerceAtLeast(lineStart + 1L)
            }
            val span = (lineEnd - lineStart).coerceAtLeast(1L)

            if (keptIntervals.any { (ks, ke) -> lineStart >= ks && lineEnd <= ke }) {
                filtered += line
                continue
            }

            if (line.words.isNotEmpty()) {
                val keptWords = mutableListOf<LyricWord>()
                var changed = false
                for (word in line.words) {
                    val wStart = word.startTime
                    val wEnd = maxOf(word.endTime, wStart + 1L)
                    val wSpan = (wEnd - wStart).coerceAtLeast(1L)
                    val total = totalOverlapMs(wStart, wEnd)
                    if (total <= 0L) {
                        changed = true
                        continue
                    }
                    val passesThreshold = wSpan <= 1L || total * 2 >= wSpan || total >= 200L
                    if (!passesThreshold) {
                        changed = true
                        continue
                    }
                    val best = keptIntervals.maxByOrNull { overlapMs(wStart, wEnd, it) } ?: continue
                    val clampedStart = maxOf(word.startTime, best.first)
                    val clampedEnd = if (word.endTime > word.startTime) {
                        minOf(word.endTime, best.second).coerceAtLeast(clampedStart)
                    } else {
                        word.endTime
                    }
                    if (clampedStart != word.startTime || clampedEnd != word.endTime) {
                        changed = true
                    }
                    keptWords += word.copy(startTime = clampedStart, endTime = clampedEnd)
                }
                if (keptWords.isEmpty()) continue
                if (!changed) {
                    filtered += line
                    continue
                }
                val firstCleaned = keptWords.first().let { it.copy(text = it.text.trimStart()) }
                val lastIdx = keptWords.lastIndex
                keptWords[0] = firstCleaned
                keptWords[lastIdx] = keptWords[lastIdx].let { it.copy(text = it.text.trimEnd()) }
                val newText = keptWords.joinToString("") { it.text }.trim()
                if (newText.isBlank()) continue
                val newStart = keptWords.first().startTime
                val newEnd = keptWords.maxOf { maxOf(it.endTime, it.startTime) }
                val newDuration = if (line.durationMs > 0L && newEnd >= newStart) newEnd - newStart else line.durationMs
                filtered += line.copy(
                    text = newText,
                    startTime = newStart,
                    endTime = newEnd,
                    words = keptWords,
                    durationMs = newDuration,
                )
            } else {
                val best = keptIntervals.maxByOrNull { overlapMs(lineStart, lineEnd, it) } ?: continue
                val bestOverlap = overlapMs(lineStart, lineEnd, best)
                if (bestOverlap <= 0L) continue
                val passesThreshold = span <= 1L || bestOverlap * 2 >= span || bestOverlap >= 450L
                if (!passesThreshold) continue
                val newStart = maxOf(lineStart, best.first)
                val newEnd = if (line.endTime > line.startTime) {
                    minOf(line.endTime, best.second).coerceAtLeast(newStart)
                } else {
                    line.endTime
                }
                val newDuration = if (line.durationMs > 0L && newEnd > newStart) newEnd - newStart else line.durationMs
                filtered += if (newStart == lineStart && newEnd == line.endTime) {
                    line
                } else {
                    line.copy(startTime = newStart, endTime = newEnd, durationMs = newDuration)
                }
            }
        }
        return filtered
    }

    fun extractLocalLyrics(filePath: String): String? {
        return try {
            val file = File(filePath)
            if (!file.exists()) return null

            val mp3file = Mp3File(filePath)
            if (mp3file.hasId3v2Tag()) {
                val tag = mp3file.id3v2Tag
                tag.lyrics
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
