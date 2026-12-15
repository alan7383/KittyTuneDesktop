package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.oracle.svm.core.annotate.TargetElement;

/** Formats Compose Key debug text without invoking java.awt.event.KeyEvent.getKeyText. */
@TargetClass(className = "androidx.compose.ui.input.key.Key")
final class Target_androidx_compose_ui_input_key_Key {

    @Substitute
    @TargetElement(name = "toString-impl")
    public static String toStringImpl(long value) {
        return "Key code: " + (int) (value & 0xFFFFFFFFL);
    }
}
