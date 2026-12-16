package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;

/**
 * Eliminates TaoLinuxClipboard / GtkClipboardTransferable (and its javax.imageio dependency)
 * on Windows and macOS native builds, where Linux GTK clipboards do not exist.
 */
@TargetClass(
    className = "dev.nucleusframework.window.tao.ffi.NativeTaoLinuxClipboardBridge",
    onlyWith = NativePlatforms.NotLinux.class
)
final class Target_dev_nucleusframework_window_tao_ffi_NativeTaoLinuxClipboardBridge {

    @Substitute
    public boolean isLoaded() {
        return false;
    }

    @Substitute
    public boolean isAvailable() {
        return false;
    }
}
