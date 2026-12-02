package com.alananasss.kittytune.core

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions

/** The system clipboard of one OS, reached without AWT: text and PNG images. */
interface OsClipboard {
    /** Puts [text] and/or [png] on the clipboard, replacing what was there. */
    fun write(text: String?, png: ByteArray?): Boolean
    fun readText(): String?
    fun readPng(): ByteArray?

    /** Writes what a Compose [ClipEntry][androidx.compose.ui.platform.ClipEntry] carries: text and/or a PNG stream. */
    fun write(content: java.awt.datatransfer.Transferable): Boolean {
        val text = runCatching {
            if (content.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.stringFlavor)) {
                content.getTransferData(java.awt.datatransfer.DataFlavor.stringFlavor) as? String
            } else null
        }.getOrNull()
        val png = runCatching {
            content.transferDataFlavors.firstOrNull { it.mimeType.startsWith("image/png") && java.io.InputStream::class.java.isAssignableFrom(it.representationClass) }
                ?.let { (content.getTransferData(it) as? java.io.InputStream)?.use { s -> s.readBytes() } }
        }.getOrNull()
        if (text == null && png == null) return false
        return write(text, png)
    }

    companion object {
        /** Windows' and macOS' clipboards; null on Linux, where Nucleus' GTK clipboard is used. */
        val current: OsClipboard? by lazy {
            val os = System.getProperty("os.name").lowercase()
            when {
                os.contains("win") -> WindowsClipboard
                os.contains("mac") || os.contains("darwin") -> MacClipboard
                else -> null
            }
        }
    }
}

/**
 * The Windows clipboard through Win32, without AWT.
 *
 * AWT's clipboard loads `awt.dll`, which imports `java.dll` and `jvm.dll`: the native build would map a whole
 * HotSpot into the process for a copy. Text goes as `CF_UNICODETEXT`; images as the registered "PNG" format,
 * which browsers, Office, Discord and Paint.NET read and write.
 */
object WindowsClipboard : OsClipboard {
    private const val CF_UNICODETEXT = 13
    private const val GMEM_MOVEABLE = 0x0002

    @Suppress("FunctionName")
    private interface User32 : StdCallLibrary {
        fun OpenClipboard(hWndNewOwner: Pointer?): Boolean
        fun CloseClipboard(): Boolean
        fun EmptyClipboard(): Boolean
        fun SetClipboardData(uFormat: Int, hMem: Pointer?): Pointer?
        fun GetClipboardData(uFormat: Int): Pointer?
        fun IsClipboardFormatAvailable(format: Int): Boolean
        fun RegisterClipboardFormatW(lpszFormat: com.sun.jna.WString): Int
    }

    @Suppress("FunctionName")
    private interface Kernel32 : StdCallLibrary {
        fun GlobalAlloc(uFlags: Int, dwBytes: Long): Pointer?
        fun GlobalLock(hMem: Pointer?): Pointer?
        fun GlobalUnlock(hMem: Pointer?): Boolean
        fun GlobalSize(hMem: Pointer?): Long
        fun GlobalFree(hMem: Pointer?): Pointer?
    }

    private val user32 by lazy { Native.load("user32", User32::class.java, W32APIOptions.DEFAULT_OPTIONS) }
    private val kernel32 by lazy { Native.load("kernel32", Kernel32::class.java, W32APIOptions.DEFAULT_OPTIONS) }
    private val pngFormat by lazy { user32.RegisterClipboardFormatW(com.sun.jna.WString("PNG")) }

    /** Another program can hold the clipboard for a moment (clipboard managers, RDP): retry briefly. */
    private inline fun <T> withClipboard(block: () -> T): T? {
        repeat(10) {
            if (user32.OpenClipboard(null)) {
                return try { block() } finally { user32.CloseClipboard() }
            }
            Thread.sleep(15)
        }
        return null
    }

    private fun globalOf(bytes: ByteArray): Pointer? {
        val handle = kernel32.GlobalAlloc(GMEM_MOVEABLE, bytes.size.toLong()) ?: return null
        val ptr = kernel32.GlobalLock(handle) ?: run { kernel32.GlobalFree(handle); return null }
        ptr.write(0, bytes, 0, bytes.size)
        kernel32.GlobalUnlock(handle)
        return handle
    }

    private fun bytesOf(handle: Pointer): ByteArray? {
        val size = kernel32.GlobalSize(handle)
        if (size <= 0) return null
        val ptr = kernel32.GlobalLock(handle) ?: return null
        return try { ptr.getByteArray(0, size.toInt()) } finally { kernel32.GlobalUnlock(handle) }
    }

    override fun write(text: String?, png: ByteArray?): Boolean = withClipboard {
        user32.EmptyClipboard()
        var ok = false
        if (text != null) {
            val utf16 = (text + "\u0000").toByteArray(Charsets.UTF_16LE)
            globalOf(utf16)?.let { h ->
                if (user32.SetClipboardData(CF_UNICODETEXT, h) != null) ok = true else kernel32.GlobalFree(h)
            }
        }
        if (png != null) {
            globalOf(png)?.let { h ->
                if (user32.SetClipboardData(pngFormat, h) != null) ok = true else kernel32.GlobalFree(h)
            }
        }
        ok
    } ?: false

    override fun readText(): String? = withClipboard {
        if (!user32.IsClipboardFormatAvailable(CF_UNICODETEXT)) return@withClipboard null
        val handle = user32.GetClipboardData(CF_UNICODETEXT) ?: return@withClipboard null
        val ptr = kernel32.GlobalLock(handle) ?: return@withClipboard null
        try { ptr.getWideString(0) } finally { kernel32.GlobalUnlock(handle) }
    }

    override fun readPng(): ByteArray? = withClipboard {
        if (!user32.IsClipboardFormatAvailable(pngFormat)) return@withClipboard null
        user32.GetClipboardData(pngFormat)?.let(::bytesOf)
    }
}
