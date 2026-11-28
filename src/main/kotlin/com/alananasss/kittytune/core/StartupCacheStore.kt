package com.alananasss.kittytune.core

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.Properties
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE

internal class StartupCacheStore(val directory: Path) {
    val archive: Path = directory.resolve("current.aot")
    init { Files.createDirectories(directory) }
    private val manifest = directory.resolve("manifest.properties")

    @Synchronized fun isReady(identity: String): Boolean = runCatching {
        locked {
        val values = Properties().apply { Files.newInputStream(manifest).use(::load) }
        values.getProperty("identity") == identity && Files.size(archive) > 0 &&
            values.getProperty("size") == Files.size(archive).toString()
        }
    }.getOrDefault(false)

    @Synchronized fun publish(candidate: Path, identity: String, allowed: () -> Boolean): Boolean {
        return locked {
        require(Files.size(candidate) > 0) { "No cache was produced" }
        if (!allowed()) return false
        val staged = Files.createTempFile(directory, "manifest-", ".tmp")
        try {
            val values = Properties().apply {
                setProperty("identity", identity)
                setProperty("size", Files.size(candidate).toString())
            }
            Files.newOutputStream(staged).use { values.store(it, null) }
            if (!allowed()) return false
            Files.move(candidate, archive, ATOMIC_MOVE, REPLACE_EXISTING)
            Files.move(staged, manifest, ATOMIC_MOVE, REPLACE_EXISTING)
            return true
        } finally {
            Files.deleteIfExists(staged)
        }
        }
    }

    @Synchronized fun clear() {
        locked {
            Files.deleteIfExists(archive)
            Files.deleteIfExists(manifest)
        }
    }

    private inline fun <T> locked(action: () -> T): T {
        FileChannel.open(directory.resolve("cache.lock"), CREATE, WRITE).use { channel ->
            var lease: FileLock? = null
            while (lease == null) {
                lease = try { channel.tryLock() } catch (_: OverlappingFileLockException) { null }
                if (lease == null) Thread.sleep(10)
            }
            return lease.use { action() }
        }
    }
}
