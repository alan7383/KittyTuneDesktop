$ErrorActionPreference = 'Stop'
if (-not [Environment]::Is64BitOperatingSystem) {
    throw 'KittyTune requires 64-bit Windows.'
}
# The upstream MSI is per-user. Do not override ALLUSERS or change its scope.
$packageArgs = @{
    packageName    = $env:ChocolateyPackageName
    fileType       = 'msi'
    url64bit       = 'https://github.com/alan7383/KittyTuneDesktop/releases/download/v2.0.0/KittyTune-2.0.0-x64.msi'
    checksum64     = 'cea3a1e6ba0a0820ece7c304ee34b3a2bc846b6b002869990063a2d42e9ec48e'
    checksumType64 = 'sha256'
    silentArgs     = '/qn /norestart'
    validExitCodes = @(0, 1641, 3010)
}
Install-ChocolateyPackage @packageArgs
