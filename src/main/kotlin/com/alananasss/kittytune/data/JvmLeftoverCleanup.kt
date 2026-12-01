package com.alananasss.kittytune.data

import java.io.File

/**
 * Removes what the JVM build (1.x) left behind, on the first start of the native build.
 *
 * KittyTune 1.9 writes `jvm-leftovers.txt` in the data folder at every start: one `rm <path>` or `prune <path>`
 * per line, naming the libraries JavaCPP and Skiko unpacked for that build (its own entries only: both folders are
 * shared with other applications). The 1.9 updater removes them itself when it installs 2.x, but 2.x may also
 * arrive through an AUR helper or an installer downloaded by hand, so 2.x finishes the job and deletes the file.
 *
 * The file is data, not a script: only paths inside `~/.javacpp` and `~/.skiko` are ever touched.
 */
object JvmLeftoverCleanup {
    private const val FILE_NAME = "jvm-leftovers.txt"

    fun runOnce(
        dataDir: File = com.alananasss.kittytune.core.AppDirs.dataDir,
        home: File = File(System.getProperty("user.home")),
    ) {
        val list = File(dataDir, FILE_NAME)
        if (!list.isFile) return
        val roots = listOf(File(home, ".javacpp"), File(home, ".skiko")).map { it.canonicalFile }
        fun allowed(file: File): Boolean = roots.any { root -> file == root || file.toPath().startsWith(root.toPath()) }
        runCatching {
            for (line in list.readLines(Charsets.UTF_8)) {
                val kind = line.substringBefore(' ', "")
                val path = line.substringAfter(' ', "").takeIf { it.isNotBlank() }?.let(::File) ?: continue
                if (!path.isAbsolute) continue
                val file = runCatching { path.canonicalFile }.getOrNull() ?: continue
                if (!allowed(file)) continue
                runCatching {
                    when (kind) {
                        "rm" -> if (file.exists()) file.deleteRecursively()
                        "prune" -> if (file.isDirectory && file.list()?.isEmpty() == true) file.delete()
                    }
                }
            }
        }.onFailure { com.alananasss.kittytune.utils.Logger.w("JvmLeftoverCleanup", "Cleanup failed: ${it.message}") }
        list.delete()
    }
}
