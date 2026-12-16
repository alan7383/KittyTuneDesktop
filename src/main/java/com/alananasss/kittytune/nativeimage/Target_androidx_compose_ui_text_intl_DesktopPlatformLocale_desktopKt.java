package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.text.intl.Locale;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;

/** Matches OpenJDK ComponentOrientation.getOrientation(Locale) without pulling java.awt. */
@TargetClass(className = "androidx.compose.ui.text.intl.DesktopPlatformLocale_desktopKt")
final class Target_androidx_compose_ui_text_intl_DesktopPlatformLocale_desktopKt {

    @Substitute
    public static boolean isRtl(Locale locale) {
        String lang = locale.getPlatformLocale().getLanguage();
        return "ar".equals(lang) || "fa".equals(lang) || "he".equals(lang)
            || "iw".equals(lang) || "ji".equals(lang) || "ur".equals(lang)
            || "yi".equals(lang);
    }
}
