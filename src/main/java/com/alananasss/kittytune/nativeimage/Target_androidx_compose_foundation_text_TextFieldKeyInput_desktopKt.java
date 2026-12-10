package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.input.key.InternalKeyEvent;
import com.alananasss.kittytune.core.AwtFreeInput;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.oracle.svm.core.annotate.TargetElement;

/** Compose asks an AWT KEY_TYPED event whether a key types text; this asks AwtFreeInput's, in the native image only. */
@TargetClass(className = "androidx.compose.foundation.text.TextFieldKeyInput_desktopKt")
final class Target_androidx_compose_foundation_text_TextFieldKeyInput_desktopKt {

    @Substitute
    @TargetElement(name = "isTypedEvent-ZmokQxo")
    public static boolean isTypedEvent(Object event) {
        return event instanceof InternalKeyEvent && AwtFreeInput.isTyped(((InternalKeyEvent) event).getNativeEvent());
    }
}
