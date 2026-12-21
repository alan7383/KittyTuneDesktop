package com.alananasss.kittytune.data

import java.io.File

/** A database path alone does not mean there are playable offline bytes. */
internal fun downloadFileUsable(path: String?): Boolean = !path.isNullOrBlank() &&
    runCatching { File(path).let { it.isFile && it.length() > 0 } }.getOrDefault(false)
