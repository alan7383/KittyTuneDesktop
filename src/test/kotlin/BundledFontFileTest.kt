package com.alananasss.kittytune.ui.theme

import com.alananasss.kittytune.R
import java.io.File
import java.net.URL
import java.nio.file.Files
import java.util.UUID
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import org.junit.Assert.*
import org.junit.Test

class BundledFontFileTest {
    @Test fun equalSizedFontUpdatesUseTheirOwnContents() {
        val nonce = UUID.randomUUID().toString()
        val first = ("$nonce-A").toByteArray()
        val second = ("$nonce-B").toByteArray()
        val cachedFirst = resolve(first)
        val cachedSecond = resolve(second)
        assertArrayEquals(first, cachedFirst.readBytes())
        assertArrayEquals(second, cachedSecond.readBytes())
        assertNotEquals(cachedFirst, cachedSecond)
    }

    @Test fun identicalFontsReuseTheCache() {
        val data = UUID.randomUUID().toString().toByteArray()
        val first = resolve(data)
        val second = resolve(data)
        assertEquals(first, second)
        assertArrayEquals(data, second.readBytes())
    }

    @Test fun interruptedExtractionIsReplaced() {
        val data = UUID.randomUUID().toString().toByteArray()
        val cached = resolve(data)
        cached.writeBytes(byteArrayOf(0))
        val repaired = resolve(data)
        assertArrayEquals(data, repaired.readBytes())
    }

    private fun resolve(data: ByteArray): File {
        val jar = Files.createTempFile("kittytune-font-test-", ".jar").toFile()
        val resource = R.font.kittytune_flex.removePrefix("/")
        JarOutputStream(jar.outputStream()).use {
            it.putNextEntry(JarEntry(resource))
            it.write(data)
            it.closeEntry()
        }
        val resourceUrl = URL("jar:" + jar.toURI().toURL() + "!/" + resource)
        val parent = javaClass.classLoader
        val className = "com.alananasss.kittytune.ui.theme.BundledFontFile"
        val loader = object : ClassLoader(parent) {
            override fun loadClass(name: String, resolve: Boolean): Class<*> {
                if (name != className) return super.loadClass(name, resolve)
                synchronized(getClassLoadingLock(name)) {
                    val loaded = findLoadedClass(name) ?: parent.getResourceAsStream(name.replace('.', '/') + ".class")!!.use {
                        val bytes = it.readBytes()
                        defineClass(name, bytes, 0, bytes.size)
                    }
                    if (resolve) resolveClass(loaded)
                    return loaded
                }
            }

            override fun getResource(name: String): URL? =
                if (name == resource) resourceUrl else super.getResource(name)
        }
        val type = loader.loadClass(className)
        return type.getMethod("getKittyTuneFlex").invoke(type.getField("INSTANCE").get(null)) as File
    }
}
