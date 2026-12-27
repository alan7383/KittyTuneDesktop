# KittyTune as a GraalVM native image

KittyTune ships as a GraalVM native executable on Windows, Linux and macOS. No package carries a Java runtime.
The windows are Nucleus/Tao windows (no AWT window, native Wayland on Linux), and the Nucleus Gradle plugin builds
and packages the image. `./gradlew run` still starts a JVM: that is the development loop, not what ships.

## Status

| | Windows | Linux | macOS |
|---|---|---|---|
| Image builds | yes (local + CI) | yes (local; CI job written) | yes (local + CI) |
| App tested | yes | yes (CachyOS Wayland / Hyprland) | partial (x86_64 non-Metal runtime verified on VM; Metal UI pending physical Mac) |
| Own tracing session | `config/trace-windows` | `config/trace-linux` | `config/trace-macos` |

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
being embedded as `byte[]` resources in the image heap (bringing `KittyTune` down from `379 MiB`).

System monitors on Linux charge an app for its private memory plus every page of its executable and libraries it has
touched (Mission Center: `RssAnon + RssShmem + RssFile / average sharing`), where Windows' Task Manager counts private
pages only. `core/LinuxWorkingSet.kt` is the counterpart of `SetProcessWorkingSetSize`: once after startup, then at
most once a minute while another app has the focus and when closed to the tray, it drops the clean pages of the
executable and of libraries that are never unloaded (`MADV_DONTNEED`). They stay in the system's file cache and come
back in minor faults. A mapping holding any `Anonymous` or `Swap` page (relocations) is never touched: its contents
exist nowhere else.

Each time the app is left for another one, `core/StartupTrim.kt` also lets go of what it keeps in case the user goes
back (covers off screen, playlists that are on disk, older profiles, Skia's glyphs), on every system.
`core/SharedStrings.kt` makes equal strings of SoundCloud's answers one object: about half of the 20 MB of strings of a
browsing session were copies.

Two things depend on the Serial GC. The young generation goes down to about 4 MB while the app is left
(`NativeHeapTuning.shrinkYoungGeneration`), through `MaximumYoungGenerationSizePercent`: `MaxNewSize` is refused once the
app runs and takes precedence, so the Linux build must not set it. And covers pushed out of the image cache are native
memory the collector does not see: with the window in use, a collection (35 to 90 ms) runs as soon as nothing moves
(`waitForStill`: little allocated, under a quarter of a core, no synced lyrics nor full player on screen) and 10 MB have
piled up, 20 s apart at least. The image cache goes down to 12 MB at the same time: a page gone back to is complete as
soon as before (293 to 296 ms after the click, 293 to 309 ms with the full cache). While something keeps moving, it waits
for 40 MB and two minutes. `MaxHeapFree` keeps the collector from holding on to more than 8 MB of empty chunks.

A track served as one MP3 file rather than in segments (long mixes, mostly) is read at the speed it plays, and OkHttp
kept up to 16 MB of it in the heap, its HTTP/2 window, which it does not let us set. `audio/SpooledStream.kt` receives as
much, into a file used as a ring.

Same guest session (a library of 4,900 likes, music playing, 16 artist pages opened, then left; CachyOS, KDE Wayland,
Mission Center's formula, averaged over a minute): 366 MB with 2.3.0, 167 MB now; private memory 158 MB and 104 MB, at the
same CPU use. A build only trims a window that has lost the focus: compare builds with another window in front.

`pageOut`, there too, is what gets the tray down to a few MB on Windows: once the window is put away or left for another
app, private memory that is not in use goes to swap (`MADV_PAGEOUT`), and again a minute later if playing has brought
more than 24 MB back. Only when all swap is compressed memory (zram, zswap; the default on Fedora and CachyOS): read back
from a disk, it could be heard. Elsewhere this step is skipped. The memory is compressed, not gone: monitors count it as
swap. Signed in, a queue of 345 streamed tracks playing, seven rounds of browsing and closing to the tray: 491 MB in the
tray with 2.3.0, 75 MB now, 11 MB of it private.

What is really freed, rather than moved to swap:
- Widevine is loaded as soon as the app has to know whether protected tracks can play, and its 57 MB of static data stayed
  for the whole run. 20 s after the last protected track the module is unloaded, and it takes 2 ms to have it back. It
  leaves thread-local data with a destructor of its own on every thread that runs its code, so only one thread does, which
  ends before the module goes. RAM and swap, window open, 34 s after a protected track: 183 MB before, 103 MB now;
- GTK's two window buffers (34 MB for a maximised window on a high density screen) are erased while the app is left, and
  GTK draws them again when it is back;
- laid out texts and glyphs, idle HTTP connections, SQLite's page cache, and once the window is gone the profiles kept
  for "back". The loudness meter keeps its 3 s window in floats, half the size, for the same readings to 0.000001 LU.

Counting RAM and swap, so that moving memory gains nothing, in the tray with that queue playing: 88 MB with 2.3.0 and
70 MB now when nothing was browsed, 114 and 84 MB after three rounds of browsing. Compare builds with that sum.

Skia, OpenSSL and Mesa clean up in `exit()` while other threads still run: quitting while a track was being cached crashed
(7 times out of 9 when provoked). On Linux the process now leaves without that cleanup, after the app's own hooks.

Closing to the tray destroys the window after 20 s, but each one stayed in memory whole: Compose's `RectManager` leaves a
task due in 146 years in Nucleus' `DelayScheduler`, which held it. `nativeimage/` replaces what such a task runs with
nothing. Six rounds of closing and opening again: the Java heap in the tray went from 23 to 43 MB before, and stays under
20 MB now.

Two more Linux-only costs are avoided there and in `nativeimage/`:
- with transparent huge pages set to `always` (CachyOS, Arch), touching one byte commits 2 MB: large anonymous mappings
  are marked `MADV_NOHUGEPAGE` (not `prctl`, which child processes inherit). The 59 MB of static data Widevine adds with
  a protected track are not a case of this, it writes to nearly all of them;
- Compose maps a font file again for each weight, nine times 16 MB; `SharedTypefaces` opens it once.

macOS Intel (`x86_64`, macOS 15.8.3 VM without Metal GPU, `prepareMacExternalNatives` + `-Xmx384m`):

| | Before (`46324402100` CI DMG) | After (local optimized build) |
|---|---|---|
| `KittyTune` Mach-O binary (`image heap` / `resources`) | `443.19 MB` (`265.81 MB` / `3 123`) | `373.05 MB` (`196.15 MB` / `2 477`) |
| `.dmg` installer size | `172.92 MB` | `173.39 MB` |
| Startup to `PlayerViewModel` (`startup.log`) | `3.19 s` cold / `0.60–0.84 s` warm | `0.34 s` cold / `0.19–0.20 s` warm |
| Native bootstrap `phys_footprint` (`RSS`) | `71 MB` (`149.6 MB`) | `49 MB` (`120.3 MB`) |

Externalizing FFmpeg, JavaCPP, TensorFlow Lite, ONNX Runtime (arm64, excluding `.dSYM` debug bundles), Skiko, Nucleus
and JNA `.dylib`/`.jnilib` libraries alongside `KittyTune` inside `Contents/MacOS/` (plus placing `libsqlitejdbc.dylib`
and `libjnidispatch.jnilib` there so `NativeRuntime` bypasses `$TMPDIR` unpacking) removes ~70 MB from the image heap on
`x86_64` and cuts warm startup to `< 200 ms` up to `PlayerViewModel` (with Skia-based `AppIconRuntime`/`IconEncoders`
also eliminating the ~70 duplicate Objective-C AWT class warnings at launch). Headless JVM audio/DSP profiling on CoreAudio
(`BlackHole 2ch` virtual output) measured `0.0–0.1%` CPU (`100 MB` footprint) idle paused, `0.8–1.6%` CPU (`107 MB`)
playing local MP3 + `LiveBeatTracker` + LUFS DSP, `2.5–4.8%` CPU (`107 MB`) with `TimeStretcher` + effects, and
`0.6–1.2%` CPU (`122 MB`) streaming local HTTP HLS/AAC via FFmpeg. Note that interactive Metal window rendering, tray
clicks, `NativeMenuBar`, and tray memory drop (`malloc_zone_pressure_relief`) require a physical Mac with Metal and
could not be run on the no-GPU VM (`MTLCopyAllDevices count=0`).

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

For memory-constrained builders, `-PgraalBuildHeap=8g -PgraalBuildThreads=2` limits the native-image compiler.
These options do not change the application's heap limit or runtime thread count. Linux CI also uses
`-Pkotlin.compiler.execution.strategy=in-process --no-daemon` so a separate Kotlin daemon does not remain
resident when native-image starts.

## Configuration of the image

- `config/trace-windows`: the tracing agent's output (`nativeImageConfigBaseDir`), applied on every system: the app's
  own reflection, Gson and the libraries are the same everywhere, and entries for classes another JDK lacks are
  skipped.
- `config/trace-linux`: tracing session recorded on Linux (reflection, D-Bus service loaders and
  `javacpp/properties/linux-x86_64.properties`; `.so` libraries for FFmpeg/JavaCPP/ONNX/TFLite/JNA are kept external
  beside the binary via `prepareLinuxExternalNatives` rather than embedded as image resources), added to Linux builds
  alongside `config/trace-windows`.
- `config/trace-macos`: tracing session recorded on macOS Intel with Liberica NIK 25 (reflection including JavaCPP
  `chrono.*` and TensorFlow Lite, `NativeMetalBridge` / `NativeMenuBar`, `AppleProvider`, and
  `javacpp/properties/macosx-{x86_64,arm64}.properties`; `.dylib`/`.jnilib` libraries for FFmpeg/JavaCPP/TFLite/ONNX/JNA
  are externalized into `Contents/MacOS/` via `prepareMacExternalNatives` with `@loader_path` rpath + ad-hoc codesign),
  added to macOS builds alongside `config/trace-windows`.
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

## macOS: status and notes

- **Verified (`macOS 15.8.3`, `x86_64` VM without Metal GPU + BlackHole 2ch CoreAudio)**:
  - Bundled structure: `Contents/MacOS/KittyTune` (`373.05 MB`), externalized FFmpeg/JavaCPP/TFLite/JNA/SQLite libraries in
    `Contents/MacOS/` with `@loader_path` rpaths, `Contents/Helpers/KittyTune-NowPlaying-Helper.app` (`minos 12.0`),
    `CFBundleURLTypes` (`sc`, `kittytune`), ad-hoc `codesign --verify --deep --strict` valid.
  - Runtime non-Metal paths verified: JavaSound CoreAudio output (`BlackHole 2ch`), FFmpeg MP3 & HTTP HLS/AAC decoding,
    `TimeStretcher`, `LiveBeatTracker`, `libkittytune_audio_dsp.dylib`, SQLite DB, `TFLite` 2.21.0 (`macosx-x86_64`),
    graceful `OnnxHelper.isNativeRuntimeAvailable()` fallback to TFLite (since `onnxruntime` 1.31.1 omits `osx-x64`),
    Skia icon loading/Dock/ICNS encoding without AWT initialization, `NativeMemoryManager.trim()` (`malloc_zone_pressure_relief`),
    and `ScreenGeometry.pointerDp()` (`CGEventGetLocation`).
  - `./gradlew headlessTest -PdesktopOnly=true` passes cleanly on macOS.
- **Pending on a physical Metal Mac (`Intel` & `Apple Silicon`)**:
  - Nucleus `TaoComposeSceneHost` renders exclusively via Metal (`CAMetalLayer`, no software fallback) and fails on a
    headless/no-GPU VM (`MTLCopyAllDevices count=0`). Verify window open/resize/fullscreen (`Escape`), mini player,
    `PetDesktopWindow`, `FloatingMenuWindow`, `NativeMenuBar` (`Cmd+,` / `Cmd+Q`), tray menu, `MacDockIcon` live
    switching, `FileKit` dialogs, `CaptureGraphicsInUseEffect` (`TaoMetalRenderContext` GPU name), `arm64` build + ONNX
    Runtime, and Metal tray memory drop (`WorkingSet.trimSoon`).
  - One DMG per architecture: an image runs on the architecture it was built on.

## Tools

`tools/windows`: `memrun.ps1` / `memmap.ps1` / `wsmap.ps1` measure memory (page-level private working set),
`ui.ps1` / `fullpass.ps1` drive a copied profile. They still contain the paths of the machine they were written on.

## Known oddity (not native-specific as far as checked)

Together: "Stop live session" turns the host into a listener of its own room, and "Stop listening" makes it host again.

## Linux CI build memory

The full ARM Native Image build exhausted an 8 GiB builder heap after prolonged GC.
The Linux package checks now use a 10 GiB builder heap and four threads. Tests and
Kotlin compilation finish in their own Gradle invocation first; the packaging
invocation limits Gradle to 512 MiB so compiler memory is released before Native
Image starts. These settings affect build processes only, not the app's runtime
heap or audio processing.

## Formatting locales

Native builds include the eight app languages plus Italian, Japanese, Arabic and
Chinese for system-default formatting, plus the Egyptian Arabic regional variant
for its decimal separator. This is a bounded list, not IncludeAllLocales.
Other system locales retain the JDK/native-image fallback behavior.

The macOS package check runs tests and native packaging in separate Gradle processes.
Packaging limits Gradle to a 512 MiB heap so the Kotlin compiler heap is not retained
while Native Image uses GraalVM's CI default memory budget (~75% of runner RAM).
These limits do not change the application's runtime memory settings.
