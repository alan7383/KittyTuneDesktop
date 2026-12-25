# WinGet

These manifests cover the official **2.2.0 Windows x64 MSI**. They are staged for submission; merging this directory does not publish to the WinGet catalog.
Windows builds remain experimental, as documented in the main README.

## Install locally

From the repository root in PowerShell, enable local manifests once (requires
an elevated terminal for the settings command):

```powershell
winget settings --enable LocalManifestFiles
winget validate --manifest packaging/winget/manifests/k/KittyTune/KittyTune/2.2.0
winget install --manifest packaging/winget/manifests/k/KittyTune/KittyTune/2.2.0
```

After catalog acceptance, the command will be:

```powershell
winget install --exact --id KittyTune.KittyTune
```

Quit KittyTune before upgrades. Use WinGet to manage upgrades rather than
mixing the in-app installer with package-manager operations. User settings and
music are outside the installation directory and remain after removal.

## Submit and update

1. Fork [microsoft/winget-pkgs](https://github.com/microsoft/winget-pkgs).
2. Copy only `manifests/k/KittyTune/KittyTune/2.2.0/` into the matching root
   path. Submit one version per PR.
3. Run `winget validate` and test install, upgrade, and uninstall on Windows.
4. Open a PR containing only the version's three YAML files; allow the catalog's
   installer and security checks to finish before requesting review.

`packaging/release-tools` writes the next version directory for every release. By
hand: create a new version directory, update all three versions,
release and license URLs, and the installer URL and SHA-256. Read `ProductCode`,
`UpgradeCode`, `Manufacturer`, `ProductName`, and `ProductVersion` from that
release's MSI Property table. ProductCode is release-specific; do not copy it
from this version or confuse it with UpgradeCode. Confirm MSI scope again.

## Verification

The manifests use the documented **1.10.0 schema**. Their standard MSI fields
need no newer schema features; this also works with the runner's stable
WinGet 1.11 client without schema-header warnings. The MSI was
downloaded, its SHA-256 independently matched against GitHub release metadata,
and its Property table inspected with `msiinfo export <file> Property`.
The inspected 2.2 MSI uses WiX, language 1033, manufacturer/name `KittyTune`,
ProductVersion `2.2.0.0`, ALLUSERS=2 and MSIINSTALLPERUSER=1 (per-user default).
Since 2.0 its UpgradeCode has changed to `{68788D81-AA45-4FFD-9C12-133F6E1AA970}`;
the MSI's Upgrade table still removes installs of the former family.
PackageVersion remains the upstream release version `2.2.0`.
The manifest explicitly passes ALLUSERS=2 and MSIINSTALLPERUSER=1.

The `WinGet manifest lifecycle` workflow validates the newest manifest set with
the real client on Windows, installs it, checks the MSI identity, version and
per-user scope, then uninstalls it. It passed for 2.0.0 while this package was
being prepared; check its result for the version you are about to submit.

This is prepared packaging, not a live community catalog entry. External
submission still needs an authorized GitHub session, Microsoft catalog checks,
and personal handling of any contributor-license request.

References: [manifest format](https://learn.microsoft.com/windows/package-manager/package/manifest),
[community submission guide](https://github.com/microsoft/winget-pkgs/blob/master/CONTRIBUTING.md).
