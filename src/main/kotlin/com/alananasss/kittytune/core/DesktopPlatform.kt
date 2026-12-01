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
    private val isWindows = System.getProperty("os.name").lowercase().contains("win")

    fun attach(clipboard: Clipboard?) {
        if (clipboard != null) this.clipboard = clipboard
    }

    fun setText(text: String) = set(StringSelection(text))

    fun set(content: Transferable) {
        if (isWindows) {
            scope.launch(Dispatchers.IO) {
                if (!WindowsClipboard.write(content)) Logger.e("AppClipboard", "Copy failed")
            }
            return
        }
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
        if (isWindows) return withContext(Dispatchers.IO) { windowsContents() }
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

    /** What the Windows clipboard holds, as plain Java transferables: no AWT image, no toolkit. */
    private fun windowsContents(): Transferable? {
        WindowsClipboard.readPng()?.let { return PngSelection(it, withAwtImage = false) }
        return WindowsClipboard.readText()?.let(::StringSelection)
    }

    /**
     * A Compose [Clipboard] over the Windows clipboard, for text fields and selection: Compose's own desktop one
     * is AWT's. Provided as `LocalClipboard` on Windows.
     */
    val windowsCompose: Clipboard = object : Clipboard {
        override suspend fun getClipEntry(): ClipEntry? = withContext(Dispatchers.IO) { windowsContents()?.let(::ClipEntry) }
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            val content = clipEntry?.nativeClipEntry as? Transferable ?: return
            withContext(Dispatchers.IO) { WindowsClipboard.write(content) }
        }
        override val nativeClipboard: androidx.compose.ui.platform.NativeClipboard
            get() = error("No AWT clipboard in KittyTune")
    }

    /** Copies a PNG image. Nucleus' Linux clipboard takes the bytes as they are, with no AWT image in between. */
    fun setPng(png: ByteArray) = set(PngSelection(png, withAwtImage = !isWindows))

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

    private class PngSelection(private val png: ByteArray, private val withAwtImage: Boolean) : Transferable {
        override fun getTransferDataFlavors(): Array<DataFlavor> =
            if (withAwtImage) arrayOf(PNG_STREAM, DataFlavor.imageFlavor) else arrayOf(PNG_STREAM)
        override fun isDataFlavorSupported(flavor: DataFlavor?) = flavor == PNG_STREAM || (withAwtImage && flavor == DataFlavor.imageFlavor)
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

/**
 * Compose's desktop `LocalUriHandler` calls `java.awt.Desktop.browse`: AWT, and a crash in the native build (the
 * Ko-fi button in About). Every window is given this one instead.
 */
object AppUriHandler : androidx.compose.ui.platform.UriHandler {
    override fun openUri(uri: String) {
        DesktopShell.open(uri)
    }
}

/** The deprecated `LocalClipboardManager` over the Windows clipboard (Compose's desktop one is AWT's). */
@Suppress("DEPRECATION")
object WindowsClipboardManager : androidx.compose.ui.platform.ClipboardManager {
    override fun setText(annotatedString: androidx.compose.ui.text.AnnotatedString) {
        WindowsClipboard.write(annotatedString.text, null)
    }

    override fun getText(): androidx.compose.ui.text.AnnotatedString? =
        WindowsClipboard.readText()?.let { androidx.compose.ui.text.AnnotatedString(it) }
}

/**
 * The window-level locals that keep Compose away from AWT: links open through the OS shell and, on Windows, the
 * clipboard is Win32's. Wraps the content of every KittyTune window.
 */
@Suppress("DEPRECATION")
fun awtFreeLocals(): Array<androidx.compose.runtime.ProvidedValue<*>> =
    if (System.getProperty("os.name").lowercase().contains("win")) {
        arrayOf(
            androidx.compose.ui.platform.LocalUriHandler provides AppUriHandler,
            androidx.compose.ui.platform.LocalClipboard provides AppClipboard.windowsCompose,
            androidx.compose.ui.platform.LocalClipboardManager provides WindowsClipboardManager,
        )
    } else {
        arrayOf(androidx.compose.ui.platform.LocalUriHandler provides AppUriHandler)
    }

@androidx.compose.runtime.Composable
fun ProvideAwtFreePlatform(content: @androidx.compose.runtime.Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(*awtFreeLocals(), content = content)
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
