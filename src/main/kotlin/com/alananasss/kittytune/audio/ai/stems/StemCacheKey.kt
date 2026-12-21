package com.alananasss.kittytune.audio.ai.stems

import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.HexFormat

/** A renderer pins this key when it opens the source. Never stat a file from a PCM callback. */
internal data class StemCacheKey(val trackId: Long, val localRevision: String? = null) {
    val directoryName: String get() = localRevision?.let { "$trackId-local-$it" } ?: trackId.toString()

    companion object {
        fun forSource(trackId: Long?, source: String, local: Boolean): StemCacheKey? {
            trackId ?: return null
            if (!local) return StemCacheKey(trackId)
            return runCatching {
                val path = (if (source.startsWith("file:", ignoreCase = true)) File(URI(source)) else File(source))
                    .toPath().toRealPath()
                val attributes = Files.readAttributes(path, BasicFileAttributes::class.java)
                if (!attributes.isRegularFile) return null
                val fingerprint = listOf(path.toString(), attributes.size().toString(),
                    attributes.lastModifiedTime().toString(), attributes.fileKey()?.toString().orEmpty()).joinToString("\u0000")
                val hash = MessageDigest.getInstance("SHA-256").digest(fingerprint.toByteArray(Charsets.UTF_8))
                StemCacheKey(trackId, HexFormat.of().formatHex(hash))
            }.getOrNull()
        }
    }
}
