package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import io.github.vinceglb.filekit.dialogs.platform.PlatformFilePicker;
import io.github.vinceglb.filekit.dialogs.platform.mac.MacOSFilePicker;
import io.github.vinceglb.filekit.dialogs.platform.windows.WindowsFilePicker;
import org.graalvm.nativeimage.Platform;

/**
 * Selects only the current OS's native FileKit dialog backend on Windows and macOS so
 * SwingFilePicker (JFileChooser/LookAndFeel/AccessBridge), AwtFilePicker, and XdgFilePicker
 * are unreachable in those native executables.
 */
@TargetClass(
    className = "io.github.vinceglb.filekit.dialogs.platform.PlatformFilePicker$Companion",
    onlyWith = NativePlatforms.NotLinux.class
)
final class Target_io_github_vinceglb_filekit_dialogs_platform_PlatformFilePicker_Companion {

    @Substitute
    private PlatformFilePicker createPlatformFilePicker() {
        if (Platform.includedIn(Platform.WINDOWS.class)) {
            return new WindowsFilePicker();
        }
        return new MacOSFilePicker();
    }
}
