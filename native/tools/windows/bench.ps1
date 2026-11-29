param([string]$Label, [string[]]$Extra = @(), [int]$Runs = 4)
$N = 'C:\Users\alan\Tools\native-spike'; $out = "$N\out"
$env:KITTYTUNE_STARTUP_LOG = '1'
$log = "$env:APPDATA\KittyTune\startup.log"
$t = @(); $ws = @(); $pv = @()
for ($i = 0; $i -lt $Runs; $i++) {
  $before = (Get-Content $log -Raw).Length
  $args2 = @("-Dskiko.library.path=$out", "-Djava.home=$out") + $Extra
  $p = Start-Process "$out\KittyTune.exe" -ArgumentList $args2 -WorkingDirectory $out -PassThru -RedirectStandardOutput "$N\bench-$Label-$i.out" -RedirectStandardError "$N\bench-$Label-$i.err"
  Start-Sleep 20
  $p.Refresh(); $ws += [int]($p.WorkingSet64/1MB); $pv += [int]($p.PrivateMemorySize64/1MB)
  $new = (Get-Content $log -Raw).Substring($before)
  $m = [regex]::Match($new, '\+\s*(\d+) ms process.*window opened'); $t += [int]$m.Groups[1].Value
  Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue; Start-Sleep 2
}
$gc = Get-Content "$Nench-$Label-0.out","$Nench-$Label-0.err" -ErrorAction SilentlyContinue | Select-String 'GC\(' 
$early = ($gc | Where-Object { [double]([regex]::Match($_.Line,'\[(\d+\.\d+)s\]').Groups[1].Value) -lt 2 }).Count
$late = ($gc | Where-Object { [double]([regex]::Match($_.Line,'\[(\d+\.\d+)s\]').Groups[1].Value) -ge 10 }).Count
"{0,-12} GCs <2s: {1}   GCs 10-20s: {2}" -f $Label, $early, $late
"{0,-12} opened(ms): {1,-24} WS(MB): {2,-22} private(MB): {3}" -f $Label, ($t -join ','), ($ws -join ','), ($pv -join ',')
