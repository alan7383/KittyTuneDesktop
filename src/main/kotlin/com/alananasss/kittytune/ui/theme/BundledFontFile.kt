package com.alananasss.kittytune.ui.theme

import com.alananasss.kittytune.R
import com.alananasss.kittytune.core.AppDirs
import java.io.File
import java.net.JarURLConnection

/**
 * The bundled variable font as a file on disk, never as a byte array.
 *
 * Read into memory, the 15 MB font was copied again by Skia for every weight and every variation the
 * UI asked for: each one is its own typeface, made from its own copy of the data. Opened from a file,
 * Skia maps it instead, and every typeface shares the same read-only pages of the operating system's
 * file cache. The native build does not embed it at all.
 *
 * Packaged builds ship it in the resources directory beside the program. Anywhere else (a development
 * run, an older package) it is copied once from the jar into the cache directory.
 */
internal object BundledFontFile {

    val kittyTuneFlex: File? by lazy { resolve(R.font.kittytune_flex) }

    private fun resolve(resource: String): File? {
        val name = resource.substringAfterLast('/')
        System.getProperty("compose.application.resources.dir")?.let { dir ->
            val shipped = File(dir, "fonts/$name")
            if (shipped.isFile) return shipped
        }
        // The native build ships the file and does not embed the font.
        if (com.alananasss.kittytune.core.NativeImageFlag.ACTIVE) return null
        return runCatching { extract(resource, name) }.getOrNull()
    }

    private fun extract(resource: String, name: String): File? {
        val connection = BundledFontFile::class.java.getResource(resource)?.openConnection() ?: return null
        // Equal-sized font revisions still need separate cache files.
        val size = connection.contentLengthLong
        val revision = (connection as? JarURLConnection)?.jarEntry?.crc?.takeIf { it >= 0 }
            ?: connection.lastModified
        val target = File(AppDirs.cacheDir, "fonts/${name.substringBeforeLast('.')}-$size-$revision.ttf")
        if (target.isFile && target.length() == size) return target
        target.parentFile.mkdirs()
        val partial = File(target.parentFile, "${target.name}.${ProcessHandle.current().pid()}.tmp")
        connection.getInputStream().use { input -> partial.outputStream().use { input.copyTo(it) } }
        // A truncated copy from an interrupted run: Windows will not rename over it.
        if (target.exists() && target.length() != size) target.delete()
        if (!partial.renameTo(target)) {
            partial.delete()
            if (!target.isFile) return null
        }
        return target
    }
}
