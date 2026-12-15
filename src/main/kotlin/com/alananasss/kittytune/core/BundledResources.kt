package com.alananasss.kittytune.core

import java.io.File
import java.io.InputStream

/**
 * Resolves packaged application resources from external files shipped beside the executable first,
 * falling back to the JVM/native classpath for development runs, unit tests, and small embedded
 * resources.
 */
internal object BundledResources {
    private fun normalize(resourcePath: String): String? {
        val clean = resourcePath.trim().removePrefix("/").replace('\\', '/')
        if (clean.isEmpty() || clean.split('/').any { it == ".." }) return null
        return clean
    }

    private fun externalDirectories(): List<File> = buildList {
        System.getProperty("compose.application.resources.dir")
            ?.takeIf { it.isNotBlank() }
            ?.let { add(File(it)) }
        NativeRuntime.appDir?.let { add(NativeRuntime.resolveResourcesDir(it)) }
    }

    /** Returns the on-disk file shipped alongside the native binary when present, or null. */
    fun resolveFile(resourcePath: String): File? {
        val clean = normalize(resourcePath) ?: return null
        for (dir in externalDirectories()) {
            val candidate = File(dir, clean)
            if (candidate.isFile) return candidate
        }
        return null
    }

    fun exists(resourcePath: String): Boolean {
        val clean = normalize(resourcePath) ?: return false
        if (resolveFile(clean) != null) return true
        val loader = AppClassLoader.current()
        return loader.getResource(clean) != null ||
            BundledResources::class.java.getResource("/$clean") != null
    }

    fun openStream(resourcePath: String): InputStream? {
        val clean = normalize(resourcePath) ?: return null
        resolveFile(clean)?.let { return it.inputStream().buffered() }
        val loader = AppClassLoader.current()
        return loader.getResourceAsStream(clean)
            ?: BundledResources::class.java.getResourceAsStream("/$clean")
    }

    fun readBytes(resourcePath: String): ByteArray? {
        val clean = normalize(resourcePath) ?: return null
        resolveFile(clean)?.let { return it.readBytes() }
        return openStream(clean)?.use { it.readBytes() }
    }

    fun readText(resourcePath: String): String? =
        readBytes(resourcePath)?.toString(Charsets.UTF_8)
}
