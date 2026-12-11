$ErrorActionPreference = 'Stop'
$root = Join-Path $env:RUNNER_TEMP 'kittytune-scoop-test'
$bucket = Join-Path $root 'bucket'
$scoopRoot = Join-Path $root 'scoop'
$state = Join-Path $env:APPDATA 'KittyTune'
if (Test-Path $state) { throw 'Refusing pre-existing KittyTune user data' }
New-Item -ItemType Directory -Force "$bucket/bucket", $state | Out-Null
Set-Content (Join-Path $state 'manager-smoke.txt') 'preserve'
$installer = Join-Path $root 'install-scoop.ps1'
Invoke-WebRequest https://get.scoop.sh -OutFile $installer
& $installer -RunAsAdmin -ScoopDir $scoopRoot
$scoop = Join-Path $scoopRoot 'shims/scoop.ps1'
if (!(Test-Path $scoop)) { throw 'Scoop installation did not produce its CLI' }
# Two genuine package versions in a disposable local bucket, not public commits.
$old = & git show '10fdbe4654462b705c39d0adcf424149167a44d7:packaging/scoop/bucket/kittytune.json'
if ($LASTEXITCODE) { throw 'Cannot read the verified 1.9 manifest' }
$old | Set-Content "$bucket/bucket/kittytune.json" -Encoding utf8
& git -C $bucket init
& git -C $bucket config user.name 'Package integration fixture'
& git -C $bucket config user.email 'fixture@example.invalid'
& git -C $bucket add bucket/kittytune.json
& git -C $bucket commit -m 'Fixture: official 1.9 package'
$bucketUrl = ([System.Uri]::new($bucket)).AbsoluteUri
& $scoop bucket add kittytune-ci $bucketUrl
if ($LASTEXITCODE) { throw 'Cannot register local Scoop bucket' }
& $scoop install kittytune-ci/kittytune
if ($LASTEXITCODE) { throw 'Scoop 1.9 installation failed' }
$prefix = (& $scoop prefix kittytune).Trim()
if ((Get-Content (Join-Path $prefix 'version.txt') -Raw).Trim() -ne '1.9.0') { throw 'Wrong initial version' }
Copy-Item packaging/scoop/bucket/kittytune.json "$bucket/bucket/kittytune.json" -Force
& git -C $bucket add bucket/kittytune.json
& git -C $bucket commit -m 'Fixture: official 2.0 package'
& $scoop update
if ($LASTEXITCODE) { throw 'Scoop bucket refresh failed' }
& $scoop update kittytune
if ($LASTEXITCODE) { throw 'Scoop upgrade failed' }
$prefix = (& $scoop prefix kittytune).Trim()
if ((Get-Content (Join-Path $prefix 'version.txt') -Raw).Trim() -ne '2.0.0') { throw 'Wrong upgraded version' }
if ((Get-Content (Join-Path $prefix 'kittytune-package-manager') -Raw).Trim() -ne 'scoop') { throw 'Missing ownership marker' }
$app = Start-Process (Join-Path $prefix 'KittyTune.exe') -PassThru
try {
    Start-Sleep -Seconds 10
    if ($app.HasExited) { throw 'Scoop-installed app exited during launch check' }
} finally {
    if (!$app.HasExited) { & taskkill /PID $app.Id /T /F | Out-Null }
}
& $scoop uninstall kittytune
if ($LASTEXITCODE) { throw 'Scoop uninstall failed' }
if (Test-Path (Join-Path $scoopRoot 'apps/kittytune')) { throw 'Scoop left the application installed' }
if ((Get-Content (Join-Path $state 'manager-smoke.txt') -Raw).Trim() -ne 'preserve') { throw 'User data changed' }
Write-Output 'PASS: actual Scoop install, 1.9-to-2.0 upgrade, launch, removal and data preservation'
