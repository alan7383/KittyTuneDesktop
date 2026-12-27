package com.alananasss.kittytune.nativeimage;

import java.util.function.BooleanSupplier;
import org.graalvm.nativeimage.Platform;

/** Target-OS predicates for conditional GraalVM native-image substitutions. */
final class NativePlatforms {
    private NativePlatforms() {}

    static final class OnlyWindows implements BooleanSupplier {
        @Override
        public boolean getAsBoolean() {
            return Platform.includedIn(Platform.WINDOWS.class);
        }
    }

    static final class OnlyLinux implements BooleanSupplier {
        @Override
        public boolean getAsBoolean() {
            return Platform.includedIn(Platform.LINUX.class);
        }
    }

    static final class NotLinux implements BooleanSupplier {
        @Override
        public boolean getAsBoolean() {
            return !Platform.includedIn(Platform.LINUX.class);
        }
    }
}
