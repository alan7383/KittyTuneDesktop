$ErrorActionPreference = 'Stop'
# ProductCode is specific to the pinned release; never use UpgradeCode as /x.
Uninstall-ChocolateyPackage -PackageName $env:ChocolateyPackageName `
    -FileType 'msi' `
    -SilentArgs '/x {9DF07226-2B6C-34A4-BC3B-6BF943961A6D} /qn /norestart' `
    -ValidExitCodes @(0, 1605, 1614, 1641, 3010)
