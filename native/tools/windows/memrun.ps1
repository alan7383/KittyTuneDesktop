param(
    [string]$Profile = 'C:\Users\alan\Tools\native-spike\profile',
    [switch]$Pages,
    [int]$TrayAfter = 0,
    [string]$Label,
    [string]$Extra = '',
    [int]$Seconds = 60,
    [switch]$Play,
    [switch]$Map,
    [string]$Exe = 'C:\Users\alan\Tools\native-spike\out\KittyTune.exe'
)
# One launch in the isolated guest profile, optionally playing rain.mp3 from the start.
# TaskMgr = private working set (Task Manager's "Memory" column), WS = working set, commit = private bytes.
$N = 'C:\Users\alan\Tools\native-spike'; $P = $Profile; $dir = Split-Path $Exe
Get-Process | Where-Object { $_.Path -like "$N\*" -or $_.Path -like "$dir\*" } | Stop-Process -Force -ErrorAction SilentlyContinue
$si = New-Object Diagnostics.ProcessStartInfo $Exe
$si.UseShellExecute = $false
$si.EnvironmentVariables['APPDATA'] = "$P\roaming"
$si.EnvironmentVariables['LOCALAPPDATA'] = "$P\local"
$si.Arguments = ($Extra + $(if ($Play) { " `"$N\rain.mp3`"" } else { '' })).Trim()
$si.RedirectStandardOutput = $true; $si.RedirectStandardError = $true
$child = [Diagnostics.Process]::Start($si)
$null = $child.StandardOutput.ReadToEndAsync(); $null = $child.StandardError.ReadToEndAsync()
Start-Sleep $Seconds
if ($TrayAfter -gt 0) {
    # Close the main window the way the title bar does: the app keeps playing from the tray.
    if (-not ('Tray.W' -as [type])) { Add-Type -Namespace Tray -Name W -MemberDefinition '[DllImport("user32.dll")] public static extern bool PostMessageW(System.IntPtr h, uint m, System.IntPtr w, System.IntPtr l);' }
    $win = Get-Process | Where-Object { $_.Path -like "$dir\*" -and $_.MainWindowHandle -ne 0 } | Select-Object -First 1
    [void][Tray.W]::PostMessageW($win.MainWindowHandle, 0x0010, [IntPtr]::Zero, [IntPtr]::Zero)
    Start-Sleep $TrayAfter
}
# The JVM launcher starts the JVM as a child process: measure the largest process of the install.
$target = Get-Process | Where-Object { $_.Path -like "$dir\*" } | Sort-Object WorkingSet64 -Descending | Select-Object -First 1
$pws = (Get-CimInstance Win32_PerfFormattedData_PerfProc_Process -Filter "IDProcess=$($target.Id)").WorkingSetPrivate
$r = & "$N\memmap.ps1" -ProcessId $target.Id -Top 8
"{0,-14} TaskMgr {1,4:N0} MB  WS {2,4:N0} MB  commit {3,4:N0} MB  | {4}" -f $Label, ($pws / 1MB), ($target.WorkingSet64 / 1MB), ($target.PrivateMemorySize64 / 1MB), ($r | Select-Object -First 1)
if ($Map) { $r | Select-Object -Skip 1 }
if ($Pages) { & "$N\wsmap.ps1" -ProcessId $target.Id }
Get-Process | Where-Object { $_.Path -like "$dir\*" } | Stop-Process -Force -ErrorAction SilentlyContinue
Start-Sleep 2
