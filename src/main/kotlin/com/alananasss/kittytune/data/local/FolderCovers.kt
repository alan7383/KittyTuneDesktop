package com.alananasss.kittytune.data.local

import com.alananasss.kittytune.core.AppDirs
import com.alananasss.kittytune.core.image.SkiaImages
import org.jetbrains.skia.Image
import java.io.File

/**
 * Custom cover images for library folders, copied into app storage so removing or moving the
 * picked file never leaves a broken tile. Each write gets a timestamped filename so Compose/Coil
 * immediately reloads the new image across the library, sidebar, rail, and menus.
 */
object FolderCovers {

    private const val MAX_BYTES = 10L * 1024 * 1024

    private fun coversDir(): File = File(AppDirs.dataDir, "folder_covers")

    /** Decodes [source] for the crop dialog when it is a valid image within [MAX_BYTES]. */
    fun decodeForCrop(source: File): Image? {
        if (!source.isFile || source.length() == 0L || source.length() > MAX_BYTES) return null
        return runCatching { SkiaImages.decode(source) }.getOrNull()
    }

    /**
     * Copies [source] as the custom cover of folder [folderId] after verifying it is a decodable
     * image within [MAX_BYTES]. Returns the saved path, or null without overwriting any existing
     * cover when validation or copying fails.
     */
    fun import(folderId: Long, source: File, baseDir: File = coversDir()): String? {
        if (!source.isFile || source.length() == 0L || source.length() > MAX_BYTES) return null
        if (!decodes(source)) return null

        val extension = source.extension.lowercase().takeIf { it.isNotBlank() && it.length <= 5 } ?: "png"
        val target = File(baseDir, "folder_${folderId}_${System.currentTimeMillis()}.$extension")
        return writeAtomically(folderId, target, baseDir) { staged ->
            source.copyTo(staged, overwrite = true)
        }
    }

    /**
     * Encodes a cropped [image] as JPEG and stores it as the custom cover of folder [folderId],
     * replacing any existing cover atomically.
     */
    fun saveImage(folderId: Long, image: Image, baseDir: File = coversDir()): String? {
        if (image.width <= 0 || image.height <= 0) return null
        val encoded = runCatching {
            SkiaImages.encode(
                image = image,
                format = SkiaImages.Format.JPEG,
                quality = 92,
                jpegBackground = 0xFF000000.toInt(),
            )
        }.getOrNull() ?: return null
        if (encoded.isEmpty() || encoded.size > MAX_BYTES) return null

        val target = File(baseDir, "folder_${folderId}_${System.currentTimeMillis()}.jpg")
        return writeAtomically(folderId, target, baseDir) { staged ->
            staged.writeBytes(encoded)
        }
    }

    private fun writeAtomically(folderId: Long, target: File, baseDir: File, write: (File) -> Unit): String? {
        val staged = File(baseDir, ".staging_${target.name}")
        return runCatching {
            baseDir.mkdirs()
            write(staged)
            if (!staged.renameTo(target)) {
                staged.copyTo(target, overwrite = true)
                staged.delete()
            }
            clear(folderId, baseDir, keep = target)
            target.absolutePath
        }.onFailure {
            runCatching { staged.delete() }
        }.getOrNull()
    }

    /** Deletes any stored custom cover files for folder [folderId], optionally keeping [keep]. */
    fun clear(folderId: Long, baseDir: File = coversDir(), keep: File? = null) {
        val prefix = "folder_${folderId}_"
        val exactPrefix = "folder_${folderId}."
        val keepPath = keep?.absolutePath
        runCatching {
            baseDir.listFiles { file ->
                (file.name.startsWith(prefix) || file.name.startsWith(exactPrefix)) &&
                    file.absolutePath != keepPath
            }?.forEach { it.delete() }
        }
    }

    /** Returns the backing [File] only when [path] points to an existing local file. */
    fun existingFile(path: String?): File? {
        if (path.isNullOrBlank()) return null
        return File(path).takeIf { it.isFile }
    }

    private fun decodes(file: File): Boolean =
        runCatching { SkiaImages.decode(file) != null }.getOrDefault(false)
}
