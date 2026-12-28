package com.alananasss.kittytune.core

import com.alananasss.kittytune.utils.Logger
import dev.nucleusframework.application.NucleusWindow
import dev.nucleusframework.application.withFileKitDialogSettings
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.dialogs.openFileSaver
import java.io.File
import kotlinx.coroutines.launch

/**
 * The system's own file dialogs, through FileKit: `IFileOpenDialog` / `IFileSaveDialog` on Windows,
 * `NSOpenPanel` / `NSSavePanel` on macOS, the XDG desktop portal on Linux (GTK's dialog on GNOME, KDE's on
 * Plasma, native on Wayland). AWT's `FileDialog` and Swing's `JFileChooser` need an AWT window to own them,
 * and there is none any more.
 *
 * The dialogs are parented to the main window when it is open, so they stay above it and modal to it.
 */
object NativeFileDialog {

    /** A file type the dialog offers: its name, and the extensions it covers without dots. */
    data class FileType(val name: String, val extensions: List<String>)

    /** The extension to list when any file will do. */
    const val ANY_FILE = "*"

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

    /** Runs [block] on the UI thread, for callers outside a coroutine (click handlers). */
    fun launch(block: suspend NativeFileDialog.() -> Unit) {
        scope.launch { block() }
    }

    /** The window the dialogs belong to; set by the main window while it exists. */
    @Volatile
    var owner: NucleusWindow? = null

    /** The chosen file, or null when the dialog was dismissed. */
    suspend fun openFile(title: String, type: FileType): File? = run("open") { settings ->
        val extensions = type.extensions.filter { it != ANY_FILE }.toSet().takeIf { it.isNotEmpty() }
        val fileType = if (extensions == null) FileKitType.File() else FileKitType.File(extensions)
        FileKit.openFilePicker(type = fileType, dialogSettings = settings.copy(title = title))
    }

    /** The chosen files, none when nothing was chosen. */
    suspend fun openFiles(title: String, type: FileType): List<File> {
        var chosen = emptyList<File>()
        run("open") { settings ->
            FileKit.openFilePicker(type = FileKitType.File(type.extensions.toSet()), mode = FileKitMode.Multiple(), dialogSettings = settings.copy(title = title)).orEmpty()
                .also { files -> chosen = files.map { it.file } }.firstOrNull()
        }
        return chosen
    }

    /** The chosen folder, or null. */
    suspend fun openFolder(title: String, initial: File? = null): File? = run("folder") { settings ->
        FileKit.openDirectoryPicker(
            directory = initial?.takeIf { it.isDirectory }?.let(::PlatformFile),
            dialogSettings = settings.copy(title = title),
        )
    }

    /** Where to save, or null. [extension] without a dot; the name may or may not carry it already. */
    suspend fun saveFile(title: String, suggestedName: String, extension: String?): File? = run("save") { settings ->
        val base = if (extension != null && suggestedName.endsWith(".$extension", ignoreCase = true)) {
            suggestedName.dropLast(extension.length + 1)
        } else {
            suggestedName
        }
        FileKit.openFileSaver(suggestedName = base, extension = extension, dialogSettings = settings.copy(title = title))
    }

    private suspend fun run(kind: String, block: suspend (FileKitDialogSettings) -> PlatformFile?): File? {
        val answer = runCatching {
            val window = owner
            val picked = if (window != null) {
                window.withFileKitDialogSettings { block(it) }
            } else {
                block(FileKitDialogSettings.createDefault())
            }
            picked?.file
        }
        answer.onFailure { Logger.e("NativeFileDialog", "The $kind dialog failed: $it") }
        return answer.getOrNull()
    }
}
