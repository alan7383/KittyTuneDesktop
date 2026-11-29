# Windows portable build

Extract `KittyTune-<version>-Windows-Portable-x64.zip` into a writable folder and
open `KittyTune/KittyTune.exe`. Keep `app` and `runtime` beside the executable.
The Java runtime is included; no installer or system Java is required.

SoundCloud protected playback (`ctr-encrypted-hls` streams) uses a native in-process Widevine CDM loader.
It loads Chrome's Linux Widevine CDM module directly on Windows without WSL,
virtual machines, or administrator privileges. Decrypted audio samples flow
directly into the audio engine as clear PCM, so equalizers, DSP effects,
and offline caching work seamlessly on protected tracks.
See [the native CDM sidecar guide](docs/SOUNDCLOUD_CDM_SIDECAR.md).

The portable package uses the normal KittyTune profile in `%APPDATA%\KittyTune`
and cache in `%LOCALAPPDATA%\KittyTuneCache`. It does not relocate settings into
the extracted folder. Exit an older running version from its tray menu before
starting another version, because single-instance handling can reopen the old
process.

When building inside a Codex workspace, test the portable ZIP after extracting it
outside the workspace (for example, in Downloads). Workspace executables can inherit
a Windows Low integrity label and then fail to create SQLite's temporary lock file
in the normal user profile, and the app fails at startup. ZIP extraction into a normal user directory creates files with that directory's
normal security metadata. Do not change the workspace's sandbox ACLs to work around it.

## Build

KittyTune ships as a GraalVM native executable: there is no Java runtime in the portable app or the installer.
Building it needs a JDK 21+ to run Gradle, the Visual Studio Build Tools (C++ workload and Windows SDK) for
native-image, Python 3 for the metadata generators in `native/generators`, and Node.js for the MSI. The Nucleus
Gradle plugin downloads GraalVM CE itself.

```powershell
.\scriptsuild-windows.ps1                       # tests + portable zip in release.\gradlew.bat packageGraalvmMsi -PdesktopOnly=true  # the installer
```

The app folder is `build/compose/binaries/<version>/main/graalvm-app/KittyTune`; `KittyTune.exe` there runs
as is. `./gradlew run` still starts a JVM: that is the development loop, not what ships.

## Rendering and checks

App zoom scales controls and text once in both the main window and mini-player,
while preserving accessibility font scaling. Windows text uses pixel-aligned
glyph positioning on Compose's grayscale surfaces. System display scaling is
retained; use Ctrl+0 to restore app zoom to 100%.

`headlessTest` runs a bounded selection of deterministic regressions with a
profile isolated under `build/test-profile/`, without windows or sound output.
It exercises the freshly compiled JNI library with in-memory PCM and renders
the Russian welcome screen at 2560 x 1440 with 125% and 150% display density.
Reports are in `build/reports/tests/headlessTest/` and previews in
`build/previews/`. The Windows CI workflow uploads both alongside the package.
Offscreen rendering does not replace interactive monitor and audio checks.
