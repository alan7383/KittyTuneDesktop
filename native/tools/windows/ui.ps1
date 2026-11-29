param(
    [Parameter(Mandatory)][ValidateSet('start', 'shot', 'click', 'rclick', 'wheel', 'key', 'type', 'stop', 'errors')][string]$Do,
    [int]$X, [int]$Y, [int]$Delta = -3, [string]$Text, [string]$Name = 'shot', [int]$Wait = 700
)
# Drives the native test build in the copied profile. Coordinates are relative to the window's top-left
# corner in physical pixels, as in the screenshots. Every input first verifies that the test window is in
# the foreground and that the point is inside it: nothing is ever sent to another application.
$ErrorActionPreference = 'Stop'
$N = 'C:\Users\alan\Tools\native-spike'; $R = "$N\profile-real"; $exe = "$N\out\KittyTune.exe"
$state = "$N\ui-state.json"; $shots = "$N\shots"; $log = "$N\ui-session.log"
if (-not ('Ui.W' -as [type])) {
Add-Type -ReferencedAssemblies System.Drawing -TypeDefinition @'
using System; using System.Runtime.InteropServices; using System.Drawing;
namespace Ui {
  public static class W {
    [StructLayout(LayoutKind.Sequential)] public struct RECT { public int L, T, R, B; }
    [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
    [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int c);
    [DllImport("user32.dll")] public static extern bool IsWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr h);
    [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] public static extern void mouse_event(uint f, int x, int y, int d, UIntPtr e);
    [DllImport("user32.dll")] public static extern void keybd_event(byte vk, byte scan, uint f, UIntPtr e);
    [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
    [DllImport("user32.dll")] public static extern IntPtr WindowFromPoint(POINT p);
    [DllImport("user32.dll")] public static extern IntPtr GetAncestor(IntPtr h, uint f);
    [StructLayout(LayoutKind.Sequential)] public struct POINT { public int X, Y; }
    public delegate bool EnumProc(IntPtr h, IntPtr l);
    [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc cb, IntPtr l);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
    /// The largest visible top-level window of a process: the main window, not the mini player or a popup.
    public static IntPtr Largest(int pid) {
      IntPtr best = IntPtr.Zero; long area = 0;
      EnumWindows((h, l) => {
        uint p; GetWindowThreadProcessId(h, out p);
        if (p == pid && IsWindowVisible(h)) { RECT r; GetWindowRect(h, out r); long a = (long)(r.R - r.L) * (r.B - r.T); if (a > area) { area = a; best = h; } }
        return true; }, IntPtr.Zero);
      return best;
    }
    public static Bitmap Capture(RECT r) {
      var b = new Bitmap(r.R - r.L, r.B - r.T);
      using (var g = Graphics.FromImage(b)) g.CopyFromScreen(r.L, r.T, 0, 0, b.Size);
      return b;
    }
  }
}
'@
}
[void][Ui.W]::SetProcessDPIAware()

function Get-TestWindow {
    if (-not (Test-Path $state)) { throw 'not started' }
    $s = Get-Content $state -Raw | ConvertFrom-Json
    $p = Get-Process -Id $s.pid -ErrorAction SilentlyContinue
    if (-not $p) { throw "test app is not running (pid $($s.pid)): it exited or crashed" }
    $p.Refresh()
    $h = [Ui.W]::Largest($p.Id)
    if ($h -eq [IntPtr]::Zero) { throw 'test app has no visible main window' }
    return @{ p = $p; h = $h }
}
function Focus-TestWindow($w) {
    # A dialog or popup of the test app itself already has the foreground: keep it there.
    $fg = [Ui.W]::GetForegroundWindow(); $fgPid = 0; [void][Ui.W]::GetWindowThreadProcessId($fg, [ref]$fgPid)
    if ($fgPid -eq $w.p.Id) { return }
    # Restore only a minimized window: SW_RESTORE would also un-maximize it and move every control.
    if ([Ui.W]::IsIconic($w.h)) { [void][Ui.W]::ShowWindow($w.h, 9) }
    [void][Ui.W]::SetForegroundWindow($w.h)
    Start-Sleep -Milliseconds 150
    if ([Ui.W]::GetForegroundWindow() -ne $w.h) {
        # Windows only lets a process take the foreground after input: a harmless Alt tap allows it.
        [Ui.W]::keybd_event(0x12, 0, 0, [UIntPtr]::Zero); [Ui.W]::keybd_event(0x12, 0, 2, [UIntPtr]::Zero)
        [void][Ui.W]::SetForegroundWindow($w.h); Start-Sleep -Milliseconds 200
    }
    $fg = [Ui.W]::GetForegroundWindow(); $fgPid = 0; [void][Ui.W]::GetWindowThreadProcessId($fg, [ref]$fgPid)
    if ($fgPid -ne $w.p.Id) { throw 'the test window is not in the foreground: input cancelled' }
}
function Move-Inside($w, $x, $y) {
    $r = New-Object Ui.W+RECT; [void][Ui.W]::GetWindowRect($w.h, [ref]$r)
    $ax = $r.L + $x; $ay = $r.T + $y
    if ($ax -lt $r.L -or $ax -ge $r.R -or $ay -lt $r.T -or $ay -ge $r.B) { throw "point $x,$y is outside the test window" }
    [void][Ui.W]::SetCursorPos($ax, $ay)
    $pt = New-Object Ui.W+POINT; $pt.X = $ax; $pt.Y = $ay
    $under = [Ui.W]::GetAncestor([Ui.W]::WindowFromPoint($pt), 2)
    $owner = 0; [void][Ui.W]::GetWindowThreadProcessId($under, [ref]$owner)
    if ($owner -ne $w.p.Id) { throw "another window covers ${x},${y}: input cancelled" }
}
function Save-Shot($w, $name) {
    Start-Sleep -Milliseconds $Wait
    $r = New-Object Ui.W+RECT; [void][Ui.W]::GetWindowRect($w.h, [ref]$r)
    New-Item -ItemType Directory -Force $shots | Out-Null
    $b = [Ui.W]::Capture($r)
    # Half size: enough to read the UI, a quarter of the pixels to look at.
    $small = New-Object System.Drawing.Bitmap $b, ([int]($b.Width / 2)), ([int]($b.Height / 2))
    $path = "$shots\$name.png"; $small.Save($path, [System.Drawing.Imaging.ImageFormat]::Png); $b.Dispose(); $small.Dispose()
    "$path  (window {0}x{1}; screenshot is half size: multiply its coordinates by 2)" -f ($r.R - $r.L), ($r.B - $r.T)
}

switch ($Do) {
    'start' {
        Get-Process | Where-Object { $_.Path -like "$N\*" } | Stop-Process -Force -ErrorAction SilentlyContinue
        Start-Sleep 1
        Remove-Item "$R\roaming\KittyTune\instance.lock", "$R\roaming\KittyTune\instance.port" -ErrorAction SilentlyContinue
        $si = New-Object Diagnostics.ProcessStartInfo 'cmd.exe'
        $si.UseShellExecute = $false; $si.CreateNoWindow = $true
        $si.EnvironmentVariables['APPDATA'] = "$R\roaming"; $si.EnvironmentVariables['LOCALAPPDATA'] = "$R\local"
        $si.Arguments = "/c `"`"$exe`" >> `"$log`" 2>&1`""
        $null = [Diagnostics.Process]::Start($si)
        $p = $null
        foreach ($i in 1..40) { Start-Sleep -Milliseconds 500; $p = Get-Process | Where-Object { $_.Path -eq $exe } | Select-Object -First 1; if ($p -and $p.MainWindowHandle -ne 0) { break } }
        @{ pid = $p.Id } | ConvertTo-Json | Set-Content $state
        Start-Sleep 3
        $w = Get-TestWindow; Focus-TestWindow $w
        [void][Ui.W]::ShowWindow($w.h, 3)  # maximized: stable coordinates between screenshots
        Save-Shot $w $Name
    }
    'shot' { $w = Get-TestWindow; Focus-TestWindow $w; Save-Shot $w $Name }
    'click' { $w = Get-TestWindow; Focus-TestWindow $w; Move-Inside $w $X $Y; [Ui.W]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); [Ui.W]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Save-Shot $w $Name }
    'rclick' { $w = Get-TestWindow; Focus-TestWindow $w; Move-Inside $w $X $Y; [Ui.W]::mouse_event(8, 0, 0, 0, [UIntPtr]::Zero); [Ui.W]::mouse_event(16, 0, 0, 0, [UIntPtr]::Zero); Save-Shot $w $Name }
    'wheel' { $w = Get-TestWindow; Focus-TestWindow $w; Move-Inside $w $X $Y; foreach ($i in 1..[math]::Abs($Delta)) { [Ui.W]::mouse_event(0x0800, 0, 0, [math]::Sign($Delta) * 120, [UIntPtr]::Zero); Start-Sleep -Milliseconds 60 }; Save-Shot $w $Name }
    'key' {
        $w = Get-TestWindow; Focus-TestWindow $w
        $vk = @{ esc = 0x1B; enter = 0x0D; space = 0x20; tab = 0x09; back = 0x08; left = 0x25; up = 0x26; right = 0x27; down = 0x28 }[$Text]
        if (-not $vk) { throw "unknown key $Text" }
        [Ui.W]::keybd_event([byte]$vk, 0, 0, [UIntPtr]::Zero); [Ui.W]::keybd_event([byte]$vk, 0, 2, [UIntPtr]::Zero); Save-Shot $w $Name
    }
    'type' {
        $w = Get-TestWindow; Focus-TestWindow $w
        Add-Type -AssemblyName System.Windows.Forms
        [System.Windows.Forms.SendKeys]::SendWait(($Text -replace '([+^%~(){}\[\]])', '{$1}'))
        Save-Shot $w $Name
    }
    'stop' { Get-Process | Where-Object { $_.Path -like "$N\*" } | Stop-Process -Force -ErrorAction SilentlyContinue; 'stopped' }
    'errors' {
        $lines = Get-Content $log -ErrorAction SilentlyContinue
        # Only what happened since the last rebuild marker.
        $mark = ($lines | Select-String -SimpleMatch '===== REBUILD' | Select-Object -Last 1)
        if ($mark) { $lines = $lines | Select-Object -Skip $mark.LineNumber }
        $hits = $lines | Select-String -Pattern 'Exception|Error|SEVERE|Missing|not registered|UnsatisfiedLink|NoClassDef' |
            Where-Object { $_.Line -notmatch '^\s*at |JobCancellation|HTTP FAILED|HttpException|Canceled|401 Unauthorized|404 Not Found' }
        "log lines: $($lines.Count); suspicious: $($hits.Count)"
        $hits | Group-Object { $_.Line.Trim() } | Sort-Object Count -Descending | Select-Object -First 25 | ForEach-Object { '{0,4}x {1}' -f $_.Count, $_.Name.Substring(0, [math]::Min(220, $_.Name.Length)) }
    }
}
