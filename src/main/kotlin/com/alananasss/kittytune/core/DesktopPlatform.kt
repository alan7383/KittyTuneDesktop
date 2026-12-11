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
 * The system clipboard, without AWT.
 *
 * Windows and macOS are reached directly ([OsClipboard]: Win32, NSPasteboard). On Linux, Compose's clipboard is
 * what each window is given, and Nucleus makes it a GTK one (reaching the X11 toolkit there would deadlock
 * against the Tao loop); the main window hands it over with [attach]. Payloads are `java.awt.datatransfer`
 * [Transferable]s because that is what a desktop [ClipEntry] carries: plain Java data holders, which load no AWT
 * native code.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
object AppClipboard {
    @Volatile
    private var clipboard: Clipboard? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val os: OsClipboard? = OsClipboard.current

    fun attach(clipboard: Clipboard?) {
        if (clipboard != null) this.clipboard = clipboard
    }

    fun setText(text: String) = set(StringSelection(text))

    fun set(content: Transferable) {
        val direct = os
        if (direct != null) {
            scope.launch(Dispatchers.IO) {
                if (!direct.write(content)) Logger.e("AppClipboard", "Copy failed")
            }
            return
        }
        val target = clipboard
        if (target == null) {
            Logger.e("AppClipboard", "No window clipboard yet; copy dropped")
            return
        }
        scope.launch {
            runCatching { target.setClipEntry(ClipEntry(content)) }
                .onFailure { Logger.e("AppClipboard", "Copy failed: $it") }
        }
    }

    suspend fun read(): Transferable? {
        val direct = os
        if (direct != null) return withContext(Dispatchers.IO) { contentsOf(direct) }
        val target = clipboard ?: return null
        return withContext(Dispatchers.Main) {
            runCatching { target.getClipEntry()?.nativeClipEntry as? Transferable }.getOrNull()
        }
    }

    /** What the OS clipboard holds, as plain Java transferables. */
    private fun contentsOf(direct: OsClipboard): Transferable? {
        direct.readPng()?.let { return PngSelection(it) }
        return direct.readText()?.let(::StringSelection)
    }

    /**
     * A Compose [Clipboard] over the OS clipboard, for text fields and selection: Compose's own desktop one is
     * AWT's. Provided as `LocalClipboard` on Windows and macOS; null on Linux, where Nucleus' is kept.
     */
    val composeClipboard: Clipboard? = os?.let { direct ->
        object : Clipboard {
            override suspend fun getClipEntry(): ClipEntry? = withContext(Dispatchers.IO) { contentsOf(direct)?.let(::ClipEntry) }
            override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                val content = clipEntry?.nativeClipEntry as? Transferable ?: return
                withContext(Dispatchers.IO) { direct.write(content) }
            }
            override val nativeClipboard: androidx.compose.ui.platform.NativeClipboard get() = AwtFreePlatform.clipboardView
        }
    }

    /** Copies a PNG image, as the bytes themselves: no AWT image in between. */
    fun setPng(png: ByteArray) = set(PngSelection(png))

    /** A copied image as PNG bytes, or null when the clipboard holds none. */
    suspend fun readPng(): ByteArray? = read()?.let { t ->
        runCatching {
            if (t.isDataFlavorSupported(PNG_STREAM)) (t.getTransferData(PNG_STREAM) as? java.io.InputStream)?.use { it.readBytes() } else null
        }.getOrNull()
    }

    /** The flavour images travel in, on every OS (Nucleus' Linux clipboard reads and writes it too). */
    private val PNG_STREAM = DataFlavor("image/png; class=java.io.InputStream")

    private class PngSelection(private val png: ByteArray) : Transferable {
        override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(PNG_STREAM)
        override fun isDataFlavorSupported(flavor: DataFlavor?) = flavor == PNG_STREAM
        override fun getTransferData(flavor: DataFlavor?): Any =
            if (flavor == PNG_STREAM) java.io.ByteArrayInputStream(png) else throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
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

/** The deprecated `LocalClipboardManager` over the OS clipboard (Compose's desktop one is AWT's). */
@Suppress("DEPRECATION")
private class OsClipboardManager(private val os: OsClipboard) : androidx.compose.ui.platform.ClipboardManager {
    override fun setText(annotatedString: androidx.compose.ui.text.AnnotatedString) {
        os.write(annotatedString.text, null)
    }

    override fun getText(): androidx.compose.ui.text.AnnotatedString? =
        os.readText()?.let { androidx.compose.ui.text.AnnotatedString(it) }
}

/** Holds nothing: for a Linux session without GTK's clipboard, where a copy that does nothing beats a crash. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private object NoClipboard : Clipboard {
    override suspend fun getClipEntry(): ClipEntry? = null
    override suspend fun setClipEntry(clipEntry: ClipEntry?) = Unit
    override val nativeClipboard: androidx.compose.ui.platform.NativeClipboard get() = this
}

@Suppress("DEPRECATION")
private object NoClipboardManager : androidx.compose.ui.platform.ClipboardManager {
    override fun setText(annotatedString: androidx.compose.ui.text.AnnotatedString) = Unit
    override fun getText(): androidx.compose.ui.text.AnnotatedString? = null
}

/**
 * The clipboards given to Compose in place of AWT's, in every window, dialog, menu and popup of the native build
 * (through the `nativeimage` substitutions): the OS's own on Windows and macOS, GTK's on Linux.
 */
object AwtFreePlatform {
    fun createClipboard(): Clipboard = AppClipboard.composeClipboard
        ?: if (hasGtk()) GtkClipboards.clipboard(NoClipboard) else NoClipboard

    @Suppress("DEPRECATION")
    fun createClipboardManager(): androidx.compose.ui.platform.ClipboardManager = OsClipboard.current?.let(::OsClipboardManager)
        ?: if (hasGtk()) GtkClipboards.manager(NoClipboardManager) else NoClipboardManager

    /**
     * What Compose looks at to offer "Paste" in a text field's menu. The class is a plain Java holder, from the same
     * AWT-free package as [Transferable]; what it answers comes from the system.
     */
    val clipboardView: java.awt.datatransfer.Clipboard by lazy {
        @Suppress("DEPRECATION")
        val manager = createClipboardManager()
        object : java.awt.datatransfer.Clipboard("System") {
            @Suppress("DEPRECATION")
            private fun hasText() = runCatching { manager.hasText() }.getOrDefault(false)
            override fun isDataFlavorAvailable(flavor: DataFlavor) = flavor == DataFlavor.stringFlavor && hasText()
            override fun getAvailableDataFlavors(): Array<DataFlavor> = if (hasText()) arrayOf(DataFlavor.stringFlavor) else emptyArray()
            @Suppress("DEPRECATION")
            override fun getContents(requestor: Any?): Transferable? = manager.getText()?.let { StringSelection(it.text) }
            @Suppress("DEPRECATION")
            override fun setContents(contents: Transferable?, owner: java.awt.datatransfer.ClipboardOwner?) {
                val text = runCatching { contents?.getTransferData(DataFlavor.stringFlavor) as? String }.getOrNull() ?: return
                manager.setText(androidx.compose.ui.text.AnnotatedString(text))
            }
        }
    }

    private fun hasGtk() =
        runCatching { GtkClipboards.isAvailable() }.getOrDefault(false)
}

/**
 * The window-level locals that keep Compose away from AWT: links open through the OS shell and, on Windows and
 * macOS, the clipboard is the OS's own (on Linux, Nucleus already gives every window a GTK one). Wraps the
 * content of every KittyTune window.
 */
@Suppress("DEPRECATION")
fun awtFreeLocals(): Array<androidx.compose.runtime.ProvidedValue<*>> {
    val os = OsClipboard.current
    val compose = AppClipboard.composeClipboard
    return if (os != null && compose != null) {
        arrayOf(
            androidx.compose.ui.platform.LocalUriHandler provides AppUriHandler,
            androidx.compose.ui.platform.LocalClipboard provides compose,
            androidx.compose.ui.platform.LocalClipboardManager provides OsClipboardManager(os),
        )
    } else {
        arrayOf(androidx.compose.ui.platform.LocalUriHandler provides AppUriHandler)
    }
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
