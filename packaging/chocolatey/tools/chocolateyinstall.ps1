$ErrorActionPreference = 'Stop'
if (-not [Environment]::Is64BitOperatingSystem) {
    throw 'KittyTune requires 64-bit Windows.'
}
# The upstream MSI is per-user. Do not override ALLUSERS or change its scope.
$packageArgs = @{
    packageName    = $env:ChocolateyPackageName
    fileType       = 'msi'
    url64bit       = 'https://github.com/alan7383/KittyTuneDesktop/releases/download/v2.2.0/KittyTune-2.2.0-x64.msi'
    checksum64     = 'a2e56fe3280cb8c2577c3d7e7a0edd1f64b8085a9a9888c6e669a3163d04fbfc'
    checksumType64 = 'sha256'
    silentArgs     = '/qn /norestart'
    validExitCodes = @(0, 1641, 3010)
}
Install-ChocolateyPackage @packageArgs
