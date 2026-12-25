$ErrorActionPreference = 'Stop'
# ProductCode is specific to the pinned release; never use UpgradeCode as /x.
# Chocolatey's MSI helper supplies /x; only pass the product code and options.
Uninstall-ChocolateyPackage -PackageName $env:ChocolateyPackageName `
    -FileType 'msi' `
    -SilentArgs '{7295C821-6AC5-4C3E-9236-37E22312E24D} /qn /norestart' `
    -ValidExitCodes @(0, 1605, 1614, 1641, 3010)
