# Prepare package-manager updates

Merge the five versioned package definitions first (WinGet, Scoop, Chocolatey,
Homebrew and Pacstall). AppImageHub tracks the repository and needs no version
bump. This tool prepares a reviewable patch, not a catalog publication or merge.
The existing Nix updater remains responsible for Nix releases.

On Linux with Python 3 and `msitools` installed:

```bash
python packaging/release-tools/refresh.py --assets-dir /tmp/kittytune-assets --download
python packaging/release-tools/refresh.py --assets-dir /tmp/kittytune-assets --download --write
```

Use `--tag v2.0.0` to pin a release, or `--release-json release.json` and a populated
assets directory for offline review. The default chooses the highest stable
semantic version from the latest 100 releases. It deliberately does not trust
`/releases/latest`, which still marks the 1.9 bridge release as latest.

All six installer assets are verified against their published sizes and SHA-256
values before planning writes. The MSI supplies ProductCode and UpgradeCode;
changes to publisher, product name, unsupported installation scope or ProductVersion stop
preparation for review. Duplicate assets, unexpected download URLs, corrupted
files, unsupported manifests and downgrades fail without modifying manifests.
Old WinGet version directories are kept. Other managers are updated in place.
The dual-purpose per-user MSI flags in 2.0 and its trailing zero ProductVersion
are supported. Pacstall follows the actual embedded Debian package name; Scoop
uses a highest-stable checker rather than GitHub latest. Human review must update
version-specific README commands and verification notes; the tool deliberately
does not rewrite historical testing claims to refer to untested new releases.

The manual/release workflow uploads a patch as an Actions artifact with read-only
repository permissions. Review it, validate against the manager's schema, and run
installation checks before committing or submitting. The workflow never publishes,
uses no catalog credentials and does not create contributor activity automatically.
New packaging formats must add their own updater support; AM's installer has its
own verified release lookup and Snap's pinned source is updated manually for now.

Run `python -m unittest discover -s packaging/release-tools/tests -v` for fixtures.
Installation/upgrade claims still require the actual target-platform smoke tests.
