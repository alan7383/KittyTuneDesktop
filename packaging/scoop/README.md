# Scoop

`bucket/kittytune.json` installs the official **2.0.0 Windows x64 portable ZIP**,
extracts its `KittyTune` directory, and creates a Start menu shortcut.
The release is a native executable; a separate Java installation is unnecessary.
This is a local manifest until a Scoop bucket accepts it.

## Install locally

From the repository root in PowerShell:

```powershell
scoop install ./packaging/scoop/bucket/kittytune.json
scoop uninstall kittytune
```

Quit KittyTune before upgrading. Keep updates under Scoop's control rather
than using the in-app installer, which is not aware of Scoop's version folders.
The application uses its existing user data and cache directories, so they and
music downloads are preserved on uninstall. The manifest does not redirect or
symlink these directories and does not add a console shim for the GUI app.
Windows builds remain experimental.

## Publish and update

For [ScoopInstaller/Extras](https://github.com/ScoopInstaller/Extras), copy only
`bucket/kittytune.json` to `bucket/kittytune.json` in a fork and open a PR after
running that bucket's contribution checks. Alternatively, copy it into a
maintained custom Scoop bucket. This repository's nested packaging directory
is **not** itself a bucket URL; do not use `scoop bucket add` against the main
project expecting it to discover the nested file.

`checkver` selects the highest stable semantic version from the latest 100 GitHub
releases, skipping drafts and prereleases. It does not use `/latest`, which
remains on the 1.9 bridge. The `autoupdate` URL
keeps the existing x64 portable naming convention; Scoop's updater computes
the new hash. Recheck that each release still has `KittyTune/KittyTune.exe` and
`KittyTune/version.txt`, then review the generated version, URL, and hash before
publishing. No arm64 or 32-bit Windows release is advertised.

## Verification

The manifest passes the upstream Scoop JSON schema. The portable ZIP was
downloaded and its SHA-256 independently matched against GitHub release
metadata. Its executable path and `version.txt` (`2.0.0`) were inspected.
A real Scoop install/upgrade/uninstall needs Windows and remains pending.

References: [app manifests](https://github.com/ScoopInstaller/Scoop/wiki/App-Manifests),
[autoupdate](https://github.com/ScoopInstaller/Scoop/wiki/App-Manifest-Autoupdate).

The post-install hook writes an ASCII `kittytune-package-manager` marker next
to the executable, including for custom Scoop roots. The managed-updates source
branch uses this marker; the current 2.0.0 binary does not implement that new
contract yet. The marker is removed with Scoop's version directory on uninstall.

The `Scoop package lifecycle` workflow now installs the real Scoop CLI on a
clean Windows runner and uses a disposable local Git bucket containing the
verified 1.9 and 2.0 manifests. It checks installation, a genuine version upgrade,
the ownership marker, a ten-second native launch, removal and user-data retention.
Fixture commits stay on that runner and are never pushed. Hosted results, not
manifest schema checks alone, determine whether this lifecycle passes.
