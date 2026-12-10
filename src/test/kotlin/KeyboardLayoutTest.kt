import com.alananasss.kittytune.core.KeyboardLayout
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import org.junit.Assume.assumeTrue
import java.awt.event.KeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals

class KeyboardLayoutTest {
    /** [layout]'s own table, without switching the user's keyboard: Windows describes a layout it has loaded. */
    private fun keysOf(layout: String): Map<Int, Int> {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val api = com.sun.jna.Native.load("user32", Layouts::class.java, com.sun.jna.win32.W32APIOptions.DEFAULT_OPTIONS)
        val before = api.GetKeyboardLayoutList(0, null)
        val handle = api.LoadKeyboardLayout(layout, 0x80) ?: error("no layout $layout") // KLF_NOTELLSHELL: not activated
        try {
            val hkl = WinDef.HKL(handle)
            return KeyboardLayout.SCAN_CODES.mapValues { (key, scan) -> KeyboardLayout.named(key, User32.INSTANCE.MapVirtualKeyEx(scan, 1, hkl)) }
        } finally {
            if (api.GetKeyboardLayoutList(0, null) > before) api.UnloadKeyboardLayout(handle)
        }
    }

    @Suppress("FunctionName")
    private interface Layouts : com.sun.jna.win32.StdCallLibrary {
        fun LoadKeyboardLayout(id: String, flags: Int): Pointer?
        fun UnloadKeyboardLayout(layout: Pointer): Boolean
        fun GetKeyboardLayoutList(count: Int, list: Array<Pointer>?): Int
    }

    private fun Map<Int, Int>.moved() = filter { (position, key) -> position != key }

    @Test
    fun `a French keyboard gives its own letters`() = assertEquals(
        mapOf(
            KeyEvent.VK_Q to KeyEvent.VK_A, KeyEvent.VK_A to KeyEvent.VK_Q,
            KeyEvent.VK_W to KeyEvent.VK_Z, KeyEvent.VK_Z to KeyEvent.VK_W,
            KeyEvent.VK_SEMICOLON to KeyEvent.VK_M, KeyEvent.VK_M to KeyEvent.VK_COMMA,
        ),
        keysOf("0000040C").moved(),
    )

    @Test
    fun `a German keyboard swaps Y and Z`() =
        assertEquals(mapOf(KeyEvent.VK_Y to KeyEvent.VK_Z, KeyEvent.VK_Z to KeyEvent.VK_Y), keysOf("00000407").moved())

    @Test
    fun `American and Russian keyboards change nothing`() {
        assertEquals(emptyMap(), keysOf("00000409").moved())
        assertEquals(emptyMap(), keysOf("00000419").moved(), "Ctrl+C must keep working on a Cyrillic layout")
    }

    @Test
    fun `every letter stays reachable on Dvorak`() =
        assertEquals((KeyEvent.VK_A..KeyEvent.VK_Z).toSet(), keysOf("00010409").values.filter { it in KeyEvent.VK_A..KeyEvent.VK_Z }.toSet())
}
