$ErrorActionPreference = 'Stop'
$root = Join-Path $env:RUNNER_TEMP 'kittytune-chocolatey-test'
$feed = Join-Path $root 'feed'
$oldRoot = Join-Path $root 'old'
$state = Join-Path $env:APPDATA 'KittyTune'
if (Test-Path $state) { throw 'Refusing pre-existing KittyTune user data' }
New-Item -ItemType Directory -Force $feed, $oldRoot, $state | Out-Null
Set-Content (Join-Path $state 'manager-smoke.txt') 'preserve'
$recipe = 'packaging/chocolatey'
$newVersion = ([xml](Get-Content "$recipe/kittytune.nuspec" -Raw)).package.metadata.version
if ((Get-Content "$recipe/tools/chocolateyuninstall.ps1" -Raw) -notmatch '\{[0-9A-Fa-f-]{36}\}') { throw 'No ProductCode in the uninstall script' }
$newCode = $Matches[0]
if ((Get-Content "$recipe/tools/chocolateyinstall.ps1" -Raw) -notmatch "checksum64\s*=\s*'([0-9a-f]{64})'") { throw 'No checksum in the install script' }
$newHash = $Matches[1]
# The upgrade starts from the published 2.0.0 MSI: the same recipe with that release's identity.
$oldVersion = '2.0.0'
$oldCode = '{1E608713-045B-49B9-A187-C1290093DE03}'
$oldHash = 'cea3a1e6ba0a0820ece7c304ee34b3a2bc846b6b002869990063a2d42e9ec48e'
Copy-Item "$recipe/kittytune.nuspec", "$recipe/tools" $oldRoot -Recurse
Get-ChildItem $oldRoot -File -Recurse | ForEach-Object {
    $text = (Get-Content $_.FullName -Raw).Replace($newVersion, $oldVersion).Replace($newCode, $oldCode).Replace($newHash, $oldHash)
    Set-Content $_.FullName $text -NoNewline
}
& choco pack "$oldRoot/kittytune.nuspec" "--outputdirectory=$feed"
if ($LASTEXITCODE) { throw 'Cannot pack the previous version' }
& choco pack "$recipe/kittytune.nuspec" "--outputdirectory=$feed"
if ($LASTEXITCODE) { throw 'Cannot pack the candidate' }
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
    & choco install kittytune "--version=$oldVersion" "--source=$feed" --yes --no-progress --execution-timeout=180
    Assert-Exit 'Chocolatey installation'
    if (!(Test-Registered $oldCode)) { throw 'The previous MSI is not registered' }
    & choco upgrade kittytune "--version=$newVersion" "--source=$feed" --yes --no-progress --execution-timeout=180
    Assert-Exit 'Chocolatey upgrade'
    if (!(Test-Registered $newCode)) { throw 'The new MSI is not registered' }
    if (Test-Registered $oldCode) { throw 'The old MSI remains registered after upgrade' }
    & choco uninstall kittytune --yes --no-progress --execution-timeout=180
    Assert-Exit 'Chocolatey uninstall'
    if (Test-Registered $newCode) { throw 'The MSI remains registered after removal' }
    if ((Get-Content (Join-Path $state 'manager-smoke.txt') -Raw).Trim() -ne 'preserve') { throw 'User data changed' }
    Write-Output 'PASS: actual Chocolatey install, upgrade, removal and data preservation'
} finally {
    if (Test-Registered $newCode) { & choco uninstall kittytune --yes --no-progress --execution-timeout=60 }
}
