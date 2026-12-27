package com.alananasss.kittytune.nativeimage;

import androidx.compose.ui.text.font.Font;
import androidx.compose.ui.text.platform.FileFont;
import androidx.compose.ui.text.platform.LoadedFont;
import androidx.compose.ui.text.platform.PlatformFont;
import androidx.compose.ui.text.platform.PlatformFont_skikoKt;
import androidx.compose.ui.text.platform.ResourceFont;
import com.alananasss.kittytune.ui.theme.SharedTypefaces;
import com.oracle.svm.core.annotate.Alias;
import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.jetbrains.skia.Typeface;

/**
 * Compose opens a font file again for every weight and variation asked of it, and Skia maps the whole file each
 * time: the bundled 16 MB font ended up mapped nine times, each copy counted in full. Here a file is opened once
 * and every weight is a variation of that typeface. The rest is what Compose does.
 */
@TargetClass(className = "androidx.compose.ui.text.platform.DesktopFont_desktopKt", onlyWith = NativePlatforms.OnlyLinux.class)
final class Target_androidx_compose_ui_text_platform_DesktopFont_desktopKt {

    @Alias
    private static native Typeface typefaceResource(String name);

    @Substitute
    public static Typeface loadTypeface(Font font) {
        if (!(font instanceof PlatformFont platformFont)) {
            throw new IllegalArgumentException("Unsupported font type: " + font);
        }
        Typeface typeface;
        if (font instanceof ResourceFont resource) {
            typeface = typefaceResource(resource.getName());
        } else if (font instanceof FileFont file) {
            typeface = SharedTypefaces.fromFile(file.getFile());
        } else if (font instanceof LoadedFont loaded) {
            typeface = SharedTypefaces.fromBytes(loaded.getData());
        } else {
            typeface = SharedTypefaces.fromSystem(platformFont.getIdentity(), font);
        }
        if (typeface == null) typeface = SharedTypefaces.legacy(platformFont.getIdentity(), font);
        return PlatformFont_skikoKt.cloneWithVariationSettings(typeface, platformFont.getVariationSettings());
    }
}
