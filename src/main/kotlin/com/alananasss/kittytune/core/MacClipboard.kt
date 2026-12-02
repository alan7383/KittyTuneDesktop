package com.alananasss.kittytune.core

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer

/**
 * The macOS clipboard through `NSPasteboard`, without AWT.
 *
 * AWT's clipboard loads `libawt` (and `libawt_lwawt`), which the native build does not ship. Text goes as
 * `public.utf8-plain-text`, images as `public.png`.
 */
object MacClipboard : OsClipboard {
    private const val TEXT = "public.utf8-plain-text"
    private const val PNG = "public.png"

    private interface ObjC : com.sun.jna.Library {
        fun objc_getClass(name: String): Pointer?
        fun sel_registerName(name: String): Pointer
        fun objc_msgSend(receiver: Pointer?, selector: Pointer): Pointer?
        fun objc_msgSend(receiver: Pointer?, selector: Pointer, arg: Pointer?): Pointer?
        fun objc_msgSend(receiver: Pointer?, selector: Pointer, a: Pointer?, b: Pointer?): Pointer?
        fun objc_msgSend(receiver: Pointer?, selector: Pointer, bytes: Pointer, length: Long): Pointer?
    }

    private val objc by lazy { Native.load("objc", ObjC::class.java) }
    private fun sel(name: String) = objc.sel_registerName(name)
    private fun cls(name: String) = objc.objc_getClass(name)

    private fun nsString(value: String): Pointer? {
        val utf8 = value.toByteArray(Charsets.UTF_8)
        val mem = Memory(utf8.size + 1L).apply { write(0, utf8, 0, utf8.size); setByte(utf8.size.toLong(), 0) }
        return objc.objc_msgSend(cls("NSString"), sel("stringWithUTF8String:"), mem)
    }

    /** Autoreleased objects made off the main thread need a pool, or they leak. */
    private inline fun <T> pooled(block: () -> T): T {
        val pool = objc.objc_msgSend(objc.objc_msgSend(cls("NSAutoreleasePool"), sel("alloc")), sel("init"))
        try {
            return block()
        } finally {
            objc.objc_msgSend(pool, sel("drain"))
        }
    }

    private fun board(): Pointer? = objc.objc_msgSend(cls("NSPasteboard"), sel("generalPasteboard"))

    override fun write(text: String?, png: ByteArray?): Boolean = runCatching {
        pooled {
            val pb = board() ?: return@pooled false
            objc.objc_msgSend(pb, sel("clearContents"))
            var ok = false
            if (text != null) {
                ok = objc.objc_msgSend(pb, sel("setString:forType:"), nsString(text), nsString(TEXT)) != null || ok
            }
            if (png != null) {
                val bytes = Memory(png.size.toLong().coerceAtLeast(1)).apply { write(0, png, 0, png.size) }
                val data = objc.objc_msgSend(cls("NSData"), sel("dataWithBytes:length:"), bytes, png.size.toLong())
                ok = objc.objc_msgSend(pb, sel("setData:forType:"), data, nsString(PNG)) != null || ok
            }
            ok
        }
    }.getOrDefault(false)

    override fun readText(): String? = runCatching {
        pooled {
            val s = objc.objc_msgSend(board(), sel("stringForType:"), nsString(TEXT)) ?: return@pooled null
            objc.objc_msgSend(s, sel("UTF8String"))?.getString(0, "UTF-8")
        }
    }.getOrNull()

    override fun readPng(): ByteArray? = runCatching {
        pooled {
            val data = objc.objc_msgSend(board(), sel("dataForType:"), nsString(PNG)) ?: return@pooled null
            val length = Pointer.nativeValue(objc.objc_msgSend(data, sel("length")) ?: return@pooled null)
            if (length <= 0) return@pooled null
            objc.objc_msgSend(data, sel("bytes"))?.getByteArray(0, length.toInt())
        }
    }.getOrNull()
}
