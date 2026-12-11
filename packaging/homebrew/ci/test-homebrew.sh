#!/bin/bash
set -euo pipefail
brew tap-new --no-git local/kittytune
cask_dir="$(brew --repository local/kittytune)/Casks"
mkdir -p "$cask_dir"
cp packaging/homebrew/Casks/kittytune.rb "$cask_dir/kittytune.rb"
# Homebrew 6 requires explicit trust before audit/livecheck evaluate a local cask.
# Trust only this fixture cask; retain tap trust, quarantine and Gatekeeper checks.
if brew command trust >/dev/null 2>&1; then
  brew trust --cask local/kittytune/kittytune
fi
brew style --cask local/kittytune/kittytune
brew audit --cask --online local/kittytune/kittytune
brew livecheck --cask local/kittytune/kittytune
brew install --cask local/kittytune/kittytune
trap 'brew uninstall --cask local/kittytune/kittytune || true' EXIT
app=/Applications/KittyTune.app
test -f "$app/Contents/Info.plist"
/usr/libexec/PlistBuddy -c 'Print CFBundleShortVersionString' "$app/Contents/Info.plist" | grep -Fx 2.0.0
# Preserve normal Gatekeeper/quarantine behavior; this check does not launch the app.
brew uninstall --cask local/kittytune/kittytune
trap - EXIT
test ! -d "$app"
echo 'PASS: Homebrew style, online audit, livecheck, installation and removal'
