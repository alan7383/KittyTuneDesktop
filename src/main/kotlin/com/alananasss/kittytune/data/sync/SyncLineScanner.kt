package com.alananasss.kittytune.data.sync

/**
 * Reads the identity of a sync event straight from its line, without decoding it.
 *
 * The log is scanned at every start only to know what it holds. Decoding it for that turned 9 MB of text into
 * some 280 MB of short-lived strings (the line, the event, its payload, the track inside the payload), and the
 * heap grew to make room for them. Our own writer always lays a line out the same way, so the few fields needed
 * are read in place.
 *
 * Anything that is not exactly that layout (another writer, an escape in a name, a damaged line) makes [scan]
 * return false, and the caller decodes the line as before: this is a shortcut, never a judgement.
 */
internal class SyncLineScanner {
    var deviceId = ""; private set
    var kind = ""; private set
    var seq = 0L; private set

    /** Set for a [SyncKinds.LIKE] whose payload was readable too. */
    var like: LikeHeader? = null; private set

    private var bytes = ByteArray(0)
    private var at = 0
    private var end = 0

    fun scan(line: ByteArray, length: Int): Boolean {
        bytes = line; at = 0; end = length; like = null
        try {
            if (!expect("{\"deviceId\":\"")) return false
            deviceId = name(deviceId) ?: return false
            if (!expect(",\"seq\":")) return false
            seq = number() ?: return false
            if (!expect(",\"timestampMs\":")) return false
            number() ?: return false
            if (!expect(",\"kind\":\"")) return false
            kind = name(kind) ?: return false
            if (!expect(",\"payload\":\"")) return false
            if (seq <= 0 || deviceId.isBlank() || kind.isBlank()) return false
            // The payload runs to the line's closing quote and brace, with every quote inside it escaped.
            val payload = at
            if (end - payload < 4 || bytes[payload] != '{'.code.toByte()) return false
            while (at < end) {
                val b = bytes[at]
                if (b == '\\'.code.toByte()) { at += 2; continue }
                if (b == '"'.code.toByte()) break
                if (b in 0..0x1F) return false
                at++
            }
            if (at != end - 2 || bytes[end - 1] != '}'.code.toByte()) return false
            if (kind == SyncKinds.LIKE) { at = payload; like = likeHeader() }
            return true
        } finally {
            bytes = EMPTY // the caller reuses its buffer; do not keep a large one alive
        }
    }

    private fun likeHeader(): LikeHeader? {
        if (!expect("{\\\"trackId\\\":")) return null
        val trackId = number() ?: return null
        if (!expect(",\\\"liked\\\":")) return null
        val liked = if (expect("true")) true else if (expect("false")) false else return null
        if (!expect(",\\\"atMs\\\":")) return null
        val atMs = number() ?: return null
        val hasTrack = expect(",\\\"track\\\":{")
        if (!hasTrack && !expect("}")) return null
        return LikeHeader(trackId, liked, atMs, hasTrack)
    }

    private fun expect(text: String): Boolean {
        if (at + text.length > end) return false
        for (i in text.indices) if (bytes[at + i] != text[i].code.toByte()) return false
        at += text.length
        return true
    }

    private fun number(): Long? {
        val negative = at < end && bytes[at] == '-'.code.toByte()
        if (negative) at++
        val start = at
        var value = 0L
        while (at < end && bytes[at] in '0'.code.toByte()..'9'.code.toByte()) {
            if (at - start >= 18) return null
            value = value * 10 + (bytes[at++] - '0'.code.toByte())
        }
        return if (at == start) null else if (negative) -value else value
    }

    /** A plain string up to its closing quote. [previous] is returned when it is the same, which it mostly is. */
    private fun name(previous: String): String? {
        val start = at
        while (at < end && bytes[at] != '"'.code.toByte()) {
            if (bytes[at] !in 0x20..0x7E || bytes[at] == '\\'.code.toByte()) return null
            at++
        }
        if (at >= end) return null
        val length = at - start
        at++
        if (length == previous.length && previous.indices.all { bytes[start + it] == previous[it].code.toByte() }) return previous
        return String(bytes, start, length, Charsets.US_ASCII)
    }

    private companion object { val EMPTY = ByteArray(0) }
}

/** What a like event decides, without the track it carries. */
internal data class LikeHeader(val trackId: Long, val liked: Boolean, val atMs: Long, val hasTrack: Boolean, val source: String? = null)
