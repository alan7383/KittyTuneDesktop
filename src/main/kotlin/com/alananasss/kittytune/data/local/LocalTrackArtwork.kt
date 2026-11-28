package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.core.AppDirs
import com.mpatric.mp3agic.Mp3File
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal fun LocalTrack.savedArtworkUri(): String? {
    val cover = localArtworkPath.takeIf { it.isNotBlank() }?.let(::File) ?: return null
    if (!cover.hasArtwork()) restoreLegacyArtwork(cover)
    return cover.takeIf { it.hasArtwork() }?.toPath()?.toUri()?.toString()
}

private fun File.hasArtwork(): Boolean = isFile && length() > 0L

private fun LocalTrack.restoreLegacyArtwork(cover: File) {
    // Older downloads put this file in the image cache. Its MP3 tag can repair a missing copy.
    val legacyFile = File(AppDirs.imageCacheDir, "art_$id.jpg")
    if (cover.absoluteFile != legacyFile.absoluteFile) return
    val audio = File(localAudioPath)
    if (!audio.isFile || !audio.extension.equals("mp3", ignoreCase = true)) return

    runCatching {
        val artwork = Mp3File(audio, 4096, false).id3v2Tag?.albumImage
        if (artwork == null || artwork.isEmpty()) return
        val temp = File.createTempFile("art-", ".tmp", legacyFile.parentFile)
        try {
            temp.writeBytes(artwork)
            Files.move(temp.toPath(), cover.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }
}
