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

    private var trackSource: String? = null

    private fun likeHeader(): LikeHeader? {
        if (!expect("{\\\"trackId\\\":")) return null
        val trackId = number() ?: return null
        if (!expect(",\\\"liked\\\":")) return null
        val liked = if (expect("true")) true else if (expect("false")) false else return null
        if (!expect(",\\\"atMs\\\":")) return null
        val atMs = number() ?: return null
        val hasTrack = expect(",\\\"track\\\":{")
        trackSource = null
        if (hasTrack && !skipInnerObject()) return null
        val source = if (expect(",\\\"source\\\":\\\"")) innerAsciiString() ?: return null else null
        if (!expect("}")) return null
        return LikeHeader(trackId, liked, atMs, hasTrack, source = source ?: trackSource)
    }

    private fun skipInnerObject(): Boolean {
        var depth = 1
        var wantKey = true
        while (depth > 0) {
            val c = nextPayloadByte()
            if (c < 0) return false
            when (c) {
                '"'.code -> {
                    val atTrackKey = depth == 1 && wantKey
                    val isSourceKey = if (atTrackKey) matchInnerStringSource() else { if (!skipInnerString()) return false; false }
                    if (atTrackKey) wantKey = false
                    if (isSourceKey) {
                        val colon = nextPayloadByte()
                        if (colon != ':'.code) return false
                        val open = nextPayloadByte()
                        if (open == '"'.code) {
                            trackSource = readInnerAsciiString() ?: return false
                        } else if (open == '{'.code) {
                            depth++
                        } else if (open < 0) return false
                    }
                }
                '{'.code, '['.code -> {
                    depth++
                    if (depth == 1) wantKey = false
                }
                '}'.code, ']'.code -> {
                    depth--
                }
                ','.code -> if (depth == 1) wantKey = true
                ':'.code -> if (depth == 1) wantKey = false
            }
        }
        return true
    }

    private fun skipInnerString(): Boolean {
        while (true) {
            val c = nextPayloadByte()
            if (c < 0) return false
            if (c == '\\'.code) {
                if (nextPayloadByte() < 0) return false
            } else if (c == '"'.code) {
                return true
            }
        }
    }

    private fun matchInnerStringSource(): Boolean {
        val target = "source"
        var index = 0
        var matched = true
        while (true) {
            val c = nextPayloadByte()
            if (c < 0) return false
            if (c == '\\'.code) {
                if (nextPayloadByte() < 0) return false
                matched = false
            } else if (c == '"'.code) {
                return matched && index == target.length
            } else {
                if (index >= target.length || c != target[index].code) matched = false
                index++
            }
        }
    }

    private fun readInnerAsciiString(): String? {
        val out = StringBuilder(16)
        while (true) {
            val c = nextPayloadByte()
            if (c < 0 || c == '\\'.code || c !in 0x20..0x7E) return null
            if (c == '"'.code) return out.toString()
            out.append(c.toChar())
        }
    }

    private fun nextPayloadByte(): Int {
        if (at >= end - 2) return -1
        val b = bytes[at++].toInt() and 0xFF
        if (b != '\\'.code) return b
        if (at >= end - 2) return -1
        val escaped = bytes[at++].toInt() and 0xFF
        return when (escaped) {
            '"'.code, '\\'.code, '/'.code -> escaped
            'b'.code -> '\b'.code
            'f'.code -> '\u000C'.code
            'n'.code -> '\n'.code
            'r'.code -> '\r'.code
            't'.code -> '\t'.code
            'u'.code -> {
                if (at + 4 > end - 2) return -1
                var code = 0
                repeat(4) {
                    val hex = hexDigit(bytes[at++].toInt() and 0xFF)
                    if (hex < 0) return -1
                    code = (code shl 4) or hex
                }
                if (code < 0x80) code else 0x80
            }
            else -> -1
        }
    }

    private fun hexDigit(b: Int): Int = when (b) {
        in '0'.code..'9'.code -> b - '0'.code
        in 'a'.code..'f'.code -> b - 'a'.code + 10
        in 'A'.code..'F'.code -> b - 'A'.code + 10
        else -> -1
    }

    private fun innerAsciiString(): String? {
        val start = at
        while (at < end - 2) {
            val b = bytes[at]
            if (b == '\\'.code.toByte()) {
                if (at + 1 >= end - 2 || bytes[at + 1] != '"'.code.toByte()) return null
                val result = String(bytes, start, at - start, Charsets.US_ASCII)
                at += 2
                return result
            }
            if (b !in 0x20..0x7E) return null
            at++
        }
        return null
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
internal data class LikeHeader(
    val trackId: Long,
    val liked: Boolean,
    val atMs: Long,
    val hasTrack: Boolean,
    val seq: Long = 0,
    val source: String? = null,
)
