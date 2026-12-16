package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.input.pointer.PointerEvent;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import com.oracle.svm.core.annotate.TargetElement;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;

/**
 * Nucleus/Tao delivers AwtFreeInput and AwtFreeScroll events (never java.awt.event.* objects),
 * so returning null folds DesktopScrollable and AWT event branches out of the native image.
 */
@TargetClass(className = "androidx.compose.ui.awt.AwtEvents_desktopKt")
final class Target_androidx_compose_ui_awt_AwtEvents_desktopKt {

    @Substitute
    public static MouseEvent getAwtEventOrNull(PointerEvent event) {
        return null;
    }

    @Substitute
    @TargetElement(name = "getAwtEventOrNull-ZmokQxo")
    public static KeyEvent getAwtKeyEventOrNull(Object event) {
        return null;
    }
}
