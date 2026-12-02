package com.alananasss.kittytune.ui.common

import com.alananasss.kittytune.core.removeNativeCaption
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.WindowState
import dev.nucleusframework.application.DecoratedWindow
import dev.nucleusframework.application.NucleusWindow

/** What the content of a [FloatingComposeWindow] gets: its own native window. */
interface FloatingWindowScope {
    val window: NucleusWindow
}

/**
 * A borderless window of the app's own: the mini player, the Kitty pet, the mini player's settings.
 *
 * A Nucleus window (Tao): per-pixel transparency through the compositor (DirectComposition, CoreAnimation,
 * ARGB visuals / Wayland), no taskbar button nor Alt+Tab entry, and nothing of AWT. On Windows the window
 * region is applied by [com.alananasss.kittytune.core.KeepRoundedRegion] when compatibility mode makes it
 * opaque.
 */
@Composable
internal fun FloatingComposeWindow(
    onCloseRequest: () -> Unit,
    state: WindowState,
    title: String,
    transparent: Boolean,
    resizable: Boolean,
    visible: Boolean = true,
    alwaysOnTop: Boolean = false,
    closeOnEscape: Boolean = false,
    focusable: Boolean = true,
    content: @Composable FloatingWindowScope.() -> Unit,
) {
    val currentClose by rememberUpdatedState(onCloseRequest)
    DecoratedWindow(
        onCloseRequest = onCloseRequest,
        state = state,
        visible = visible,
        title = title,
        resizable = resizable,
        focusable = focusable,
        alwaysOnTop = alwaysOnTop,
        undecorated = true,
        hiddenFromDock = true,
        transparent = transparent,
        onKeyEvent = { event ->
            if (closeOnEscape && event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                currentClose()
                true
            } else {
                false
            }
        },
    ) {
        val native = nucleusWindow
        // Borderless: no native caption for Windows to flash when the window is clicked or dragged. Tao may set
        // the styles again when it shows the window, hence a few passes on each show.
        androidx.compose.runtime.LaunchedEffect(native, visible) {
            repeat(4) {
                native.removeNativeCaption()
                kotlinx.coroutines.delay(150)
            }
        }
        val scope = androidx.compose.runtime.remember(native) {
            object : FloatingWindowScope {
                override val window: NucleusWindow = native
            }
        }
        com.alananasss.kittytune.core.ProvideAwtFreePlatform { scope.content() }
    }
}
