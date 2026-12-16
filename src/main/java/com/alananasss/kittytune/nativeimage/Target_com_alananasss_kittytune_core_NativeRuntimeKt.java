package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import org.graalvm.nativeimage.Platform;

/** Constant-folds Linux-only runtime gates (such as MPRIS over D-Bus) at native-image analysis time. */
@TargetClass(className = "com.alananasss.kittytune.core.NativeRuntimeKt")
final class Target_com_alananasss_kittytune_core_NativeRuntimeKt {

    @Substitute
    public static boolean isLinuxPlatform() {
        return Platform.includedIn(Platform.LINUX.class);
    }
}
