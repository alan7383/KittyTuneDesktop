package com.alananasss.kittytune.data.lyrics.clients

import com.alananasss.kittytune.core.BundledResources

/**
 * Lightweight Traditional-to-Simplified Chinese converter built on the `TSPhrases` and
 * `TSCharacters` tables (`i18n/zh-ts.tsv`), replacing `opencc4j` (which pulled in a 5.4 MB
 * segmentation dictionary and >1 MB of unused dictionaries).
 */
internal object ChineseScript {
    private const val RESOURCE_PATH = "i18n/zh-ts.tsv"

    private class Tables(
        val chars: Map<Char, String>,
        val phrases: Map<String, String>,
        val phraseHeads: Set<Char>,
        val maxPhraseLen: Int,
    )

    private val tables: Tables by lazy { loadTables() }

    private fun loadTables(): Tables {
        val chars = HashMap<Char, String>(4500)
        val phrases = HashMap<String, String>(512)
        val phraseHeads = HashSet<Char>(512)
        var maxLen = 0
        val stream = BundledResources.openStream(RESOURCE_PATH)
        if (stream != null) {
            stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (raw in lines) {
                    if (raw.isEmpty()) continue
                    val firstTab = raw.indexOf('\t')
                    if (firstTab <= 0) continue
                    val secondTab = raw.indexOf('\t', firstTab + 1)
                    if (secondTab <= firstTab + 1) continue
                    val kind = raw[0]
                    val key = raw.substring(firstTab + 1, secondTab)
                    val value = raw.substring(secondTab + 1)
                    if (kind == 'C' && key.length == 1) {
                        chars[key[0]] = value
                    } else if (key.isNotEmpty()) {
                        phrases[key] = value
                        phraseHeads.add(key[0])
                        if (key.length > maxLen) maxLen = key.length
                    }
                }
            }
        }
        return Tables(chars, phrases, phraseHeads, maxLen)
    }

    fun toSimple(text: String): String {
        if (text.isEmpty()) return text
        val t = tables
        if (t.chars.isEmpty() && t.phrases.isEmpty()) return text

        var out: StringBuilder? = null
        var i = 0
        val len = text.length
        while (i < len) {
            val ch = text[i]
            var matchedLen = 0
            var matchedVal: String? = null
            if (ch in t.phraseHeads && t.maxPhraseLen >= 2) {
                val maxEnd = minOf(t.maxPhraseLen, len - i)
                for (l in maxEnd downTo 2) {
                    val sub = text.substring(i, i + l)
                    val mapped = t.phrases[sub]
                    if (mapped != null) {
                        matchedLen = l
                        matchedVal = mapped
                        break
                    }
                }
            }
            if (matchedVal != null) {
                if (out == null) out = StringBuilder(len).append(text, 0, i)
                out.append(matchedVal)
                i += matchedLen
                continue
            }
            val single = t.chars[ch]
            if (single != null) {
                if (out == null) out = StringBuilder(len).append(text, 0, i)
                out.append(single)
            } else {
                out?.append(ch)
            }
            i++
        }
        return out?.toString() ?: text
    }
}
