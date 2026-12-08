# Homebrew Cask

`Casks/kittytune.rb` installs the official **2.0.0 macOS DMG** for Apple Silicon
or Intel. Each architecture has its own verified SHA-256. macOS 12 or later is
required by both native helpers and the inspected release Info.plist.
macOS support remains experimental.

## Install from a local tap

On macOS, from the project root (no published tap is assumed):

```bash
brew tap-new --no-git local/kittytune
mkdir -p "$(brew --repository local/kittytune)/Casks"
cp packaging/homebrew/Casks/kittytune.rb "$(brew --repository local/kittytune)/Casks/"
if brew command trust >/dev/null 2>&1; then
  brew trust --cask local/kittytune/kittytune
fi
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
(version `2.0.0`, minimum macOS `12.0`, bundle ID `com.alananasss.kittytune`). Ruby syntax passes.
Homebrew style, online audit, livecheck, installation and removal passed on
Intel and native Apple Silicon. The separate official DMG lifecycle also passed
on Apple Silicon, including both GUI launch probes and user-data preservation.
The cask check retains normal quarantine; it does not assert Gatekeeper approval
for an unsigned application.

Reference: [Cask Cookbook](https://docs.brew.sh/Cask-Cookbook).

The dedicated Homebrew workflow runs style, online audit and livecheck, installs
into a disposable local tap, checks the installed app version and removes it.
It retains Homebrew's default quarantine/Gatekeeper behavior; it does not bypass
security checks or assert that an unsigned app can launch without user approval.
Livecheck now examines stable GitHub releases rather than the pinned 1.9 latest
flag, matching the Scoop and central release updater's release selection.

Homebrew 6 requires explicit trust before audit or livecheck loads a nonofficial
cask. The fixture explicitly trusts only `local/kittytune/kittytune` when the
trust command exists. It does not disable tap trust or change quarantine.
The Apple Silicon job uses the standard Apple Silicon `xcode-27` runner and asserts
`uname -m` is `arm64`; Intel remains on `macos-15-intel`.

Validation evidence:

- Intel cask lifecycle: https://github.com/ilgiova237/KittyTuneDesktop/actions/runs/48038399337/job/147381002868
- Native Apple Silicon cask and DMG lifecycle: https://github.com/ilgiova237/KittyTuneDesktop/actions/runs/48043201909
