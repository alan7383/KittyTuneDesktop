package com.alananasss.kittytune.ui.profile

import com.alananasss.kittytune.core.Strings
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * When something came out, written as a date: "9 September", and "9 September 2025" once it is from another year
 * (round 2 of the tester's list, item 7).
 *
 * "Out 6 days ago" is fine for last week and hopeless for an artist who has been quiet for years: "out 3 years
 * ago" says nothing about when. The year is left off while it is this year, since then it only adds length.
 */
internal object ReleaseDate {

    /** The release date for display in the app's language, or "" when [raw] is not a date. */
    fun text(raw: String?, today: LocalDate = LocalDate.now(), locale: Locale = Strings.locale()): String {
        val date = parse(raw) ?: return ""
        return format(date, today, locale)
    }

    /** The date with its month shortened and its year always: "9 сент. 2025". For a pill, where the long one is too wide. */
    fun shortText(raw: String?, locale: Locale = Strings.locale()): String {
        val date = parse(raw) ?: return ""
        val pattern = SHORT_PATTERNS[locale.language] ?: DEFAULT_SHORT_PATTERN
        return DateTimeFormatter.ofPattern(pattern, locale).format(date)
    }

    /** Release year string (e.g. "2024"), handling full ISO timestamps as well as bare years like "2024" or "2024-05". */
    fun year(raw: String?): String? {
        parse(raw)?.year?.let { return it.toString() }
        val text = raw?.trim().orEmpty()
        return Regex("""^(19|20)\d{2}\b""").find(text)?.value
    }

    /** Short month with day and year: "15 сент. 2025", "Sep 15, 2025". */
    internal fun shortFormat(date: LocalDate, locale: Locale = Strings.locale()): String {
        val pattern = SHORT_PATTERNS[locale.language] ?: DEFAULT_SHORT_PATTERN
        return DateTimeFormatter.ofPattern(pattern, locale).format(date)
    }

    internal fun format(date: LocalDate, today: LocalDate, locale: Locale): String {
        val patterns = PATTERNS[locale.language] ?: DEFAULT_PATTERNS
        val pattern = if (date.year == today.year) patterns.first else patterns.second
        return DateTimeFormatter.ofPattern(pattern, locale).format(date)
    }

    /** "2026-01-31…" read in place: thousands of releases are dated again each time the home shelf is ordered. */
    private fun isoDate(text: String): LocalDate? {
        if (text.length < 10 || text[4] != '-' || text[7] != '-') return null
        fun digits(from: Int, to: Int): Int {
            var value = 0
            for (i in from until to) { val c = text[i]; if (c !in '0'..'9') return -1; value = value * 10 + (c - '0') }
            return value
        }
        val year = digits(0, 4); val month = digits(5, 7); val day = digits(8, 10)
        if (year < 0 || month !in 1..12 || day !in 1..java.time.YearMonth.of(year, month).lengthOfMonth()) return null
        return LocalDate.of(year, month, day)
    }

    internal fun parse(raw: String?): LocalDate? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        isoDate(text)?.let { return it }
        // A bare date, which is what catalogues give.
        runCatching { return LocalDate.parse(text.take(10)) }
        val date = TIMESTAMP_FORMATS.firstNotNullOfOrNull { pattern ->
            runCatching { SimpleDateFormat(pattern, Locale.US).parse(text) }.getOrNull()
        } ?: return null
        return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate()
    }

    /** Month and day, and with the year: the order and the punctuation each language writes them in. */
    private val PATTERNS = mapOf(
        "ru" to ("d MMMM" to "d MMMM yyyy"),
        "en" to ("MMMM d" to "MMMM d, yyyy"),
        "de" to ("d. MMMM" to "d. MMMM yyyy"),
        "fr" to ("d MMMM" to "d MMMM yyyy"),
        "hu" to ("MMMM d." to "yyyy. MMMM d."),
        "vi" to ("d MMMM" to "d MMMM, yyyy"),
    )
    private val DEFAULT_PATTERNS = "d MMMM" to "d MMMM yyyy"

    private val SHORT_PATTERNS = mapOf(
        "ru" to "d MMM yyyy",
        "en" to "MMM d, yyyy",
        "de" to "d. MMM yyyy",
        "fr" to "d MMM yyyy",
        "hu" to "yyyy. MMM d.",
        "vi" to "d MMM, yyyy",
    )
    private const val DEFAULT_SHORT_PATTERN = "d MMM yyyy"

    private val TIMESTAMP_FORMATS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy/MM/dd HH:mm:ss Z",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
    )
}
