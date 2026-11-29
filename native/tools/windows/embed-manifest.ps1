param(
    [Parameter(Mandatory = $true)][string]$Executable,
    [string]$Manifest = (Join-Path $PSScriptRoot '../../windows/KittyTune.manifest')
)
$ErrorActionPreference = 'Stop'
$manifestTool = Get-Command mt.exe -ErrorAction SilentlyContinue
if ($manifestTool) {
    $toolPath = $manifestTool.Source
} else {
    $sdkBin = Join-Path ${env:ProgramFiles(x86)} 'Windows Kits/10/bin'
    $toolPath = (Get-ChildItem -Path "$sdkBin/*/x64/mt.exe" -File |
        Sort-Object FullName -Descending | Select-Object -First 1).FullName
}
if (!$toolPath) { throw 'Windows SDK mt.exe is required to embed the native application manifest.' }
& $toolPath -nologo -manifest $Manifest "-outputresource:$Executable;#1"
if ($LASTEXITCODE -ne 0) { throw "Manifest embedding failed: $LASTEXITCODE" }
