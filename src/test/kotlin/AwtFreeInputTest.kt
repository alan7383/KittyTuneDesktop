import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import com.alananasss.kittytune.core.AwtFreeInput
import com.alananasss.kittytune.core.droppedPayload
import dev.nucleusframework.window.tao.TaoDragAndDropPayload
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Our AWT-free events must say exactly what the AWT ones Nucleus builds say: checked against those, on the JVM. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.compose.ui.InternalComposeUiApi::class)
class AwtFreeInputTest {
    private val nucleus = Class.forName("dev.nucleusframework.window.tao.event.TaoSyntheticKeyKt")
    private val isTypedEvent = Class.forName("androidx.compose.foundation.text.TextFieldKeyInput_desktopKt")
        .declaredMethods.single { it.name == "isTypedEvent-ZmokQxo" }.apply { isAccessible = true }

    private fun nucleusKey(vararg args: Any): Any = nucleus.getMethod(
        "taoKeyEvent", *args.map { if (it is Boolean) Boolean::class.java else Int::class.java }.toTypedArray(),
    ).invoke(null, *args)

    private fun nucleusTyped(codePoint: Int): Any = nucleus.getMethod(
        "taoTypedKeyEvent", Int::class.java, Int::class.java, Boolean::class.java, Boolean::class.java, Boolean::class.java, Boolean::class.java,
    ).invoke(null, codePoint, 0, true, false, false, false)

    private fun KeyEvent.said() = listOf(key, type, utf16CodePoint, isShiftPressed, isCtrlPressed)
    private fun native(event: Any): Any? = event.javaClass.getMethod("getNativeEvent").invoke(event)

    @Test
    fun `keys carry the same key, type, character and modifiers`() {
        for (down in listOf(true, false)) for (vk in listOf(65, 8, 10, 27, 37, 112, 229)) for (bits in 0 until 16) {
            val args = arrayOf<Any>(down, vk, 1, bits and 1 != 0, bits and 2 != 0, bits and 4 != 0, bits and 8 != 0, 97, true)
            val ours = AwtFreeInput.key(down, vk, 1, bits and 1 != 0, bits and 2 != 0, bits and 4 != 0, bits and 8 != 0, 97, true)
            assertEquals(KeyEvent(nucleusKey(*args)).said(), KeyEvent(ours).said())
            assertFalse(AwtFreeInput.isTyped(native(ours)), "a key press is not text")
            assertEquals(down, AwtFreeInput.isRepeat(native(ours)), "only a press repeats")
        }
    }

    @Test
    fun `exactly the same characters count as typed text`() {
        for (code in 0 until 0xFFFF) { // U+FFFF is AWT's "no character": it refuses to build that event
            val theirs = nucleusTyped(code)
            val ours = AwtFreeInput.typed(code, 0, true, false, false, false)
            assertEquals(isTypedEvent.invoke(null, theirs), AwtFreeInput.isTyped(native(ours)), "U+%04X".format(code))
            if (code % 997 == 0) assertEquals(KeyEvent(theirs).said(), KeyEvent(ours).said())
        }
        assertFalse(AwtFreeInput.isTyped(native(AwtFreeInput.typed(0xFFFF, 0, false, false, false, false))))
        assertFalse(AwtFreeInput.isTyped(null))
        assertEquals(KeyEventType.Unknown, KeyEvent(AwtFreeInput.typed(97, 0, false, false, false, false)).type)
    }

    @Test
    fun `dropped files are found in our event and in the one Nucleus builds`() {
        val payload = TaoDragAndDropPayload::class.java.getConstructor(List::class.java, String::class.java, List::class.java)
            .newInstance(listOf("C:\\Music\\song.mp3"), null, emptyList<String>())
        assertEquals(payload.files, AwtFreeInput.drag(3, 4, payload).droppedPayload?.files)
        // Reading the payload off Nucleus' own event is what the upload page got wrong: every drop came out empty.
        val scene = Class.forName("dev.nucleusframework.window.tao.dnd.TaoSceneDnD")
        val event = scene.getDeclaredMethod("makeEvent", Int::class.java, Int::class.java, TaoDragAndDropPayload::class.java, Boolean::class.java)
            .apply { isAccessible = true }.invoke(scene.getField("INSTANCE").get(null), 3, 4, payload, true) as DragAndDropEvent
        assertTrue(event.nativeEvent !is TaoDragAndDropPayload)
        assertEquals(payload.files, event.droppedPayload?.files)
    }
}
