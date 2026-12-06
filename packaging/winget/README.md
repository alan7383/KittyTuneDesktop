# WinGet

These manifests cover the official **2.0.0 Windows x64 MSI**, with the 1.9.0 bridge
version retained in its own directory. They are staged
for submission; merging this directory does not publish to the WinGet catalog.
Windows builds remain experimental, as documented in the main README.

## Install locally

From the repository root in PowerShell, enable local manifests once (requires
an elevated terminal for the settings command):

```powershell
winget settings --enable LocalManifestFiles
winget validate --manifest packaging/winget/manifests/k/KittyTune/KittyTune/2.0.0
winget install --manifest packaging/winget/manifests/k/KittyTune/KittyTune/2.0.0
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
2. Copy the `manifests/` tree in this directory into its repository root.
3. Run `winget validate` and test install, upgrade, and uninstall on Windows.
4. Open a PR containing only the version's three YAML files; allow the catalog's
   installer and security checks to finish before requesting review.

For every release, create a new version directory, update all three versions,
release and license URLs, and the installer URL and SHA-256. Read `ProductCode`,
`UpgradeCode`, `Manufacturer`, `ProductName`, and `ProductVersion` from that
release's MSI Property table. ProductCode is release-specific; do not copy it
from this version or confuse it with UpgradeCode. Confirm MSI scope again.

## Verification

The three manifests pass the upstream WinGet **1.12.0 JSON schemas**. The MSI was
downloaded, its SHA-256 independently matched against GitHub release metadata,
and its Property table inspected with `msiinfo export <file> Property`.
The inspected 2.0 MSI uses WiX, language 1033, manufacturer/name `KittyTune`,
ProductVersion `2.0.0.0`, ALLUSERS=2 and MSIINSTALLPERUSER=1 (per-user default).
Its release-specific ProductCode and matching UpgradeCode are read from the
actual MSI. PackageVersion remains the upstream release version `2.0.0`.
Windows installation and `winget validate` still need a Windows host.

References: [manifest format](https://learn.microsoft.com/windows/package-manager/package/manifest),
[community submission guide](https://github.com/microsoft/winget-pkgs/blob/master/CONTRIBUTING.md).
