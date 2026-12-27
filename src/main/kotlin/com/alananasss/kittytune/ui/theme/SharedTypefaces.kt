package com.alananasss.kittytune.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontSlant
import org.jetbrains.skia.FontWidth
import org.jetbrains.skia.Typeface

/** Skia's side of the font loading that replaces Compose's in the Linux native build (see `nativeimage`). */
object SharedTypefaces {
    private data class FileVersion(val path: String, val size: Long, val modified: Long)

    /** Kept for the whole run: a handful of files at most, whose pages belong to the system's file cache. */
    private val files = ConcurrentHashMap<FileVersion, Typeface>()

    @JvmStatic
    fun fromFile(file: File): Typeface? {
        val version = FileVersion(file.path, file.length(), file.lastModified())
        return files[version] ?: FontMgr.default.makeFromFile(file.path)?.let { files.putIfAbsent(version, it) ?: it }
    }

    @JvmStatic
    fun fromBytes(bytes: ByteArray): Typeface? = FontMgr.default.makeFromData(Data.makeFromBytes(bytes))

    @JvmStatic
    fun fromSystem(family: String, font: Font): Typeface? = FontMgr.default.matchFamilyStyle(family, font.skiaStyle())

    @JvmStatic
    fun legacy(family: String, font: Font): Typeface =
        FontMgr.default.legacyMakeTypeface(family, font.skiaStyle()) ?: error("loadTypeface legacyMakeTypeface failed")

    private fun Font.skiaStyle() = org.jetbrains.skia.FontStyle(
        org.jetbrains.skia.FontWeight(weight.weight),
        FontWidth.NORMAL,
        if (style == FontStyle.Italic) FontSlant.ITALIC else FontSlant.UPRIGHT,
    )
}
