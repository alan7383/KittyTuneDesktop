package com.alananasss.kittytune.core

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Native libraries bundled as resources, unpacked so the system can load them. */
internal object BundledLibrary {
    /**
     * The file holding [bytes], written only when it is not there yet. Every running KittyTune maps the same file:
     * writing into it under another one crashes that one. So each build gets a folder of its own, and a file only
     * ever appears whole.
     */
    fun unpack(name: String, bytes: ByteArray, root: File = File(System.getProperty("java.io.tmpdir"), "kittytune_native")): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val dir = File(root, digest.take(8).joinToString("") { "%02x".format(it) })
        val file = File(dir, name)
        if (file.isFile && runCatching { file.readBytes().contentEquals(bytes) }.getOrDefault(false)) return file
        dir.mkdirs()
        val partial = File.createTempFile(name, ".part", dir)
        try {
            partial.writeBytes(bytes)
            Files.move(partial.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            partial.delete()
        }
        return file
    }
}
