package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.platform.ClipEntry;
import androidx.compose.ui.platform.Clipboard;
import androidx.compose.ui.platform.ClipboardManager;
import com.alananasss.kittytune.core.AwtFreePlatform;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import java.awt.datatransfer.Transferable;

/**
 * The clipboards Compose creates, without AWT, in the native image only.
 *
 * Every dialog, menu and popup is a scene layer of its own, where Compose provides LocalClipboard again from these
 * factories: what a window sets around its content does not reach them. Pasting in a dialog therefore asked AWT's
 * toolkit, whose native library is not shipped, and the app closed (issue #174). The whole class is replaced, so
 * that the lazy access to the toolkit is gone with it. java.awt.datatransfer is plain Java, apart from AWT.
 */
@TargetClass(className = "androidx.compose.ui.platform.PlatformClipboard_desktopKt")
@Substitute
final class Target_androidx_compose_ui_platform_PlatformClipboard_desktopKt {

    @Substitute
    public static Clipboard createPlatformClipboard() {
        return AwtFreePlatform.INSTANCE.createClipboard();
    }

    @Substitute
    public static ClipboardManager createPlatformClipboardManager() {
        return AwtFreePlatform.INSTANCE.createClipboardManager();
    }

    @Substitute
    public static Transferable getAsAwtTransferable(ClipEntry entry) {
        Object content = entry.getNativeClipEntry();
        return content instanceof Transferable ? (Transferable) content : null;
    }

    /** Asked whether there is something to paste, on every right click in a text field. */
    @Substitute
    public static java.awt.datatransfer.Clipboard getAwtClipboard(Clipboard clipboard) {
        return AwtFreePlatform.INSTANCE.getClipboardView();
    }
}
