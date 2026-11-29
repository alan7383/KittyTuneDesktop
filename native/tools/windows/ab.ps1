param([int]$Runs = 5)
# Interleaved launches so background load hits every variant equally. Mark: "window opened (first shown)".
$N = 'C:\Users\alan\Tools\native-spike'; $exp = 'C:\Users\alan\AppData\Local\Temp\claude\3b18085b57300931\a95a13d5-9f1f-47a9-9cfb-598ffc6a327d\scratchpad\exp'
$variants = [ordered]@{
  'jvm'     = @{ exe = "$exp\A\KittyTune.exe"; args = @() }
  'native'  = @{ exe = "$N\out\KittyTune.exe"; args = @() }
}
$env:KITTYTUNE_STARTUP_LOG = '1'
$log = "$env:APPDATA\KittyTune\startup.log"
$res = @{}; foreach ($k in $variants.Keys) { $res[$k] = @{ t = @(); ws = @(); pv = @() } }
for ($i = 0; $i -lt $Runs; $i++) {
  foreach ($k in $variants.Keys) {
    $v = $variants[$k]
    $before = (Get-Content $log -Raw).Length
    $sp = @{ FilePath = $v.exe; PassThru = $true; WorkingDirectory = (Split-Path $v.exe) }
    if ($v.args.Count) { $sp.ArgumentList = $v.args }
    $p = Start-Process @sp
    Start-Sleep 18
    $new = (Get-Content $log -Raw).Substring($before)
    $m = [regex]::Match($new, '\+\s*(\d+) ms process.*window opened')
    $res[$k].t += [int]$m.Groups[1].Value
    $procs = Get-Process | Where-Object { $_.Path -eq $v.exe -or ($_.Path -and $_.Path.StartsWith((Split-Path $v.exe) + '\runtime')) }
    $main = $procs | Sort-Object WorkingSet64 -Descending | Select-Object -First 1
    $res[$k].ws += [int]($main.WorkingSet64/1MB); $res[$k].pv += [int]($main.PrivateMemorySize64/1MB)
    $procs | Stop-Process -Force -ErrorAction SilentlyContinue
    Get-Process | Where-Object { $_.Path -like "$exp\*" -or $_.Path -like "$N\*" } | Stop-Process -Force -ErrorAction SilentlyContinue
    Start-Sleep 3
  }
}
function Med($a) { $s = $a | Sort-Object; $s[[int][math]::Floor($s.Count/2)] }
foreach ($k in $variants.Keys) { "{0,-8} opened median {1,5} ms  [{2}]   WS median {3} MB   private median {4} MB" -f $k, (Med $res[$k].t), ($res[$k].t -join ','), (Med $res[$k].ws), (Med $res[$k].pv) }
