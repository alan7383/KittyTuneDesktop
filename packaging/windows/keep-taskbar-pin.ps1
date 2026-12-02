<#
  Keeps the user's taskbar pin across a KittyTune MSI upgrade.

  An MSI upgrade removes the installed version first (RemoveExistingProducts), and Windows Installer unpins
  from the taskbar every shortcut it removes: each update lost the pin. Three changes to the package fix it:

  - RemoveShortcuts is skipped when this package is being removed by an upgrade (UPGRADINGPRODUCTCODE): its
    shortcuts stay, so nothing is unpinned, and the new version writes the same shortcuts over them. That covers
    every upgrade away from a package built with this script (1.9 -> 2.x, 2.x -> 2.y), without touching Explorer.
  - KtSavePin, just before RemoveExistingProducts: if a taskbar pin opens KittyTune.exe, it copies that pin and
    exports Explorer's Taskband key (the pinned list) to %TEMP%\KittyTunePin.
  - KtRestorePin, after InstallFinalize: a pin still in place but pointing at an executable that no longer exists
    (2.x lives in another folder) is pointed at the new one. A pin that is gone, which only happens when the old
    package predates this script (1.8.0, released, whose removal cannot be changed), is put back with the
    pinned list, and Explorer is restarted, since it reads that list only at start; it is killed, not closed, so
    it does not write its own list back over the restored one.

  Both actions run PowerShell through an inline JScript with a hidden window (no console flash), as the
  installing user, never fail the install, and do nothing when nothing is pinned.

  Usage: keep-taskbar-pin.ps1 -Msi <path to .msi>
#>
param([Parameter(Mandatory)][string]$Msi)
$ErrorActionPreference = 'Stop'

$save = @'
$ErrorActionPreference = 'SilentlyContinue'
$tb = Join-Path $env:APPDATA 'Microsoft\Internet Explorer\Quick Launch\User Pinned\TaskBar'
$d = Join-Path $env:TEMP 'KittyTunePin'
Remove-Item -LiteralPath $d -Recurse -Force
$sh = New-Object -ComObject WScript.Shell
$pins = @(Get-ChildItem -LiteralPath $tb -Filter *.lnk | Where-Object { $sh.CreateShortcut($_.FullName).TargetPath -match '\\KittyTune\.exe$' })
if ($pins.Count -gt 0) {
    New-Item -ItemType Directory -Path $d -Force | Out-Null
    $pins | Copy-Item -Destination $d
    & reg.exe export 'HKCU\Software\Microsoft\Windows\CurrentVersion\Explorer\Taskband' (Join-Path $d 'taskband.reg') /y | Out-Null
}
'@

$restore = @'
$ErrorActionPreference = 'SilentlyContinue'
$tb = Join-Path $env:APPDATA 'Microsoft\Internet Explorer\Quick Launch\User Pinned\TaskBar'
$d = Join-Path $env:TEMP 'KittyTunePin'
$reg = Join-Path $d 'taskband.reg'
$sh = New-Object -ComObject WScript.Shell
$script:newExe = $null
function Find-NewExe {
    if ($script:newExe) { return $script:newExe }
    foreach ($menu in @([Environment]::GetFolderPath('StartMenu'), [Environment]::GetFolderPath('CommonStartMenu'), [Environment]::GetFolderPath('Desktop'))) {
        foreach ($lnk in @(Get-ChildItem -LiteralPath $menu -Filter *.lnk -Recurse)) {
            $t = $sh.CreateShortcut($lnk.FullName).TargetPath
            if ($t -match '\\KittyTune\.exe$' -and (Test-Path -LiteralPath $t)) { $script:newExe = $t; return $t }
        }
    }
    $roots = @((Join-Path $env:LOCALAPPDATA 'Programs\KittyTune'), (Join-Path $env:LOCALAPPDATA 'KittyTune'), (Join-Path $env:ProgramFiles 'KittyTune'))
    $script:newExe = $roots | Where-Object { Test-Path -LiteralPath $_ } |
        ForEach-Object { Get-ChildItem -LiteralPath $_ -Filter KittyTune.exe -Recurse -Depth 2 } |
        Select-Object -First 1 -ExpandProperty FullName
    $script:newExe
}
# Explorer drops a pin whose target is gone (TaskBar\Tombstones): point it at the new executable.
function Repair-Pin([string]$path) {
    $link = $sh.CreateShortcut($path)
    if ($link.TargetPath -match '\\KittyTune\.exe$' -and -not (Test-Path -LiteralPath $link.TargetPath)) {
        $exe = Find-NewExe
        if ($exe) {
            $link.TargetPath = $exe
            $link.WorkingDirectory = Split-Path -Parent $exe
            $link.IconLocation = "$exe,0"
            $link.Save()
        }
    }
}
foreach ($pin in @(Get-ChildItem -LiteralPath $tb -Filter *.lnk)) { Repair-Pin $pin.FullName }
if (Test-Path -LiteralPath $reg) {
    $missing = @(Get-ChildItem -LiteralPath $d -Filter *.lnk | Where-Object { -not (Test-Path -LiteralPath (Join-Path $tb $_.Name)) })
    if ($missing.Count -gt 0) {
        foreach ($pin in $missing) {
            Repair-Pin $pin.FullName
            Copy-Item -LiteralPath $pin.FullName -Destination $tb
            Remove-Item -LiteralPath (Join-Path (Join-Path $tb 'Tombstones') $pin.Name) -Force
        }
        & reg.exe import $reg 2>$null | Out-Null
        Stop-Process -Name explorer -Force
        Start-Sleep -Seconds 3
        if (-not (Get-Process -Name explorer)) { Start-Process explorer.exe }
    }
}
Remove-Item -LiteralPath $d -Recurse -Force
'@

# Inline JScript (type 37): starts PowerShell with window style 0, truly hidden, and waits for it. The encoded
# command is base64, so it holds nothing JScript or Windows Installer would interpret.
function ConvertTo-JScript([string]$script) {
    $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($script))
    'try { var sh = new ActiveXObject("WScript.Shell");' +
        ' var ps = sh.ExpandEnvironmentStrings("%SystemRoot%") + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";' +
        " sh.Run('`"' + ps + '`" -NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand $encoded', 0, true); } catch (e) {}"
}

$installer = New-Object -ComObject WindowsInstaller.Installer
function Invoke-Com($target, [string]$name, [string]$kind, [object[]]$arguments) {
    $target.GetType().InvokeMember($name, [Reflection.BindingFlags]::$kind, $null, $target, $arguments)
}
function Invoke-Sql($db, [string]$sql, [object[]]$params) {
    $view = Invoke-Com $db 'OpenView' 'InvokeMethod' @($sql)
    $record = $null
    if ($params) {
        $record = Invoke-Com $installer 'CreateRecord' 'InvokeMethod' @([int]$params.Count)
        for ($i = 0; $i -lt $params.Count; $i++) {
            if ($params[$i] -is [int]) { Invoke-Com $record 'IntegerData' 'SetProperty' @([int]($i + 1), [int]$params[$i]) | Out-Null }
            else { Invoke-Com $record 'StringData' 'SetProperty' @([int]($i + 1), [string]$params[$i]) | Out-Null }
        }
    }
    [void](Invoke-Com $view 'Execute' 'InvokeMethod' @($record))
    $rows = @()
    if ($sql -match '^\s*SELECT') {
        while ($null -ne ($r = Invoke-Com $view 'Fetch' 'InvokeMethod' $null)) {
            $rows += [string](Invoke-Com $r 'StringData' 'GetProperty' @([int]1))
        }
    }
    [void](Invoke-Com $view 'Close' 'InvokeMethod' $null)
    , $rows
}

$db = Invoke-Com $installer 'OpenDatabase' 'InvokeMethod' @((Resolve-Path $Msi).Path, [int]1)
try {
    if ((Invoke-Sql $db "SELECT Action FROM CustomAction WHERE Action='KtSavePin'").Count -gt 0) {
        Write-Host "Taskbar pin actions already present: $Msi"
        return
    }
    $rep = Invoke-Sql $db "SELECT Sequence FROM InstallExecuteSequence WHERE Action='RemoveExistingProducts'"
    $fin = Invoke-Sql $db "SELECT Sequence FROM InstallExecuteSequence WHERE Action='InstallFinalize'"
    if ($rep.Count -eq 0 -or $fin.Count -eq 0) { throw "RemoveExistingProducts or InstallFinalize missing in $Msi" }
    $repSeq = [int]$rep[0]
    $finSeq = [int]$fin[0]
    $taken = Invoke-Sql $db "SELECT Sequence FROM InstallExecuteSequence"
    $saveSeq = $repSeq - 1
    while ($taken -contains [string]$saveSeq) { $saveSeq-- }
    $restoreSeq = [Math]::Max($finSeq, $repSeq) + 1
    while ($taken -contains [string]$restoreSeq) { $restoreSeq++ }

    # 37 = inline JScript (Target); +64 = ignore its result.
    Invoke-Sql $db "INSERT INTO CustomAction (Action, Type, Source, Target) VALUES (?, ?, ?, ?)" @('KtSavePin', 101, '', (ConvertTo-JScript $save)) | Out-Null
    Invoke-Sql $db "INSERT INTO CustomAction (Action, Type, Source, Target) VALUES (?, ?, ?, ?)" @('KtRestorePin', 101, '', (ConvertTo-JScript $restore)) | Out-Null
    # Only on an install (which an upgrade is), never on a repair or an uninstall.
    Invoke-Sql $db "INSERT INTO InstallExecuteSequence (Action, Condition, Sequence) VALUES (?, ?, ?)" @('KtSavePin', 'NOT Installed AND NOT REMOVE', $saveSeq) | Out-Null
    Invoke-Sql $db "INSERT INTO InstallExecuteSequence (Action, Condition, Sequence) VALUES (?, ?, ?)" @('KtRestorePin', 'NOT Installed AND NOT REMOVE', $restoreSeq) | Out-Null
    Invoke-Sql $db "UPDATE InstallExecuteSequence SET Condition='NOT UPGRADINGPRODUCTCODE' WHERE Action='RemoveShortcuts'" | Out-Null
    [void](Invoke-Com $db 'Commit' 'InvokeMethod' $null)
    Write-Host "Taskbar pin kept across upgrades (KtSavePin @$saveSeq, KtRestorePin @$restoreSeq, RemoveShortcuts skipped on upgrade): $Msi"
} finally {
    [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($db)
    [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($installer)
}
