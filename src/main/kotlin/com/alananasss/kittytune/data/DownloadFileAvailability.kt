package com.alananasss.kittytune.data

import java.io.File

/** A database path alone does not mean there are playable offline bytes. */
internal fun downloadFileUsable(path: String?): Boolean = !path.isNullOrBlank() &&
    runCatching { File(path).let { it.isFile && it.length() > 0 } }.getOrDefault(false)

/** Whether the file was saved by downloading the list [playlistId]: those go in a folder of the list's own, "title_id". */
internal fun isPlaylistDownloadFile(path: String?, playlistId: Long): Boolean = !path.isNullOrBlank() &&
    File(path).parentFile?.name?.endsWith("_$playlistId") == true
