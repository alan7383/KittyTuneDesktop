package com.alananasss.kittytune.ui.player.lyrics.accompanist

import java.lang.Character.UnicodeBlock.*

internal fun Char.isArabic() = when (of(this)) {
    ARABIC, ARABIC_SUPPLEMENT, ARABIC_EXTENDED_A, ARABIC_EXTENDED_B,
    ARABIC_PRESENTATION_FORMS_A, ARABIC_PRESENTATION_FORMS_B -> true
    else -> false
}

internal fun Char.isDevanagari() = of(this) == DEVANAGARI || of(this) == DEVANAGARI_EXTENDED

internal fun String.isRtl() = any { it.isArabic() }

internal fun String.isPureCjk(): Boolean {
    var found = false
    for (char in this) {
        when (of(char)) {
            CJK_UNIFIED_IDEOGRAPHS, CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A,
            CJK_COMPATIBILITY_IDEOGRAPHS, CJK_SYMBOLS_AND_PUNCTUATION,
            HIRAGANA, KATAKANA, HANGUL_SYLLABLES, HANGUL_JAMO, HANGUL_COMPATIBILITY_JAMO -> found = true
            else -> if (char !in " ,\n\r") return false
        }
    }
    return found
}

private val punctuation = setOf(
    CharCategory.DASH_PUNCTUATION, CharCategory.START_PUNCTUATION,
    CharCategory.END_PUNCTUATION, CharCategory.OTHER_PUNCTUATION,
    CharCategory.CONNECTOR_PUNCTUATION, CharCategory.INITIAL_QUOTE_PUNCTUATION,
    CharCategory.FINAL_QUOTE_PUNCTUATION
)

internal fun String.isPunctuation() = isNotEmpty() && all {
    it.isWhitespace() || it == '～' || it.category in punctuation
}
