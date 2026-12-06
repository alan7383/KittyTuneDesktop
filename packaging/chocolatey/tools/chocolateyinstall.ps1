$ErrorActionPreference = 'Stop'
if (-not [Environment]::Is64BitOperatingSystem) {
    throw 'KittyTune requires 64-bit Windows.'
}
# The upstream MSI is per-user. Do not override ALLUSERS or change its scope.
$packageArgs = @{
    packageName    = $env:ChocolateyPackageName
    fileType       = 'msi'
    url64bit       = 'https://github.com/alan7383/KittyTuneDesktop/releases/download/v1.9.0/KittyTune-1.9.0-x64.msi'
    checksum64     = '27fa7d80c099368603a7b66eb0b8aeb3b4b2bb2f0cc5442e7f4db4ed9ff22938'
    checksumType64 = 'sha256'
    silentArgs     = '/qn /norestart'
    validExitCodes = @(0, 1641, 3010)
}
Install-ChocolateyPackage @packageArgs
