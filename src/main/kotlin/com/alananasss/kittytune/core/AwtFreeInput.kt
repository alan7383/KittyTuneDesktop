package com.alananasss.kittytune.core

import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTransferAction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.scene.ComposeScene
import dev.nucleusframework.window.tao.TaoDragAndDropPayload
import dev.nucleusframework.window.tao.taoPayload

/**
 * Keys and drops handed to Compose without AWT objects (native build only, through the substitutions in
 * src/main/java/com/alananasss/kittytune/nativeimage). [AwtFreeScroll] does the same for the wheel.
 *
 * Nucleus wraps each of them in an AWT event for Compose's sake. The classes are plain Java, but creating one runs
 * java.awt.Component's initialiser, which looks for AWT's native library; the native build does not ship it.
 */
@OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
object AwtFreeInput {
    /**
     * What Compose reads of the AWT event: whether it is text being typed. An event of its own must be there all the
     * same: without one, Compose takes the key for a simulated one and puts its own idea of the modifiers on it.
     */
    class Keystroke(@JvmField val typedChar: Char?, @JvmField val isRepeat: Boolean)

    @JvmStatic
    fun key(
        down: Boolean, vkCode: Int, location: Int,
        shift: Boolean, ctrl: Boolean, alt: Boolean, meta: Boolean, codePoint: Int, repeat: Boolean,
    ): Any = KeyEvent(
        key = Key(nativeKeyCode = vkCode, nativeKeyLocation = location),
        type = if (down) KeyEventType.KeyDown else KeyEventType.KeyUp,
        codePoint = codePoint,
        isCtrlPressed = ctrl, isMetaPressed = meta, isAltPressed = alt, isShiftPressed = shift,
        nativeEvent = Keystroke(typedChar = null, isRepeat = down && repeat),
    ).nativeKeyEvent

    /** The character a key produced: the only kind of event a text field inserts. */
    @JvmStatic
    fun typed(codePoint: Int, location: Int, shift: Boolean, ctrl: Boolean, alt: Boolean, meta: Boolean): Any = KeyEvent(
        key = Key(nativeKeyCode = 0, nativeKeyLocation = location),
        type = KeyEventType.Unknown,
        codePoint = codePoint,
        isCtrlPressed = ctrl, isMetaPressed = meta, isAltPressed = alt, isShiftPressed = shift,
        nativeEvent = Keystroke(typedChar = codePoint.toChar(), isRepeat = false),
    ).nativeKeyEvent

    /** Compose's own test (TextFieldKeyInput.desktop.kt), on [nativeEvent] instead of an AWT KEY_TYPED. */
    @JvmStatic
    fun isTyped(nativeEvent: Any?): Boolean {
        val char = (nativeEvent as? Keystroke)?.typedChar ?: return false
        val block = Character.UnicodeBlock.of(char)
        return !Character.isISOControl(char) && char != '\uFFFF' && block != null && block != Character.UnicodeBlock.SPECIALS
    }

    @JvmStatic
    fun isRepeat(nativeEvent: Any?): Boolean = (nativeEvent as? Keystroke)?.isRepeat == true

    /** Nucleus' rule for what a key inserts: no control characters, shortcuts, or Apple's function key codes. */
    @JvmStatic
    fun isPrintable(codePoint: Int, ctrl: Boolean, meta: Boolean): Boolean =
        codePoint >= 0x20 && codePoint != 0x7F && codePoint !in 0xF700..0xF8FF && !ctrl && !meta

    @JvmStatic
    fun sendTyped(scene: ComposeScene, codePoint: Int, shift: Boolean, ctrl: Boolean, alt: Boolean, meta: Boolean): Boolean =
        isPrintable(codePoint, ctrl, meta) && scene.sendKeyEvent(KeyEvent(typed(codePoint, 0, shift, ctrl, alt, meta)))

    /**
     * Nucleus' `dispatchNativeKeyEvent`, for the panels whose keys come straight from the system (menus of the
     * floating windows): preview, scene, then the character typed, then the fallback handler.
     */
    @JvmStatic
    fun dispatch(
        scene: ComposeScene, down: Boolean, vkCode: Int, location: Int, codePoint: Int, modifiers: Int, repeat: Boolean,
        onPreview: ((KeyEvent) -> Boolean)?, onKey: ((KeyEvent) -> Boolean)?,
    ) {
        val shift = modifiers and MOD_SHIFT != 0
        val ctrl = modifiers and MOD_CTRL != 0
        val alt = modifiers and MOD_ALT != 0
        val meta = modifiers and MOD_META != 0
        val event = KeyEvent(key(down, vkCode, location, shift, ctrl, alt, meta, codePoint, repeat))
        if (onPreview?.invoke(event) == true) return
        val consumed = scene.sendKeyEvent(event)
        if (down) sendTyped(scene, codePoint, shift, ctrl, alt, meta)
        if (!consumed) onKey?.invoke(event)
    }

    /** A drag or drop whose native event is the payload itself; [droppedPayload] reads it back. */
    @JvmStatic
    fun drag(x: Int, y: Int, payload: TaoDragAndDropPayload): DragAndDropEvent = DragAndDropEvent(
        action = DragAndDropTransferAction.Copy,
        nativeEvent = payload,
        positionInRootImpl = Offset(x.toFloat(), y.toFloat()),
    )

    // TaoNativeWireFormat's modifier bits, as the native side of Nucleus sends them.
    private const val MOD_SHIFT = 0x1
    private const val MOD_CTRL = 0x2
    private const val MOD_ALT = 0x4
    private const val MOD_META = 0x8
}

/** What was dropped, whether the event came through [AwtFreeInput] or, on the JVM, through Nucleus' AWT event. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
val DragAndDropEvent.droppedPayload: TaoDragAndDropPayload?
    get() = nativeEvent as? TaoDragAndDropPayload ?: taoPayload
