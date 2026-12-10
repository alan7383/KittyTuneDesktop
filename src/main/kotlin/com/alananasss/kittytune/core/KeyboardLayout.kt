package com.alananasss.kittytune.core

import com.sun.jna.platform.win32.User32

/**
 * The key a press means on the user's keyboard, not on an American one (Windows, native build).
 *
 * Nucleus names a key after its position on a QWERTY keyboard. On AZERTY that swaps A with Q and Z with W and moves
 * M: Ctrl+A did nothing while Ctrl+Q selected everything. AWT, which Compose's shortcuts are written for, names the
 * key after the active layout, and so does this.
 *
 * Only letters are concerned: the digits and the rest keep their names whatever the layout prints on them.
 */
object KeyboardLayout {
    private val isWindows = System.getProperty("os.name", "").startsWith("Windows", ignoreCase = true)

    /** What each position means on the layout last seen; a session rarely has more than one or two. */
    @Volatile
    private var current: Pair<Long, Map<Int, Int>>? = null

    /** [positional] as Nucleus names it, renamed for the active layout. Same answer for a press and its release. */
    @JvmStatic
    fun translate(positional: Int): Int {
        if (!isWindows || positional !in SCAN_CODES) return positional
        return runCatching { keys()[positional] }.getOrNull() ?: positional
    }

    private fun keys(): Map<Int, Int> {
        val user32 = User32.INSTANCE
        // The calling thread's layout, which Windows changes with the language bar or Win+Space.
        val layout = user32.GetKeyboardLayout(0)
        val id = com.sun.jna.Pointer.nativeValue(layout.pointer)
        current?.let { (known, keys) -> if (known == id) return keys }
        return SCAN_CODES.mapValues { (key, scanCode) ->
            named(key, user32.MapVirtualKeyEx(scanCode, SCAN_CODE_TO_KEY, layout))
        }.also { current = id to it }
    }

    /** The AWT name of the Windows key [windowsKey] found where an American keyboard has [positional]. */
    internal fun named(positional: Int, windowsKey: Int): Int = when {
        windowsKey in LETTERS -> windowsKey
        // A letter's place taken by something else: the comma under AZERTY's M. It must not stay a letter.
        positional in LETTERS -> PUNCTUATION[windowsKey] ?: positional
        else -> positional
    }

    private const val SCAN_CODE_TO_KEY = 1 // MAPVK_VSC_TO_VK

    private val LETTERS = 65..90

    /** VK_OEM_* to java.awt.event.KeyEvent.VK_*. */
    private val PUNCTUATION = mapOf(
        0xBA to 59, 0xBB to 61, 0xBC to 44, 0xBD to 45, 0xBE to 46, 0xBF to 47, 0xC0 to 192,
        0xDB to 91, 0xDC to 92, 0xDD to 93, 0xDE to 222,
    )

    /** The letters of an American keyboard and the punctuation beside them, with the place of each. */
    internal val SCAN_CODES: Map<Int, Int> = buildMap {
        fun row(keys: String, first: Int) = keys.forEachIndexed { i, char -> put(char.code, first + i) }
        row("QWERTYUIOP[]", 0x10)
        row("ASDFGHJKL;", 0x1E)
        put(222, 0x28) // quote
        row("ZXCVBNM,./", 0x2C)
    }
}
