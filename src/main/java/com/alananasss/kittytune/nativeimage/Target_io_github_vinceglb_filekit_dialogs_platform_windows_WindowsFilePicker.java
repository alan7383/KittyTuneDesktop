package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent;
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent_jvmKt;
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings;

/** Avoids referencing JNA's java.awt.Window handle lookup when Nucleus passes raw Win32 HWNDs. */
@TargetClass(
    className = "io.github.vinceglb.filekit.dialogs.platform.windows.WindowsFilePicker",
    onlyWith = NativePlatforms.OnlyWindows.class
)
final class Target_io_github_vinceglb_filekit_dialogs_platform_windows_WindowsFilePicker {

    @Substitute
    private Long resolveWindowsDialogHandle(FileKitDialogSettings settings) {
        FileKitDialogParent parent = settings.getParent();
        if (parent == null) {
            return null;
        }
        return FileKitDialogParent_jvmKt.resolveWindowsHandle(parent, window -> 0L);
    }
}
