package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.input.key.InternalKeyEvent;
import com.alananasss.kittytune.core.AwtFreeInput;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.oracle.svm.core.annotate.TargetElement;

/** Reads the auto-repeat flag where AwtFreeInput puts it. The suffix is Kotlin's inline-class mangling. */
@TargetClass(className = "dev.nucleusframework.window.tao.KeyEventRepeatKt")
final class Target_dev_nucleusframework_window_tao_KeyEventRepeatKt {

    @Substitute
    @TargetElement(name = "isRepeat-ZmokQxo")
    public static boolean isRepeat(Object event) {
        return event instanceof InternalKeyEvent && AwtFreeInput.isRepeat(((InternalKeyEvent) event).getNativeEvent());
    }
}
