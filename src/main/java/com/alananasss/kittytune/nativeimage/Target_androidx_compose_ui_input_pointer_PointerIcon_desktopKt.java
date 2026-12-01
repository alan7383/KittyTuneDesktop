package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.input.pointer.PointerIcon;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import dev.nucleusframework.window.tao.TaoCursorIcon;
import dev.nucleusframework.window.tao.TaoPointerIcon;

/**
 * Compose's standard cursors, without AWT, in the native image only.
 *
 * On desktop, Compose builds PointerIcon.Default, Crosshair, Text and Hand as AwtCursor(java.awt.Cursor(...)) in
 * this class's static initialiser, and creating a java.awt.Cursor loads AWT's native library. Every text field and
 * every clickable reaches these, so AWT was loaded at start-up even though Nucleus draws its windows with Tao and
 * maps each cursor back to a native one. The whole class is replaced (static initialiser included) so that the four
 * cursors are Nucleus' native ones from the start; nothing else changes for the code that uses them.
 */
@TargetClass(className = "androidx.compose.ui.input.pointer.PointerIcon_desktopKt")
@Substitute
final class Target_androidx_compose_ui_input_pointer_PointerIcon_desktopKt {

    private static final PointerIcon DEFAULT = new TaoPointerIcon(TaoCursorIcon.DEFAULT);
    private static final PointerIcon CROSSHAIR = new TaoPointerIcon(TaoCursorIcon.CROSSHAIR);
    private static final PointerIcon TEXT = new TaoPointerIcon(TaoCursorIcon.TEXT);
    private static final PointerIcon HAND = new TaoPointerIcon(TaoCursorIcon.HAND);

    @Substitute
    public static PointerIcon PointerIcon(java.awt.Cursor cursor) {
        return new androidx.compose.ui.input.pointer.AwtCursor(cursor);
    }

    @Substitute
    public static PointerIcon getPointerIconDefault() {
        return DEFAULT;
    }

    @Substitute
    public static PointerIcon getPointerIconCrosshair() {
        return CROSSHAIR;
    }

    @Substitute
    public static PointerIcon getPointerIconText() {
        return TEXT;
    }

    @Substitute
    public static PointerIcon getPointerIconHand() {
        return HAND;
    }
}
