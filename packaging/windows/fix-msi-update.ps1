<#
  Lets the in-app update work from 2.0.0 and 2.1.0, and gives it what it needs from here on.

  Before installing, the updater asks Windows where every product with the package's UpgradeCode lives, so that a
  copy running elsewhere is not updated by mistake. electron-builder's package never records that folder: the
  updater built into 2.0.0 and 2.1.0 gets an empty answer and gives up. That updater is on people's machines and
  cannot be changed, only what it reads in the package it downloads can:

  - the package takes a new UpgradeCode, under which nothing is registered yet, so the old updater goes on;
  - the Upgrade table keeps its rows for the former code, so 1.x, 2.0.0 and 2.1.0 are still replaced, and gets the
    same rows for the new one;
  - ARPINSTALLLOCATION is set, so this version and the next ones do record their folder.

  The new code is final: changing it again would leave two versions side by side unless this one joins the table.

  Usage: fix-msi-update.ps1 -Msi <path to .msi>
#>
param([Parameter(Mandatory)][string]$Msi)
$ErrorActionPreference = 'Stop'
$formerCode = '{6F8D30E5-7971-4A7B-A19C-49FB1E5B1234}'
$code = '{68788D81-AA45-4FFD-9C12-133F6E1AA970}'

$installer = New-Object -ComObject WindowsInstaller.Installer
function Invoke-Com($target, [string]$name, [string]$kind, [object[]]$arguments) {
    $target.GetType().InvokeMember($name, [Reflection.BindingFlags]::$kind, $null, $target, $arguments)
}
# Rows come back as arrays of $columns strings.
function Invoke-Sql($db, [string]$sql, [object[]]$params, [int]$columns = 0) {
    $view = Invoke-Com $db 'OpenView' 'InvokeMethod' @($sql)
    $record = $null
    if ($params) {
        $record = Invoke-Com $installer 'CreateRecord' 'InvokeMethod' @([int]$params.Count)
        for ($i = 0; $i -lt $params.Count; $i++) {
            if ($null -eq $params[$i]) { continue }
            if ($params[$i] -is [int]) { [void](Invoke-Com $record 'IntegerData' 'SetProperty' @([int]($i + 1), [int]$params[$i])) }
            else { [void](Invoke-Com $record 'StringData' 'SetProperty' @([int]($i + 1), [string]$params[$i])) }
        }
    }
    [void](Invoke-Com $view 'Execute' 'InvokeMethod' @($record))
    $rows = New-Object Collections.ArrayList
    while ($columns -gt 0 -and $null -ne ($r = Invoke-Com $view 'Fetch' 'InvokeMethod' $null)) {
        [void]$rows.Add(@(1..$columns | ForEach-Object { [string](Invoke-Com $r 'StringData' 'GetProperty' @([int]$_)) }))
    }
    [void](Invoke-Com $view 'Close' 'InvokeMethod' $null)
    , $rows
}

$db = Invoke-Com $installer 'OpenDatabase' 'InvokeMethod' @((Resolve-Path $Msi).Path, [int]1)
try {
    $current = (Invoke-Sql $db "SELECT ``Value`` FROM ``Property`` WHERE ``Property``='UpgradeCode'" $null 1)[0][0]
    if ($current -eq $code) { Write-Host "Update identity already set: $Msi"; return }
    if ($current -ne $formerCode) { throw "Unexpected UpgradeCode $current in $Msi" }
    [void](Invoke-Sql $db "UPDATE ``Property`` SET ``Value``='$code' WHERE ``Property``='UpgradeCode'")

    # Each row needs a property of its own: FindRelatedProducts fills one per row.
    $secure = (Invoke-Sql $db "SELECT ``Value`` FROM ``Property`` WHERE ``Property``='SecureCustomProperties'" $null 1)[0][0]
    $rows = Invoke-Sql $db "SELECT ``VersionMin``,``VersionMax``,``Language``,``Attributes``,``ActionProperty`` FROM ``Upgrade``" $null 5
    if ($rows.Count -ne 2) { throw "Expected an upgrade row and a downgrade row in $Msi, found $($rows.Count)" }
    $conditions = Invoke-Sql $db 'SELECT `Condition`,`Description` FROM `LaunchCondition`' $null 2
    foreach ($row in $rows) {
        $property = $row[4] -replace '^WIX_', 'KT_'
        $values = @($code) + @($row[0..2] | ForEach-Object { if ($_) { $_ } else { $null } }) + @([int]$row[3], $property)
        [void](Invoke-Sql $db 'INSERT INTO `Upgrade` (`UpgradeCode`,`VersionMin`,`VersionMax`,`Language`,`Attributes`,`ActionProperty`) VALUES (?, ?, ?, ?, ?, ?)' $values)
        $secure += ";$property"
        # An older package refuses to replace a newer one, whichever code that one has.
        foreach ($condition in $conditions) {
            if ($condition[0] -match "\b$($row[4])\b") {
                [void](Invoke-Sql $db 'INSERT INTO `LaunchCondition` (`Condition`,`Description`) VALUES (?, ?)' @(($condition[0] -replace "\b$($row[4])\b", $property), $condition[1]))
            }
        }
    }
    [void](Invoke-Sql $db "UPDATE ``Property`` SET ``Value``='$secure' WHERE ``Property``='SecureCustomProperties'")

    # 51 = set a property. After CostFinalize, which resolves the folder, and before RegisterProduct, which records it.
    $order = @{}
    $actions = Invoke-Sql $db 'SELECT `Action`,`Sequence` FROM `InstallExecuteSequence`' $null 2
    foreach ($row in $actions) { $order[$row[0]] = [int]$row[1] }
    $sequence = $order['CostFinalize'] + 1
    while ($order.Values -contains $sequence) { $sequence++ }
    if (!$order['CostFinalize'] -or $sequence -ge $order['RegisterProduct']) { throw "No place to record the folder in $Msi" }
    [void](Invoke-Sql $db 'INSERT INTO `CustomAction` (`Action`,`Type`,`Source`,`Target`) VALUES (?, ?, ?, ?)' @('KtInstallLocation', 51, 'ARPINSTALLLOCATION', '[APPLICATIONFOLDER]'))
    [void](Invoke-Sql $db 'INSERT INTO `InstallExecuteSequence` (`Action`,`Sequence`) VALUES (?, ?)' @('KtInstallLocation', $sequence))
    [void](Invoke-Com $db 'Commit' 'InvokeMethod' $null)
    Write-Host "Update identity set, folder recorded at $sequence : $Msi"
} finally {
    [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($db)
    [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($installer)
}
