package com.alananasss.kittytune.nativeimage;

import java.util.concurrent.TimeUnit;

/** Delays that no run of the app will see the end of. */
final class NeverDue {
    private static final long TEN_YEARS_IN_DAYS = 3650;

    static final Runnable NOTHING = () -> { };

    private NeverDue() {
    }

    static boolean isNever(long delay, TimeUnit unit) {
        return unit.toDays(delay) >= TEN_YEARS_IN_DAYS;
    }
}
