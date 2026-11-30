package com.alananasss.kittytune.core

import java.io.File

fun openUrl(url: String) {
    DesktopShell.open(url)
}

fun openDirectoryInFileManager(directory: File) {
    if (!directory.exists()) {
        directory.mkdirs()
    }
    DesktopShell.open(directory.absolutePath)
}
