$ErrorActionPreference = 'Stop'
# ProductCode is specific to the pinned release; never use UpgradeCode as /x.
# Chocolatey's MSI helper supplies /x; only pass the product code and options.
Uninstall-ChocolateyPackage -PackageName $env:ChocolateyPackageName `
    -FileType 'msi' `
    -SilentArgs '{3F6AF69A-4063-4E3A-8B7C-0B4E01D7EC49} /qn /norestart' `
    -ValidExitCodes @(0, 1605, 1614, 1641, 3010)
