package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.input.key.KeyEvent;
import androidx.compose.ui.scene.ComposeScene;
import com.alananasss.kittytune.core.AwtFreeInput;
import com.alananasss.kittytune.core.KeyboardLayout;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import dev.nucleusframework.window.tao.event.TaoKeyLinuxKt;
import dev.nucleusframework.window.tao.event.TaoKeyMacKt;
import kotlin.Pair;
import kotlin.jvm.functions.Function1;

/**
 * Key events without a java.awt.event.KeyEvent, in the native image only: see AwtFreeInput.
 *
 * The whole file is replaced, not only the two functions that build events: its static initialiser creates the
 * java.awt.Component that every AWT key event needs as its source. Compare with Nucleus' TaoSyntheticKey.kt at each
 * upgrade; a function it gains and this lacks fails the image build, so nothing can go missing quietly.
 */
@TargetClass(className = "dev.nucleusframework.window.tao.event.TaoSyntheticKeyKt")
@Substitute
final class Target_dev_nucleusframework_window_tao_event_TaoSyntheticKeyKt {

    private static final int KEY_DOWN = 1; // TaoNativeWireFormat
    private static final int LOCATION_STANDARD = 1; // java.awt.event.KeyEvent.KEY_LOCATION_STANDARD

    @Substitute
    public static Object taoKeyEvent(boolean keyDown, int vkCode, int keyLocation, boolean isShift, boolean isCtrl,
                                     boolean isAlt, boolean isMeta, int codePoint, boolean isRepeat) {
        // Windows hand their keys over by position; dispatchNativeKeyEvent below gets them already named.
        return AwtFreeInput.key(keyDown, KeyboardLayout.translate(vkCode), keyLocation, isShift, isCtrl, isAlt, isMeta, codePoint, isRepeat);
    }

    @Substitute
    public static Object taoKeyEvent$default(boolean keyDown, int vkCode, int keyLocation, boolean isShift, boolean isCtrl,
                                             boolean isAlt, boolean isMeta, int codePoint, boolean isRepeat, int defaults, Object marker) {
        return taoKeyEvent(keyDown, vkCode, keyLocation, isShift, isCtrl, isAlt, isMeta, codePoint, (defaults & 0x100) == 0 && isRepeat);
    }

    @Substitute
    public static Object taoTypedKeyEvent(int codePoint, int keyLocation, boolean isShift, boolean isCtrl, boolean isAlt, boolean isMeta) {
        return AwtFreeInput.typed(codePoint, keyLocation, isShift, isCtrl, isAlt, isMeta);
    }

    @Substitute
    public static boolean dispatchSyntheticKeyTyped(ComposeScene scene, int codePoint, boolean isShift, boolean isCtrl, boolean isAlt, boolean isMeta) {
        return AwtFreeInput.sendTyped(scene, codePoint, isShift, isCtrl, isAlt, isMeta);
    }

    @Substitute
    public static void dispatchNativeKeyEvent(ComposeScene scene, int type, int vkCode, int codePoint, int modifiers, boolean isRepeat,
                                              Function1<? super KeyEvent, Boolean> onPreviewKeyEvent, Function1<? super KeyEvent, Boolean> onKeyEvent) {
        String os = System.getProperty("os.name", "").toLowerCase();
        int key = vkCode;
        int location = LOCATION_STANDARD;
        if (!os.contains("win") || os.contains("darwin")) {
            Pair<Integer, Integer> translated = os.contains("mac") || os.contains("darwin")
                ? TaoKeyMacKt.macNativeKeyToAwt(vkCode, codePoint)
                : TaoKeyLinuxKt.linuxNativeKeyToAwt(vkCode, codePoint);
            key = translated.getFirst();
            location = translated.getSecond();
        }
        AwtFreeInput.dispatch(scene, type == KEY_DOWN, key, location, codePoint, modifiers, isRepeat, onPreviewKeyEvent, onKeyEvent);
    }

    @Substitute
    public static void dispatchNativeKeyEvent$default(ComposeScene scene, int type, int vkCode, int codePoint, int modifiers, boolean isRepeat,
                                                      Function1<? super KeyEvent, Boolean> onPreviewKeyEvent, Function1<? super KeyEvent, Boolean> onKeyEvent,
                                                      int defaults, Object marker) {
        dispatchNativeKeyEvent(scene, type, vkCode, codePoint, modifiers, (defaults & 0x10) == 0 && isRepeat,
            (defaults & 0x20) == 0 ? onPreviewKeyEvent : null, (defaults & 0x40) == 0 ? onKeyEvent : null);
    }

    @Substitute
    public static boolean isPrintableTextInput(int codePoint, boolean isCtrl, boolean isMeta) {
        return AwtFreeInput.isPrintable(codePoint, isCtrl, isMeta);
    }
}
