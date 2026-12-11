package com.alananasss.kittytune.core;

import androidx.compose.ui.platform.Clipboard;
import androidx.compose.ui.platform.ClipboardManager;
import dev.nucleusframework.window.tao.clipboard.TaoLinuxClipboard;
import dev.nucleusframework.window.tao.clipboard.TaoLinuxClipboardManager;
import dev.nucleusframework.window.tao.ffi.NativeTaoLinuxClipboardBridge;

/** Nucleus' GTK clipboards, which it only gives to the content of a window. In Java: they are internal to Kotlin. */
final class GtkClipboards {
    private GtkClipboards() {}

    static boolean isAvailable() {
        return NativeTaoLinuxClipboardBridge.INSTANCE.isAvailable();
    }

    static Clipboard clipboard(Clipboard fallback) {
        return new TaoLinuxClipboard(fallback);
    }

    static ClipboardManager manager(ClipboardManager fallback) {
        return new TaoLinuxClipboardManager(fallback);
    }
}
