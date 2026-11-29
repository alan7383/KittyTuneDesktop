# KittyTune as a GraalVM native image

Work in progress on branch `native-image`. Goal: an app that opens almost instantly and uses as little memory as
possible, **with every feature intact**. Windows works; Linux is next; macOS is probably out of reach (see below).

## Where Windows stands

Measured on the same machine, interleaved runs (JVM = current 1.8.0 release):

| | JVM | Native |
|---|---|---|
| Window shown with content | ~2.9 s | ~0.65â€“0.8 s |
| Task Manager "Memory", playing, window open (guest profile) | ~600 MB | ~151 MB |
| Same, a real profile with ~4,700 liked tracks | 672â€“766 MB | ~193 MB |
| Playing, window closed to the tray | 71 MB | 14 MB |

A full click-through of the native build (library, SoundCloud and YouTube playback, DSP/EQ/effects, every
settings page, search on every source, artist pages, Together and reactions, games, share cards, fullscreen
lyrics, AI detection) ran with **no missing registration** reported by the diagnostic build. Not exercised yet:
music recognition (microphone), karaoke vocal separation (large model download), Widevine protected tracks,
downloading tracks, Spotify import, local folder scanning, multi-device sync.

## Code changes in this branch

- `core/NativeRuntime.kt`: first statement of `main`. In the native executable it points every library at the
  directory of the executable (AWT `java.home`, Skiko, JavaCPP/ffmpeg, SQLite, JNA, ONNX Runtime) and applies the
  launcher options of the JVM build (`skiko.gpu.resourceCacheLimit` etc.: options given to `native-image` only apply
  while the image is built). `NativeImageFlag` is initialized at build time so JVM-only code is removed from the image.
- `ui/theme/BundledFontFile.kt` + `Type.kt` + `MusicPassportRender.kt`: the 15 MB variable font is opened as a
  file instead of a byte array. Skia used to copy it once per weight and variation; this also saves memory on the JVM.
- `OnnxHelper.kt`: the native-path check used the Linux file name only (`System.mapLibraryName` now).
- `WindowsFullScreen.kt`: a failed fullscreen is logged instead of silently ignored.
- `build.gradle.kts`: `writeNativeClasspath` writes `build/native/classpath.txt` (unshrunk jar + runtime classpath).
- `src/main/resources/META-INF/native-image/.../native-image.properties`: build-time init of `NativeImageFlag`.

## Building (Windows, as done so far)

Requirements: GraalVM CE for JDK 25 (`graalvm-community-jdk-25`, used: 25.5.5.0.3) and, on Windows, the Visual
Studio 2022 Build Tools with the C++ workload and Windows SDK.

1. `./gradlew writeNativeClasspath` (from the repository root).
2. Make a copy of the app jar **without** `fonts/kittytune_flex.ttf` and use it in the classpath instead of the
   original: `python native/generators/strip_jar.py <app jar> <copy> fonts/kittytune_flex.ttf`. Excluding it by
   option is not enough: a `getResourceAsStream` with a constant path registers the resource anyway.
3. Generate the configurations in a work directory (each script documents itself):
   - `config-trim`: the tracing agent's output (`native/config/trace-windows`, recorded by running the JVM build with
     `-agentlib:native-image-agent=config-output-dir=config`), passed through `trim_native_resources.py`, which drops
     native libraries from the image and copies them next to the executable instead.
   - `config-app`: `gen_app_reflect.py <app jar> config-app` (every app class for Gson, Retrofit and JNA proxies,
     every app resource except the font).
   - `config-jdk`: `gen_awt_jni.py` (reads `desktop-classes.txt` = `jimage list <graalvm>/lib/modules` filtered to
     `java.desktop`): AWT/Java2D/fonts/sound for JNI, Swing UI classes for reflection.
   - `config-libs`: `gen_lib_reflect.py <classpath.txt> config-libs` (jaudiotagger, ONNX Runtime JNI, Paho MQTT).
   - `config-jna`: `gen_jna.py <classpath.txt> config-jna` (JNA across all jars: Library proxies, Structures,
     Callbacks, NativeMapped types such as `WinDef.BOOL`).
   - `config-net`, `config-gson`: static, in `native/config/static`.
4. Fill `native/args/native.args.template` (`@CLASSPATH@` = the classpath, `;`-separated on Windows, `:` on Linux)
   and run `native-image @native.args`.
5. Next to the executable: the native libraries copied in step 3, `skiko-windows-x64.dll` and `icudtl.dat` (from
   `skiko-awt-runtime-windows-x64`), `onnxruntime*.dll` (from the onnxruntime jar), `resources/fonts/kittytune_flex.ttf`,
   `lib/` with `fontconfig.bfc`, `fontconfig.properties.src`, `psfontj2d.properties`, `tzdb.dat`, `tzmappings` from
   GraalVM, and `bin/jawt.dll` (Skiko looks for it under `java.home/bin`).

6. On Windows, embed the application manifest before signing or launching the executable:
   `<repo>/native/tools/windows/embed-manifest.ps1 -Executable out/KittyTune.exe`.
   The GraalVM executable has no DPI-awareness manifest by default. Without it, Windows can bitmap-scale
   the window at 96 DPI instead of using the monitor scale, changing the layout and blurring text.

Nothing of this is wired into Gradle or CI yet. That, an MSI built from the native image, and Linux are the next steps.

## Finding what is broken

A native image only has the reflection, JNI, proxies and resources it was told about. The app wraps many native
calls in `runCatching`, so a missing registration usually shows up as a feature that silently does nothing, not as
an error. Two tools:

- **Diagnostic build**: add `native/args/native-diag.extra.args` before the main class. Every missing registration is
  then printed with its stack trace, even when the code catches the error. `generators/missing.py <log>` dedupes them
  and drops harmless probes (native libraries shipped as files, resources that exist in no jar).
- **Click-through** (`tools/windows`): `ui.ps1` drives the app in a copied profile (screenshots, clicks, wheel, keys;
  refuses any input unless a window of the test process is in the foreground), `fullpass.ps1` walks most of the app,
  `memrun.ps1` / `wsmap.ps1` measure memory (page-level private working set by owner). These scripts still contain
  the paths of the machine they were written on (`C:\Users\alan\Tools\native-spike`): adjust them before use.

Failure classes already met and handled, worth checking first on another OS: ProGuard-shrunk jars, resources the
trace never touched, AWT native code creating Java objects (e.g. `MouseWheelEvent`), Swing `createUI`, the JDK `https`
URL handler, classes loaded by name (jaudiotagger, Paho), JNI of ONNX Runtime, JNA (including jna-platform), Gson
creating `LinkedHashMap`, locale data, build-time-only `-D` options, DLLs embedded as resources (private memory).

## Linux: what to expect

- Needs its own build on Linux (native-image does not cross-compile) and its own tracing session; reuse the
  generators, they are OS-independent apart from the native file names.
- AWT is supported on Linux by GraalVM (X11; Wayland through XWayland). `gen_awt_jni.py` already covers `sun.awt.*`,
  which includes `sun.awt.X11`. GraalVM needs `lib/` data files and possibly `libawt_xawt.so` next to the executable.
- Skiko uses OpenGL on Linux; the Windows Direct3D findings (GPU memory) do not apply.
- **Risk**: the D-Bus / MPRIS integration uses dbus-java over jnr-unixsocket / jnr-ffi, which generates bytecode at
  run time. That does not work in a native image; jnr-ffi has a reflection-based fallback
  (`-Djnr.ffi.asm.enabled=false`) to try first.
- `OnnxHelper` historically clears `onnxruntime.native.path` when the JNI library is missing there: ship
  `libonnxruntime.so` and `libonnxruntime4j_jni.so` next to the executable.

## macOS

As far as known, GraalVM does not support AWT on macOS, which Compose Desktop needs. Unless that changed, macOS stays
on the JVM; a JDK 25 AOT cache (`-XX:AOTCache`) measured âˆ’40 % startup on Windows and is the fallback there. Beware:
HotSpot rejects the cache when any jar's modification time differs from the one recorded.

## Known oddity (not native-specific as far as checked)

Together: "Stop live session" turns the host into a listener of its own room, and "Stop listening" makes it host again.
