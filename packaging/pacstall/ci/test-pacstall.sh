#!/bin/bash
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted ]]
root="$RUNNER_TEMP/kittytune-pacstall-test"
mkdir -p "$root" "$HOME/.config/KittyTune"
sentinel="$HOME/.config/KittyTune/manager-smoke.txt"
test ! -e "$sentinel"
printf 'preserve\n' > "$sentinel"
# Use the official installer and CLI, with no catalog or repository publication.
curl --fail --location --retry 3 https://raw.githubusercontent.com/pacstall/pacstall/master/install.sh -o "$root/install-pacstall.sh"
printf 'n\n' | sudo env GITHUB_ACTIONS=true bash "$root/install-pacstall.sh"
sudo apt-get update
sudo apt-get install -y gnome-menus desktop-file-utils
pacstall --version
trap 'pacstall -P -R kittytune-deb || true' EXIT
timeout 20m pacstall -P -I "$GITHUB_WORKSPACE/packaging/pacstall/kittytune-deb.pacscript"
test "$(dpkg-query -W -f='${Version}' kittytune)" = 2.0.0
test -x /opt/KittyTune/KittyTune
pacstall -L | grep -F kittytune
pacstall -P -R kittytune-deb
trap - EXIT
test ! -e /opt/KittyTune/KittyTune
grep -Fx preserve "$sentinel"
echo 'PASS: actual Pacstall installation, removal and user-data preservation'
