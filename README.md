<p align="center">
  <a href="https://github.com/alan7383/KittyTuneDesktop/releases/tag/v2.0.0">
    <img src=".github/release-notes/banner-2.0.0.png" width="900" alt="KittyTune 2.0 release banner for Windows, macOS, and Linux">
  </a>
</p>

# KittyTune Desktop

KittyTune Desktop is a free, open-source **SoundCloud-first music player** for Windows, macOS, and Linux. Sign in to play your likes, pick up a playlist, or catch new tracks from the artists you follow.

**[Download KittyTune 2.0](https://github.com/alan7383/KittyTuneDesktop/releases/tag/v2.0.0)** · [Installation](#installation) · [Discord](https://discord.gg/thyHQH9jV9) · [Android](https://github.com/alan7383/kittytune)

## Native desktop app

Since 2.0, KittyTune uses Nucleus and Tao for native windows and tray integration, including native Wayland on Linux. GraalVM Native Image compiles the app into an executable for each platform. You can run the packaged app without Java or a bundled JVM.

### Memory on Windows

| Player | What was running | RAM |
| :--- | :--- | ---: |
| **KittyTune 2.0 native** | Local track, window open | **~120–150 MiB** |
| **KittyTune 2.0 native** | Same track, playing in the tray | **~9 MiB** |
| Google Chrome | One SoundCloud tab | ~490–560 MiB |

These are private resident memory readings from one Windows 11 PC. The Chrome estimate includes the browser and its helper processes.

<details>
<summary>Task Manager captures and test setup</summary>

| KittyTune 2.0 playing a local track | Chrome with one SoundCloud tab |
| :---: | :---: |
| [![Windows Task Manager showing about 120 MiB for KittyTune 2.0](images/ram-kittytune-windows.jpg)](images/ram-kittytune-windows.jpg) | [![Windows Task Manager showing about 563 MiB across 12 Chrome processes](images/ram-chrome-soundcloud.jpg)](images/ram-chrome-soundcloud.jpg) |

- **KittyTune.** The official Windows x64 portable build played a 10-minute WAV in a fresh guest profile. Its executable matched the installed copy byte for byte. Playback kept advancing after the window closed to the tray.
- **Chrome.** Chrome 158 had one Incognito window with one tab open to *Skyward* by Scott Buckley. The first batch was sampled during playback, with later readings from the same window. [SoundCloud track](https://soundcloud.com/scottbuckley/skyward)
- **Measurement.** Windows private working set, summed by app, on a Ryzen 5 7600X PC with 32 GB of RAM. The KittyTune figures round five-sample medians and the captures show live readings. Track, browser state, and cache can affect the figures.

</details>

## What you can do

- **Keep your collection close.** Sync likes, playlists, reposts, followed artists, and history with SoundCloud. Browse your feed, use DMs, import playlists, and keep local files and offline downloads in the same library.
- **Make the music sound right to you.** Use the 16-band EQ, AutoEQ headphone profiles, independent pitch and speed controls, or DJ Automix for beat-matched transitions. Lossless matching is available for supported tracks.
- **Follow the lyrics.** Open syllable-synced lyrics in the player, go fullscreen, or keep them in a floating mini-player. Local stem separation can turn down the vocals for karaoke.
- **Listen with friends or switch devices.** Start a Together room with a shared queue, or move playback between desktop and Android with Connect. [Connect guide](docs/CONNECT.md)
- **Make it feel like your desktop.** Keep music playing in the tray, use your media keys, or let Ivy the cat roam while you listen. Private Session is a click away in the player bar.
- **Find something to play.** Start a My Wave station, explore the charts, or identify a song with ShazamKit.

## Installation

Choose an asset for your system and CPU from the [2.0 release](https://github.com/alan7383/KittyTuneDesktop/releases/tag/v2.0.0).

| Platform | Packages |
| :--- | :--- |
| Windows (x64) | `.msi` installer or portable `.zip`. Extract the ZIP and open `KittyTune.exe`. |
| macOS (Intel or Apple silicon) | Open the `.dmg` and drag KittyTune to Applications. Choose `x64` for Intel or `arm64` for Apple silicon. |
| Linux (x86_64 or ARM64) | AppImage, `.deb`, `.rpm`, or `.pkg.tar.zst`. Also available through the AUR and Nix. |

<details>
<summary>Linux install commands</summary>

Pick the matching package from the release first for AppImage, DEB, RPM, or Pacman.

| Package | Command |
| :--- | :--- |
| AppImage | `chmod +x KittyTune-*.AppImage` then `./KittyTune-*.AppImage` |
| Debian, Ubuntu, Mint | `sudo apt install ./kitty-tune_*.deb` |
| Fedora | `sudo dnf install ./kitty-tune-*.rpm` |
| openSUSE | `sudo zypper install ./kitty-tune-*.rpm` |
| Arch package | `sudo pacman -U kitty-tune-*.pkg.tar.zst` |
| [AUR](https://aur.archlinux.org/packages/kitty-tune-bin) | `yay -S kitty-tune-bin` |
| Nix | `nix run github:alan7383/KittyTuneDesktop` |

For declarative NixOS installs, add this repository as a flake input, import its `nixosModules.default`, and set `programs.kittytune.enable = true`. The flake also exposes `packages.<system>.default` for Home Manager.

</details>

### Upgrading from 1.x

For an in-app upgrade, start on [1.9.0](https://github.com/alan7383/KittyTuneDesktop/releases/tag/v1.9.0) and choose **Switch to KittyTune 2.0**. That flow carries over your data and cleans up the old Java runtime. You can also install 2.0 manually. AUR and Nix users can update through their usual package manager.

## Build from source

You’ll need Git and a JDK 21 or newer to run Gradle. A native build also needs Python 3 and your platform’s C/C++ toolchain. Packaging uses Node.js. The Nucleus plugin fetches the GraalVM toolchain. [Native build guide](native/README.md)

```bash
git clone https://github.com/alan7383/KittyTuneDesktop.git
cd KittyTuneDesktop
./gradlew createGraalvmNativeDistributable -PdesktopOnly=true
```

On Windows, run `.\gradlew.bat createGraalvmNativeDistributable -PdesktopOnly=true`. The app lands under `build/compose/binaries/` in `main/graalvm-app`. For everyday development, `./gradlew run -PdesktopOnly=true` runs the app on the development JVM.

[Windows build guide](docs/WINDOWS.md) · [Documentation index](docs/README.md) · [Report a bug](https://github.com/alan7383/KittyTuneDesktop/issues)

## Credits

KittyTune Desktop grew out of KittyTune for Android and is maintained by alananasss. Thanks to everyone who contributes code, translations, testing, and feedback. [Maintainer](https://github.com/alan7383) · [KittyTune for Android](https://github.com/alan7383/kittytune) · [Project credits](src/main/resources/credits.json)

- **Desktop.** Kotlin and Compose Multiplatform with Material 3, Skiko, and MaterialKolor for the interface. Nucleus and Tao power the native windows, and GraalVM Native Image builds the executable. [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) · [Nucleus](https://github.com/NucleusFramework/Nucleus) · [GraalVM Native Image](https://www.graalvm.org/latest/reference-manual/native-image/)
- **Audio and lyrics.** FFmpeg through JavaCV and JavaCPP for media decoding, Mocha Realm’s Accompanist for synced lyrics, and Demucs and ONNX Runtime for local stem separation. [FFmpeg](https://ffmpeg.org/) · [Accompanist](https://accompanist.docs.mocharealm.com/)
- **Library and online services.** SQLite stores the local library, Coil loads artwork, Retrofit, OkHttp, and Ktor handle networking, and Eclipse Paho MQTT connects Together rooms. [Gradle dependencies](build.gradle.kts)
- **Animation and type.** Rive for animated recaps and KittyTune Flex, a Cyrillic extension of Google Sans Flex, for typography. [Rive runtime](https://github.com/rive-app/rive-runtime) · [Font license](src/main/resources/fonts/OFL-KittyTuneFlex.txt)

Together reactions use Twemoji artwork by Twitter, Inc. and the Twemoji contributors. [Twemoji](https://github.com/jdecked/twemoji) · [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)

KittyTune Desktop is licensed under the [GNU General Public License v3.0](LICENSE).
