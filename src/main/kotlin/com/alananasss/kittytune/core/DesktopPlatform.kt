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
