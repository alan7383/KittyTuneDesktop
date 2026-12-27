$ErrorActionPreference = 'Stop'
if (-not [Environment]::Is64BitOperatingSystem) {
    throw 'KittyTune requires 64-bit Windows.'
}
# The upstream MSI is per-user. Do not override ALLUSERS or change its scope.
$packageArgs = @{
    packageName    = $env:ChocolateyPackageName
    fileType       = 'msi'
    url64bit       = 'https://github.com/alan7383/KittyTuneDesktop/releases/download/v2.3.0/KittyTune-2.3.0-x64.msi'
    checksum64     = '3820b64d4d5d86e257d71bcc51f1404c491588367fbee97437641eccd6c2058a'
    checksumType64 = 'sha256'
    silentArgs     = '/qn /norestart'
    validExitCodes = @(0, 1641, 3010)
}
Install-ChocolateyPackage @packageArgs
