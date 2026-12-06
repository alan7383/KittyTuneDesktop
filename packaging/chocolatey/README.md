# Chocolatey

This package downloads the official **1.9.0 Windows x64 MSI** with a pinned
SHA-256 and uses Chocolatey's MSI helpers for silent install and removal.
It is not yet published to the Chocolatey Community Repository.

## Build and test locally

In PowerShell with Chocolatey installed:

```powershell
Push-Location packaging/chocolatey
choco pack kittytune.nuspec
choco install kittytune --version=1.9.0 --source="'.;https://community.chocolatey.org/api/v2/'" --yes
choco uninstall kittytune --yes
Pop-Location
```

The MSI is **per-user**. Run install and uninstall in the same Windows account
that will use KittyTune; running as a different administrator installs it for
that administrator. The package deliberately does not force ALLUSERS. Windows
builds remain experimental. Quit KittyTune before upgrades and use Chocolatey
for updates rather than mixing it with the in-app installer. Removal does not
delete preferences, cache, accounts, or downloaded music.

## Publish and update

A maintainer with a Chocolatey account must claim/check the package ID, test it
on Windows, and submit the generated nupkg through the Community Repository's
normal moderation process. An upstream GitHub PR does not publish the package.
Do not add an API key to this repository. Do not commit generated nupkg files.

For a new release, update the nuspec version and release/license URLs, installer
URL and SHA-256, and the uninstall script's **ProductCode**, read from the new
MSI Property table. UpgradeCode is not an uninstall identifier. Test install,
upgrade from the previous package, and removal under the intended user.
The install helper accepts standard successful MSI restart codes; the removal
helper also accepts the already-uninstalled codes 1605 and 1614.

## Verification

The nuspec parses as XML. The official MSI was downloaded and SHA-256 checked
against GitHub release metadata; its ProductCode, version, manufacturer and
per-user scope were inspected with msitools. PowerShell 7.7 parsed both scripts successfully. Mocked Chocolatey helpers
verified the package ID, x64 installer arguments, per-user MSI flags, exact
uninstall ProductCode and restart/already-removed success codes. No application
was installed; a real Chocolatey install/upgrade/uninstall on Windows is pending.

References: [MSI packaging](https://docs.chocolatey.org/en-us/guides/create/create-msi-package/),
[package creation](https://docs.chocolatey.org/en-us/create/create-packages/).
