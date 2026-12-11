import androidx.compose.ui.platform.ClipEntry
import com.alananasss.kittytune.core.AwtFreePlatform
import com.alananasss.kittytune.core.OsClipboard
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What dialogs get in place of AWT's clipboard and link opening (issue #174). */
class AwtFreePlatformTest {
    @Test
    fun `the clipboards given to dialogs are the system's own and can be read`() = runBlocking {
        val clipboard = AwtFreePlatform.createClipboard()
        val manager = AwtFreePlatform.createClipboardManager()
        // Reading only: the machine's clipboard belongs to whoever runs the tests.
        clipboard.getClipEntry()
        clipboard.nativeClipboard
        manager.getText()
        for (given in listOf(clipboard, manager)) {
            assertTrue("awt" !in given.javaClass.name.lowercase(), given.javaClass.name)
        }
        // Compose only offers "Paste" when this says there is text.
        val view = AwtFreePlatform.clipboardView
        val flavor = java.awt.datatransfer.DataFlavor.stringFlavor
        kotlin.test.assertEquals(!manager.getText().isNullOrEmpty(), view.isDataFlavorAvailable(flavor))
        if (OsClipboard.current == null) clipboard.setClipEntry(null as ClipEntry?)
    }

    /** The substitutions are found by name: a Compose update that renames one would bring AWT back unnoticed. */
    @Test
    fun `Compose still creates them where the native build replaces them`() {
        val clipboards = Class.forName("androidx.compose.ui.platform.PlatformClipboard_desktopKt")
        val substitution = File("src/main/java/com/alananasss/kittytune/nativeimage/Target_androidx_compose_ui_platform_PlatformClipboard_desktopKt.java").readText()
        val replaced = clipboards.declaredMethods.filter { java.lang.reflect.Modifier.isPublic(it.modifiers) && !it.isSynthetic }
        for (method in replaced) {
            if (method.name.startsWith("access$")) continue
            assertTrue(Regex("""\b${Regex.escape(method.name)}\(""") in substitution, "not replaced: ${method.name}")
        }
        assertNotNull(replaced.find { it.name == "createPlatformClipboard" })
        assertNotNull(Class.forName("androidx.compose.ui.platform.PlatformUriHandler_desktopKt").getMethod("createPlatformUriHandler"))
    }
}
