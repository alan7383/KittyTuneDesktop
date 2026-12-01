package com.alananasss.kittytune.core

import com.alananasss.kittytune.utils.Logger
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable

/**
 * The thread that runs the windows.
 *
 * With Nucleus the windows live on Tao's native event loop, and `Dispatchers.Main` is that loop (there is no
 * AWT event thread any more). Callbacks arriving on other threads (D-Bus, the single-instance socket, Apple
 * events) hop onto it with [post].
 */
object UiThread {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun post(block: () -> Unit) {
        scope.launch { runCatching(block).onFailure { Logger.e("UiThread", "UI task failed: $it") } }
    }
}

/**
 * The system clipboard, without an AWT toolkit.
 *
 * Compose's clipboard is what each window is given: Nucleus provides a GTK one on Linux (reaching the X11
 * toolkit there would deadlock against the Tao loop) and the platform one elsewhere. The main window hands
 * it over with [attach]; until one exists, Windows and macOS use the system clipboard directly, which needs
 * no window. Payloads stay AWT [Transferable]s: that is what a desktop [ClipEntry] carries.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
object AppClipboard {
    @Volatile
    private var clipboard: Clipboard? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val isLinux = System.getProperty("os.name").lowercase().let { it.contains("linux") || it.contains("nix") }

    fun attach(clipboard: Clipboard?) {
        if (clipboard != null) this.clipboard = clipboard
    }

    fun setText(text: String) = set(StringSelection(text))

    fun set(content: Transferable) {
        val target = clipboard
        if (target != null) {
            scope.launch {
                runCatching { target.setClipEntry(ClipEntry(content)) }
                    .onFailure { Logger.e("AppClipboard", "Copy failed: $it") }
            }
            return
        }
        if (isLinux) {
            Logger.e("AppClipboard", "No window clipboard yet; copy dropped")
            return
        }
        runCatching {
            val owner = content as? java.awt.datatransfer.ClipboardOwner
            java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(content, owner)
        }.onFailure { Logger.e("AppClipboard", "Copy failed: $it") }
    }

    suspend fun read(): Transferable? {
        val target = clipboard
        if (target != null) {
            return withContext(Dispatchers.Main) {
                runCatching { target.getClipEntry()?.nativeClipEntry as? Transferable }.getOrNull()
            }
        }
        if (isLinux) return null
        return withContext(Dispatchers.IO) {
            runCatching { java.awt.Toolkit.getDefaultToolkit().systemClipboard.getContents(null) }.getOrNull()
        }
    }

    /** Copies a PNG image. Nucleus' Linux clipboard takes the bytes as they are, with no AWT image in between. */
    fun setPng(png: ByteArray) = set(PngSelection(png))

    /** A copied image as PNG bytes, or null when the clipboard holds none. */
    suspend fun readPng(): ByteArray? = read()?.let { t ->
        runCatching {
            when {
                t.isDataFlavorSupported(PNG_STREAM) -> (t.getTransferData(PNG_STREAM) as? java.io.InputStream)?.use { it.readBytes() }
                // Windows and macOS: their clipboard is still AWT's (Nucleus has a native one on Linux only).
                t.isDataFlavorSupported(DataFlavor.imageFlavor) -> (t.getTransferData(DataFlavor.imageFlavor) as? java.awt.Image)?.let(::awtImageToPng)
                else -> null
            }
        }.getOrNull()
    }

    /** The flavour Nucleus' Linux clipboard reads and writes images in, before falling back to an AWT image. */
    private val PNG_STREAM = DataFlavor("image/png; class=java.io.InputStream")

    private class PngSelection(private val png: ByteArray) : Transferable {
        override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(PNG_STREAM, DataFlavor.imageFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor?) = flavor == PNG_STREAM || flavor == DataFlavor.imageFlavor
        override fun getTransferData(flavor: DataFlavor?): Any = when (flavor) {
            PNG_STREAM -> java.io.ByteArrayInputStream(png)
            // Only asked for by AWT's own clipboard (Windows, macOS).
            DataFlavor.imageFlavor -> javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(png))
            else -> throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
        }
    }

    private fun awtImageToPng(image: java.awt.Image): ByteArray? {
        val buffered = image as? java.awt.image.BufferedImage ?: java.awt.image.BufferedImage(
            image.getWidth(null).coerceAtLeast(1), image.getHeight(null).coerceAtLeast(1), java.awt.image.BufferedImage.TYPE_INT_ARGB,
        ).also { it.createGraphics().apply { drawImage(image, 0, 0, null); dispose() } }
        return java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(buffered, "png", it) }.toByteArray()
    }

    suspend fun readText(): String? = read()?.let { t ->
        runCatching {
            if (t.isDataFlavorSupported(DataFlavor.stringFlavor)) t.getTransferData(DataFlavor.stringFlavor) as? String else null
        }.getOrNull()
    }
}

/** Hands a URL, a file or a folder to the OS, the way a double-click in the file manager would. */
object DesktopShell {
    private val os = System.getProperty("os.name").lowercase()
    private val isWindows = os.contains("win")
    private val isMac = os.contains("mac") || os.contains("darwin")

    fun open(target: String): Boolean = runCatching {
        when {
            isWindows -> {
                val result = com.sun.jna.platform.win32.Shell32.INSTANCE.ShellExecute(
                    null, "open", target, null, null, com.sun.jna.platform.win32.WinUser.SW_SHOWNORMAL,
                )
                // ShellExecute reports success with a value above 32.
                if (result.toLong() <= 32) {
                    ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", target).start()
                }
            }
            isMac -> ProcessBuilder("open", target).start()
            else -> ProcessBuilder("xdg-open", target).start()
        }
        true
    }.getOrElse {
        Logger.e("DesktopShell", "Could not open $target: $it")
        false
    }

    /** Prints [file] through the OS: its own print dialog on Windows, Preview on macOS, CUPS on Linux. */
    fun print(file: java.io.File): Boolean = runCatching {
        when {
            isWindows -> {
                val result = com.sun.jna.platform.win32.Shell32.INSTANCE.ShellExecute(
                    null, "print", file.absolutePath, null, null, com.sun.jna.platform.win32.WinUser.SW_SHOWNORMAL,
                )
                result.toLong() > 32
            }
            isMac -> { ProcessBuilder("open", "-a", "Preview", file.absolutePath).start(); true }
            else -> ProcessBuilder("lp", file.absolutePath).start().waitFor() == 0
        }
    }.getOrDefault(false)

    /** Opens the folder holding [file] with the file selected, where the file manager can do that. */
    fun reveal(file: java.io.File): Boolean = runCatching {
        when {
            isWindows -> ProcessBuilder("explorer.exe", "/select,", file.absolutePath).start()
            isMac -> ProcessBuilder("open", "-R", file.absolutePath).start()
            else -> return open(file.parentFile?.absolutePath ?: file.absolutePath)
        }
        true
    }.getOrDefault(false)
}
