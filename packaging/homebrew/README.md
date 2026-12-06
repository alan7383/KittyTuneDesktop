# Homebrew Cask

`Casks/kittytune.rb` installs the official **1.9.0 macOS DMG** for Apple Silicon
or Intel. Each architecture has its own verified SHA-256. macOS 12 or later is
required because the native media helpers target that version, even though the
release's top-level Info.plist reports an older minimum.
macOS support remains experimental.

## Install from a local tap

On macOS, from the project root (no published tap is assumed):

```bash
brew tap-new --no-git local/kittytune
mkdir -p "$(brew --repository local/kittytune)/Casks"
cp packaging/homebrew/Casks/kittytune.rb "$(brew --repository local/kittytune)/Casks/"
brew style --cask local/kittytune/kittytune
brew audit --cask --online local/kittytune/kittytune
brew install --cask local/kittytune/kittytune
```

Gatekeeper may block an unsigned/unnotarized upstream release. Review its
origin and use macOS's normal security UI if you choose to allow it. The cask
does not remove quarantine or disable security checks. A successful syntax
check does not establish signing/notarization or macOS execution compatibility.

Quit KittyTune before upgrades, and update through Homebrew rather than the
in-app installer. `brew uninstall --cask local/kittytune/kittytune` keeps app
data. Adding `--zap` explicitly removes `~/.config/KittyTune` and
`~/.cache/KittyTuneCache`; downloaded music is always preserved.

## Publish and update

Copy `Casks/kittytune.rb` into a maintained tap's `Casks/` directory, or submit
it in the current layout requested by
[Homebrew/homebrew-cask](https://github.com/Homebrew/homebrew-cask) after checking
its acceptance rules and completing macOS validation. This directory alone
does not register a tap or list the application in Homebrew's main catalog.

For each release, update `version` and **both** architecture hashes. The
livecheck block discovers upstream stable versions; it does not automatically
change the cask. Recheck the DMG layout, minimum OS, signature and install on
both architectures before publishing. Do not use `sha256 :no_check`.

## Verification

Both DMGs were downloaded, their SHA-256 values independently matched against
GitHub release metadata, and their `KittyTune.app/Contents/Info.plist` inspected
(version `1.9.0`, bundle ID `com.alananasss.kittytune`). Ruby syntax passes.
Homebrew audit and actual install/launch/uninstall require macOS and remain
pending.

Reference: [Cask Cookbook](https://docs.brew.sh/Cask-Cookbook).
