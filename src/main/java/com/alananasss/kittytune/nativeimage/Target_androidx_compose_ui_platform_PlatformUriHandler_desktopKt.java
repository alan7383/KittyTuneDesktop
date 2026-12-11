package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.platform.UriHandler;
import com.alananasss.kittytune.core.AppUriHandler;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;

/** Links opened from a dialog or a menu, without java.awt.Desktop: see the clipboard's substitution. */
@TargetClass(className = "androidx.compose.ui.platform.PlatformUriHandler_desktopKt")
final class Target_androidx_compose_ui_platform_PlatformUriHandler_desktopKt {

    @Substitute
    public static UriHandler createPlatformUriHandler() {
        return AppUriHandler.INSTANCE;
    }
}
