package com.alananasss.kittytune.data

import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/** APPIMAGE alone may belong to a parent program, not the current KittyTune executable. */
internal fun isMountedKittyTune(appDir: String?, executable: File?): Boolean {
    if (appDir.isNullOrBlank() || executable == null) return false
    return runCatching {
        val mount = File(appDir)
        mount.isAbsolute && File(mount, "opt/kitty-tune/KittyTune").canonicalFile == executable.canonicalFile
    }.getOrDefault(false)
}

internal fun runningAppImage(image: String?, appDir: String?, executable: File?): File? {
    if (image.isNullOrBlank() || !isMountedKittyTune(appDir, executable)) return null
    return runCatching { File(image).takeIf { it.isAbsolute }?.canonicalFile?.takeIf { it.isFile } }.getOrNull()
}

/** Stage alongside the target (potentially on another filesystem than the download).
 * No destructive delete/copy fallback when atomic replacement isn't supported. */
internal fun replacePortableImage(original: File, downloaded: File, expectedSize: Long) {
    val target = original.toPath()
    require(original.isFile && original.canWrite() && original.canExecute())
    require(expectedSize > 0 && downloaded.length() == expectedSize)
    require(!Files.isSameFile(target, downloaded.toPath()))
    val permissions = Files.getPosixFilePermissions(target)
    val staged = Files.createTempFile(target.parent, ".kittytune-", ".AppImage")
    try {
        Files.copy(downloaded.toPath(), staged, StandardCopyOption.REPLACE_EXISTING)
        check(Files.size(staged) == expectedSize)
        FileChannel.open(staged, StandardOpenOption.WRITE).use { it.force(true) }
        Files.setPosixFilePermissions(staged, permissions)
        Files.move(staged, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(staged)
    }
}
