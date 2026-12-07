$ErrorActionPreference = 'Stop'
$root = Join-Path $env:RUNNER_TEMP 'kittytune-chocolatey-test'
$feed = Join-Path $root 'feed'
$oldRoot = Join-Path $root 'old'
$state = Join-Path $env:APPDATA 'KittyTune'
if (Test-Path $state) { throw 'Refusing pre-existing KittyTune user data' }
New-Item -ItemType Directory -Force $feed, $oldRoot, $state | Out-Null
Set-Content (Join-Path $state 'manager-smoke.txt') 'preserve'
$archive = Join-Path $root 'old-package.zip'
& git archive --format=zip -o $archive abaaea3407d7606b4891700b97889d137d61b5d2 packaging/chocolatey
if ($LASTEXITCODE) { throw 'Cannot recover verified 1.9 package definition' }
Expand-Archive $archive $oldRoot
& choco pack "$oldRoot/packaging/chocolatey/kittytune.nuspec" "--outputdirectory=$feed"
if ($LASTEXITCODE) { throw 'Cannot pack 1.9 fixture' }
& choco pack packaging/chocolatey/kittytune.nuspec "--outputdirectory=$feed"
if ($LASTEXITCODE) { throw 'Cannot pack 2.0 candidate' }
$oldCode = '{9DF07226-2B6C-34A4-BC3B-6BF943961A6D}'
$newCode = '{1E608713-045B-49B9-A187-C1290093DE03}'
Add-Type -Namespace KittyTuneSmoke -Name Msi -MemberDefinition @'
[System.Runtime.InteropServices.DllImport("msi.dll", EntryPoint = "MsiQueryProductStateW", CharSet = System.Runtime.InteropServices.CharSet.Unicode, ExactSpelling = true)]
public static extern int QueryProductState(string productCode);
'@
function Test-Registered($Code) {
    $state = [KittyTuneSmoke.Msi]::QueryProductState($Code)
    Write-Host "MSI product $Code state: $state"
    return ($state -eq 5)
}
function Assert-Exit($Action) {
    if ($LASTEXITCODE -notin @(0,1641,3010)) { throw "$Action failed with exit $LASTEXITCODE" }
}
try {
    & choco install kittytune --version=1.9.0 "--source=$feed" --yes --no-progress --execution-timeout=180
    Assert-Exit 'Chocolatey installation'
    if (!(Test-Registered $oldCode)) { throw 'The 1.9 MSI is not registered' }
    & choco upgrade kittytune --version=2.0.0 "--source=$feed" --yes --no-progress --execution-timeout=180
    Assert-Exit 'Chocolatey upgrade'
    if (!(Test-Registered $newCode)) { throw 'The 2.0 MSI is not registered' }
    if (Test-Registered $oldCode) { throw 'The old MSI remains registered after upgrade' }
    & choco uninstall kittytune --yes --no-progress --execution-timeout=180
    Assert-Exit 'Chocolatey uninstall'
    if (Test-Registered $newCode) { throw 'The MSI remains registered after removal' }
    if ((Get-Content (Join-Path $state 'manager-smoke.txt') -Raw).Trim() -ne 'preserve') { throw 'User data changed' }
    Write-Output 'PASS: actual Chocolatey install, upgrade, removal and data preservation'
} finally {
    if (Test-Registered $newCode) { & choco uninstall kittytune --yes --no-progress --execution-timeout=60 }
}
