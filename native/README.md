# KittyTune as a GraalVM native image

KittyTune ships as a GraalVM native executable on Windows, Linux and macOS. No package carries a Java runtime.
The windows are Nucleus/Tao windows (no AWT window, native Wayland on Linux), and the Nucleus Gradle plugin builds
and packages the image. `./gradlew run` still starts a JVM: that is the development loop, not what ships.

## Status

| | Windows | Linux | macOS |
|---|---|---|---|
| Image builds | yes (local + CI) | yes (local; CI job written) | CI job written, not run yet |
| App tested | yes | yes (CachyOS Wayland / Hyprland) | no |
| Own tracing session | `config/trace-windows` | `config/trace-linux` | to record |

Windows, measured with `tools/windows/memrun.ps1` (guest profile, playing `rain.mp3`, Task Manager "Memory"):

| | AWT native (`a7f7bd92`) | Nucleus native |
|---|---|---|
| Playing, window open | 150 MB | 146–147 MB |
| Playing, closed to the tray | 14 MB | 15 MB |

Committed memory is higher with Nucleus (511 MB vs 427 MB open, 489 MB vs 309 MB in the tray). In the tray the
window is destroyed, but Nucleus keeps its process-wide ANGLE/Direct3D 11 context, about 56 MB of reserved GPU
memory, with no API to release it. Those pages are not resident.

Linux (CachyOS Wayland / Hyprland, Nucleus native, guest profile, playing `rain.mp3`, `/proc/<pid>/smaps_rollup`):

| | `Private_Dirty` | `RSS` | `PSS` |
|---|---|---|---|
| Playing, window open | 153 MB | 447 MB | 345 MB |
| Playing, closed to the tray (`>35 s`) | 131 MB | 423 MB | 322 MB |

The drop when closed to the tray (~22 MB `Private_Dirty`, ~24 MB `RSS`, ~23 MB `PSS`) matches Windows' committed memory
drop (511 → 489 MB): the main window is disposed and trimmed, while playback, the GraalVM heap (`-Xmx384m` on Linux)
and the process-wide EGL/Mesa context remain live. FFmpeg, JavaCPP, TensorFlow Lite, ONNX Runtime and JNA shared
libraries are extracted beside the `KittyTune` executable (`278 MiB`) by `prepareLinuxExternalNatives` instead of
being embedded as `byte[]` resources in the image heap (bringing `KittyTune` down from `379 MiB`). The larger `RSS`
difference vs Windows' Task Manager figure (131 MB vs 15 MB) is twofold: Linux still accounts ~175–176 MB of
discardable clean file-backed pages from mapping `KittyTune` and its shared `.so` libraries as `Private_Clean`, and
Linux has no equivalent of Windows' `SetProcessWorkingSetSize(-1, -1, -1)` standby eviction to force untouched dirty
pages out of RAM without swap pressure (`WorkingSet.trimSoon` re-runs `NativeMemoryManager.trim()` 8 s after GC on
Linux instead).

## Building

Requirements on every system:
- a JDK 21+ to run Gradle (the plugin downloads GraalVM CE for the image itself);
- Python 3 (`native/generators`, run by `generateGraalvmExtraMetadata`);
- Node.js (the installers are built by electron-builder through the plugin);
- the platform toolchain: Visual Studio Build Tools with C++ on Windows, Xcode command line tools on macOS,
  GCC + zlib + patchelf and the GTK/D-Bus/X11 headers on Linux (see `.github/workflows/build-installers.yml`).

| | App folder | Installers |
|---|---|---|
| Windows | `createGraalvmNativeDistributable`, `zipWindowsPortable` | `packageGraalvmMsi` |
| Linux | `createGraalvmNativeDistributable` | `packageGraalvmDeb`, `packageGraalvmRpm` (Arch + AppImage: CI) |
| macOS | `createGraalvmNativeDistributable` (Now Playing helper embedded) | `packageGraalvmDmg` |

The app folder is `build/compose/binaries/[<version>/]main/graalvm-app/KittyTune` on Windows, `kitty-tune` on Linux,
and `KittyTune.app` on macOS.
Fast iteration: `-PgraalQuick=true` (`-Ob`). Reporting of every missing registration, even swallowed ones:
`-PgraalDiag=true`.

## Configuration of the image

- `config/trace-windows`: the tracing agent's output (`nativeImageConfigBaseDir`), applied on every system: the app's
  own reflection, Gson and the libraries are the same everywhere, and entries for classes another JDK lacks are
  skipped.
- `config/trace-linux`: tracing session recorded on Linux (reflection, D-Bus service loaders and
  `javacpp/properties/linux-x86_64.properties`; `.so` libraries for FFmpeg/JavaCPP/ONNX/TFLite/JNA are kept external
  beside the binary via `prepareLinuxExternalNatives` rather than embedded as image resources), added to Linux builds
  alongside `config/trace-windows`.
- `config/static/*`: hand-written. `config-dbus` registers dbus-java for Linux (interfaces, signals, types, the bus
  proxies, the JNI of `UnixSystem` used by EXTERNAL authentication); `config-nucleus`, `config-gson`, `config-net`.
- `generators/*` (run by the build): every app class for reflection, JNA proxies/structures across all jars, and
  library classes loaded by name.
- `core/NativeRuntime.kt` points the libraries at the executable's folder (`bin/`, `lib/`, `Contents/Resources`)
  and applies the former launcher options; `core/AppLocation.kt` is where the installation is found (updates,
  protocol handlers, launcher icons, the macOS bundle).

A missing registration usually shows up as a feature that silently does nothing (the app wraps native calls in
`runCatching`). On a new system, record a trace and merge it:

```
./gradlew runWithNativeAgent -PdesktopOnly=true     # then use the app: playback, tray, MPRIS, file dialogs, …
```

## Linux: status and notes

Tested on CachyOS (native Wayland / Hyprland) in both JVM (`./gradlew run`) and GraalVM native image
(`build/compose/binaries/main/graalvm-app/kitty-tune/KittyTune`):

- **Working**:
  - Native Wayland windows: main window, mini player, Kitty pet (`230×210`, `resizable = false` on Linux so GTK/Wayland
    does not expand the utility window to max size on map), real fullscreen (`Escape` restores previous placement).
  - Floating menus (`FloatingMenuWindow`): standalone X11 panel through XWayland, placed under the pointer via
    Hyprland's IPC socket (`ScreenGeometry.pointerDp()`) on Wayland; falls back to a Wayland subsurface popup when no X
    server is available.
  - Audio playback: bundled FFmpeg 6.1.1 via JavaCPP (`NativeRuntime` enables `pathsFirst` only when `jniavutil` ships
    next to the executable, avoiding incompatible system `libavutil` on Linux).
  - Desktop integration over D-Bus (`dbus-java-transport-native-unixsocket`): MPRIS (`playerctl`), `StatusNotifierItem`
    tray and `DBusMenu` (`/StatusNotifierMenu`), system notifications (`TogetherJoinNotification` via
    `libnucleus_notification_linux.so`), and XDG portal file/folder pickers (`FileKit` round-trip verified).
  - Automated checks: `scripts/check-linux-dbus.py` passes both against the desktop watcher (`--playback`) and under
    `dbus-run-session -- xvfb-run -a ... --private-watcher`; `./gradlew headlessTest -PdesktopOnly=true` passes (480
    tests, 0 failures, 13 Windows/macOS-only skipped).
- **Remaining / quirks**:
  - Non-Hyprland Wayland compositors with XWayland still do not provide global pointer coordinates to
    `ScreenGeometry.pointerDp()`, so the XWayland floating menu panel falls back to window-relative coordinates there.
  - In the native image, Nucleus sets the Wayland `app_id` to `KittyTune` (from the binary name, instead of `kittytune`
    on the JVM; Quickshell still resolves `kittytune.desktop`) and the tray SNI `Id` to `ComposeNativeTrayApp-tray-1`.
  - Linux installers (`.deb`, `.rpm`, `.pkg.tar.zst`, `.AppImage`) and CI workflows remain to be run on GitHub Actions.
- Skiko is the same version as on the other systems (0.156.1); the old Linux pin (0.157, for AWT's GLX context) is gone.

## macOS: what to check first

- Tao runs the AppKit main thread; the menu bar, About and Preferences go through Nucleus' NSMenu bridge.
- Dock icon variants (`AppIconRuntime.MacDockIcon`, Objective-C runtime through JNA), the Now Playing helper in
  `Contents/Helpers`, `sc://` / `kittytune://` through `onDeepLink`, notifications (need the bundle: test the DMG).
- One DMG per architecture: an image runs on the architecture it was built on.

## Tools

`tools/windows`: `memrun.ps1` / `memmap.ps1` / `wsmap.ps1` measure memory (page-level private working set),
`ui.ps1` / `fullpass.ps1` drive a copied profile. They still contain the paths of the machine they were written on.

## Known oddity (not native-specific as far as checked)

Together: "Stop live session" turns the host into a listener of its own room, and "Stop listening" makes it host again.
