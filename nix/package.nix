{ lib
, stdenv
, fetchurl
, zstd
, callPackage
, curl
, xdg-utils
, desktop-file-utils
, autoPatchelfHook
, makeWrapper
, alsa-lib
, alsa-plugins
, libpulseaudio
, gtk3
, glib
, cairo
, pango
, atk
, gdk-pixbuf
, libGL
, fontconfig
, freetype
, libxkbcommon
, wayland
, dbus
, udev
, zlib
, xorg
}:

let
  pname = "kitty-tune";
  version = "1.8.0";

  sources = {
    x86_64-linux = {
      arch = "amd64";
      hash = "sha256-opzJcvlyh7Hsx7LolzMbZNB+nfSruBu8+hxJk663GfQ=";
      pkgArch = "x86_64";
    };
    aarch64-linux = {
      arch = "arm64";
      hash = "sha256-pIjqXpEXOwb+0E7bqCq9Ms+i6YAJrsQDhhhi0L7wFPU=";
      pkgArch = "aarch64";
    };
  };

  currentSystem = stdenv.hostPlatform.system;
  nativeDemucs = if currentSystem == "x86_64-linux" then callPackage ./demucs.nix { } else null;
  currentSource = sources.${currentSystem} or (throw "Unsupported system for kitty-tune: ${currentSystem}");

  runtimeLibs = [
    stdenv.cc.cc.lib
    alsa-lib
    alsa-plugins
    libpulseaudio
    gtk3
    glib
    cairo
    pango
    atk
    gdk-pixbuf
    libGL
    fontconfig
    freetype
    libxkbcommon
    wayland
    dbus
    udev
    zlib
    xorg.libX11
    xorg.libXext
    xorg.libXrender
    xorg.libXtst
    xorg.libXi
    xorg.libXcursor
    xorg.libXrandr
    xorg.libXxf86vm
    xorg.libxcb
  ];

in stdenv.mkDerivation rec {
  inherit pname version;
  passthru.nativeDemucs = nativeDemucs;

  src = fetchurl {
    # The Arch package: the native app folder under /opt/kitty-tune, laid out by the release workflow itself.
    url = "https://github.com/alan7383/KittyTuneDesktop/releases/download/v${version}/kitty-tune-${version}-1-${currentSource.pkgArch}.pkg.tar.zst";
    hash = currentSource.hash;
  };

  nativeBuildInputs = [
    zstd
    autoPatchelfHook
    makeWrapper
  ];

  buildInputs = runtimeLibs;

  # Allow build to succeed even if optional runtime dependencies loaded dynamically (dlopen) are absent during build
  autoPatchelfIgnoreMissingDeps = [ "*" ];

  # The native image and the libraries beside it are already stripped; stripping again can break them.
  dontStrip = true;

  unpackPhase = ''
    runHook preUnpack
    mkdir source
    tar --zstd -xf "$src" -C source
    runHook postUnpack
  '';

  installPhase = ''
    runHook preInstall

    mkdir -p "$out/opt"
    cp -r source/opt/kitty-tune "$out/opt/kitty-tune"

    appDir="$out/opt/kitty-tune"
    if [ -f "$appDir/KittyTune" ]; then
      launcher="$appDir/KittyTune"
    else
      # Published JVM releases still use jpackage's bin/ launcher.
      launcher="$appDir/bin/KittyTune"
    fi
    test -f "$launcher"
    chmod +x "$launcher"
    if [ -d "$appDir/lib/runtime/bin" ]; then
      chmod +x "$appDir/lib/runtime/bin/"*
    fi

    # Install application icons
    mkdir -p "$out/share/icons/hicolor/256x256/apps" "$out/share/pixmaps"
    icon=source/usr/share/icons/hicolor/256x256/apps/kittytune.png
    if [ ! -f "$icon" ]; then
      icon="$appDir/lib/KittyTune.png"
    fi
    cp "$icon" "$out/share/icons/hicolor/256x256/apps/kittytune.png"
    cp "$icon" "$out/share/pixmaps/kittytune.png"

    # Install desktop entry
    mkdir -p "$out/share/applications"
    cat << 'EOF' > "$out/share/applications/kittytune.desktop"
[Desktop Entry]
Name=KittyTune
GenericName=Music Player
Comment=KittyTune Desktop Music Player - SoundCloud streaming, lossless upgrades & Apple-style synchronized lyrics
Exec=kitty-tune %U
Icon=kittytune
Terminal=false
Type=Application
Categories=AudioVideo;Audio;Player;Music;
MimeType=audio/mpeg;audio/flac;audio/mp4;audio/aac;audio/ogg;audio/opus;audio/wav;audio/x-ms-wma;x-scheme-handler/kittytune;
Keywords=music;player;soundcloud;streaming;lyrics;lossless;karaoke;
StartupWMClass=kittytune
EOF

    mkdir -p "$out/libexec"
    substitute ${./audio-env.sh} "$out/libexec/kittytune-audio-env.sh" \
      --subst-var-by alsaPlugins "${alsa-plugins}/lib/alsa-lib" \
      --subst-var-by alsaConfig "$out/etc/asound.conf"

    # Default ALSA configuration fallback for environments without physical ALSA soundcards (e.g. WSL2 / WSLg)
    mkdir -p "$out/etc"
    cat << 'EOF' > "$out/etc/asound.conf"
pcm.!default {
    type pulse
}
ctl.!default {
    type pulse
}
EOF

    # Create binary wrapper with full dynamic library paths (Skiko, ALSA, GTK, X11, Wayland, PulseAudio)
    mkdir -p "$out/bin"
    makeWrapper "$launcher" "$out/bin/kitty-tune" \
      ${lib.optionalString (nativeDemucs != null) ''--set-default KITTYTUNE_DEMUCS "${nativeDemucs}/bin/demucs"''} \
      --prefix PATH : "${lib.makeBinPath [ curl xdg-utils desktop-file-utils ]}" \
      --set KITTYTUNE_CURL "${curl}/bin/curl" \
      --prefix LD_LIBRARY_PATH : "${lib.makeLibraryPath runtimeLibs}" \
      --prefix XDG_DATA_DIRS : "${gtk3}/share/gsettings-schemas/${gtk3.name}:$XDG_DATA_DIRS" \
      --run '. "'$out'/libexec/kittytune-audio-env.sh"' \
      --set-default ORT_DISABLE_TELEMETRY "1"

    # Alias KittyTune (capitalized) to kitty-tune
    ln -s "$out/bin/kitty-tune" "$out/bin/KittyTune"

    runHook postInstall
  '';

  meta = with lib; {
    description = "Complete, native desktop music player built with Kotlin & Compose Multiplatform";
    longDescription = ''
      KittyTune Desktop is a native desktop music player built with Kotlin and Compose Multiplatform.
      Features SoundCloud account sync, automatic lossless upgrades (Qobuz, TIDAL, Deezer, YouTube Music),
      real-time synchronized lyrics, DJ automix transitions, 30+ audio DSP effects rack, and Linux MPRIS integration.
    '';
    homepage = "https://github.com/alan7383/KittyTuneDesktop";
    license = licenses.mit;
    platforms = [ "x86_64-linux" "aarch64-linux" ];
    mainProgram = "kitty-tune";
  };
}
