$ErrorActionPreference = 'Stop'
# ProductCode is specific to the pinned release; never use UpgradeCode as /x.
# Chocolatey's MSI helper supplies /x; only pass the product code and options.
Uninstall-ChocolateyPackage -PackageName $env:ChocolateyPackageName `
    -FileType 'msi' `
    -SilentArgs '{1E608713-045B-49B9-A187-C1290093DE03} /qn /norestart' `
    -ValidExitCodes @(0, 1605, 1614, 1641, 3010)
