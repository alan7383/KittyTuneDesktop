# KittyTune: moves a Windows installation from the JVM build (1.x) to the native build (2.x).
#
# Started by UpdateManager.startWindowsMigration just before KittyTune 1.x exits. The native MSI shares the
# JVM one's UpgradeCode, so installing it removes 1.x, but it installs into its own folder
# (%LOCALAPPDATA%\Programs\KittyTune) and has no JVM launcher files. The regular updater script checks for
# exactly those files, which is why this separate script exists. It:
#   1. waits for KittyTune 1.x to exit and stops what is left of it;
#   2. notes the shortcuts that open the old executable;
#   3. installs the MSI where the package installs itself;
#   4. finds the new executable and checks it is the expected version of the native build;
#   5. points the noted shortcuts at it;
#   6. removes the old installation folder and what the JVM build unpacked into the user's folders;
#   7. starts KittyTune 2.x.
# On failure, whichever copy still exists is started again and a message says where the log is.
param(
    [Parameter(Mandatory = $true)][int]$TargetPid,
    [Parameter(Mandatory = $true)][string]$Installer,
    [Parameter(Mandatory = $true)][string]$OldExe,
    [Parameter(Mandatory = $true)][string]$ExpectedVersion,
    [Parameter(Mandatory = $true)][string]$LogFile,
    [Parameter(Mandatory = $true)][string]$MsiLog,
    [string]$CleanupList = '',
    [string]$FailureMessage = 'KittyTune could not finish moving to version 2.'
)

$ErrorActionPreference = 'Stop'

# Files every native installation has beside its executable (see windows-install-support.ps1 in 2.x).
$NativeMarkers = @('nucleus_tao.dll', 'bin\skiko-windows-x64.dll')

function Log([string]$Message) {
    $stamp = Get-Date -Format 'yyyy-MM-dd HH:mm:ss'
    try { "[$stamp] $Message" | Out-File -LiteralPath $LogFile -Append -Encoding utf8 } catch {}
}

function Get-VersionKey([string]$Version) {
    $number = ($Version.Trim() -replace '^v', '') -replace '-.*$', ''
    $parsed = $null
    if (![Version]::TryParse($number, [ref]$parsed)) { throw "Invalid application version: $Version" }
    return '{0}.{1}.{2}' -f $parsed.Major, $parsed.Minor, [Math]::Max(0, $parsed.Build)
}

function Test-NativeInstall([string]$Executable) {
    if (![IO.File]::Exists($Executable)) { return $false }
    $dir = [IO.Path]::GetDirectoryName($Executable)
    foreach ($marker in $NativeMarkers) {
        if (!(Test-Path -LiteralPath (Join-Path $dir $marker) -PathType Leaf)) { return $false }
    }
    return $true
}

function Get-NativeVersion([string]$Executable) {
    $versionFile = Join-Path ([IO.Path]::GetDirectoryName($Executable)) 'version.txt'
    if (Test-Path -LiteralPath $versionFile -PathType Leaf) {
        $version = ([IO.File]::ReadAllText($versionFile)).Trim()
        if ($version) { return $version }
    }
    $info = [Diagnostics.FileVersionInfo]::GetVersionInfo($Executable)
    $version = @($info.ProductVersion, $info.FileVersion) | Where-Object { $_ -and $_.Trim() } | Select-Object -First 1
    if (!$version) { throw "Cannot determine the version of $Executable." }
    return $version.Trim()
}

function Get-MsiProperty([string]$Package, [string]$Property) {
    $installer = $database = $view = $record = $null
    try {
        $installer = New-Object -ComObject WindowsInstaller.Installer
        $database = $installer.OpenDatabase($Package, 0)
        $view = $database.OpenView("SELECT Value FROM Property WHERE Property = '$Property'")
        [void]$view.Execute()
        $record = $view.Fetch()
        if (!$record) { return $null }
        return [string]$record.StringData(1)
    } finally {
        foreach ($item in @($record, $view, $database, $installer)) {
            if ($null -ne $item) { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($item) }
        }
    }
}

# Where Windows says the installed product lives, for every product sharing the package's UpgradeCode.
function Get-RegisteredLocations([string]$UpgradeCode) {
    if (!$UpgradeCode) { return @() }
    $installer = $products = $null
    $locations = @()
    try {
        $installer = New-Object -ComObject WindowsInstaller.Installer
        $products = $installer.RelatedProducts($UpgradeCode)
        for ($i = 0; $i -lt $products.Count; $i++) {
            try {
                $location = [string]$installer.ProductInfo($products.Item($i), 'InstallLocation')
                if ($location -and [IO.Path]::IsPathRooted($location)) { $locations += $location }
            } catch {}
        }
    } catch {
        Log "Could not list the registered installations: $($_.Exception.Message)"
    } finally {
        foreach ($item in @($products, $installer)) {
            if ($null -ne $item) { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($item) }
        }
    }
    return $locations
}

function Find-NativeExe([string[]]$Roots) {
    foreach ($root in $Roots | Where-Object { $_ } | Select-Object -Unique) {
        if (!(Test-Path -LiteralPath $root -PathType Container)) { continue }
        $candidates = @(Get-ChildItem -LiteralPath $root -Filter 'KittyTune.exe' -File -Recurse -Depth 2 -ErrorAction SilentlyContinue |
            Sort-Object { $_.FullName.Length })
        foreach ($candidate in $candidates) {
            if (Test-NativeInstall $candidate.FullName) { return $candidate.FullName }
        }
    }
    return $null
}

function Get-ShortcutFolders {
    @(
        [Environment]::GetFolderPath('Desktop'),
        [Environment]::GetFolderPath('StartMenu'),
        [Environment]::GetFolderPath('CommonDesktopDirectory'),
        [Environment]::GetFolderPath('CommonStartMenu'),
        (Join-Path $env:APPDATA 'Microsoft\Internet Explorer\Quick Launch\User Pinned\TaskBar'),
        (Join-Path $env:APPDATA 'Microsoft\Internet Explorer\Quick Launch\User Pinned\StartMenu')
    ) | Where-Object { $_ -and (Test-Path -LiteralPath $_ -PathType Container) } | Select-Object -Unique
}

# Shortcuts (.lnk) whose target is $Executable.
function Find-Shortcuts([string]$Executable) {
    $shell = New-Object -ComObject WScript.Shell
    $found = @()
    try {
        foreach ($folder in Get-ShortcutFolders) {
            foreach ($file in Get-ChildItem -LiteralPath $folder -Filter '*.lnk' -File -Recurse -ErrorAction SilentlyContinue) {
                $link = $null
                try {
                    $link = $shell.CreateShortcut($file.FullName)
                    if ($link.TargetPath -and [IO.Path]::GetFullPath($link.TargetPath).Equals($Executable, [StringComparison]::OrdinalIgnoreCase)) {
                        $found += $file.FullName
                    }
                } catch {
                    Log "Could not read shortcut $($file.FullName): $($_.Exception.Message)"
                } finally {
                    if ($null -ne $link) { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($link) }
                }
            }
        }
    } finally { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($shell) }
    return $found
}

function Update-Shortcuts([string[]]$Paths, [string]$Executable) {
    $shell = New-Object -ComObject WScript.Shell
    try {
        foreach ($path in $Paths) {
            if (!(Test-Path -LiteralPath $path -PathType Leaf)) { continue } # removed with 1.x: the MSI made its own
            $link = $null
            try {
                $link = $shell.CreateShortcut($path)
                $link.TargetPath = $Executable
                $link.WorkingDirectory = [IO.Path]::GetDirectoryName($Executable)
                $link.IconLocation = "$Executable,0"
                $link.Save()
                Log "Shortcut now opens KittyTune 2: $path"
            } catch {
                Log "Could not update shortcut ${path}: $($_.Exception.Message)"
            } finally {
                if ($null -ne $link) { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($link) }
            }
        }
    } finally { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($shell) }
}

function Stop-OldKittyTune([string]$Directory) {
    $prefix = $Directory.TrimEnd('\') + '\'
    $procs = Get-Process -Name 'KittyTune', 'WindowsSmtcBridge' -ErrorAction SilentlyContinue | Where-Object {
        try { [IO.Path]::GetFullPath($_.Path).StartsWith($prefix, [StringComparison]::OrdinalIgnoreCase) } catch { $false }
    }
    if ($procs) {
        $procs | Stop-Process -Force -ErrorAction SilentlyContinue
        $procs | ForEach-Object { try { $null = $_.WaitForExit(10000) } catch {} }
    }
}

function Invoke-Msi([string[]]$Mode) {
    $arguments = @('/i', "`"$Installer`"") + $Mode + @('/norestart', 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', "`"$MsiLog`"")
    $p = Start-Process -FilePath 'msiexec.exe' -ArgumentList $arguments -Wait -PassThru -WindowStyle Hidden
    Log "msiexec $($Mode -join ' ') finished with exit code $($p.ExitCode)"
    return $p.ExitCode
}

# The old installation folder may only be removed when it is clearly the JVM build's own folder.
function Test-RemovableOldFolder([string]$Folder, [string]$NewExe) {
    if (!$Folder -or !(Test-Path -LiteralPath $Folder -PathType Container)) { return $false }
    $full = [IO.Path]::GetFullPath($Folder).TrimEnd('\')
    if ($full.Length -le 3) { return $false } # a drive root
    if ([IO.Path]::GetFileName($full) -notmatch '^KittyTune') { return $false }
    foreach ($protected in @($env:USERPROFILE, $env:LOCALAPPDATA, $env:APPDATA, $env:ProgramFiles, ${env:ProgramFiles(x86)})) {
        if ($protected -and $full.Equals([IO.Path]::GetFullPath($protected).TrimEnd('\'), [StringComparison]::OrdinalIgnoreCase)) { return $false }
    }
    if ($NewExe -and [IO.Path]::GetFullPath($NewExe).StartsWith($full + '\', [StringComparison]::OrdinalIgnoreCase)) { return $false }
    # Never the user's data: settings live in %APPDATA%\KittyTune and caches in %LOCALAPPDATA%\KittyTuneCache.
    foreach ($data in @((Join-Path $env:APPDATA 'KittyTune'), (Join-Path $env:LOCALAPPDATA 'KittyTuneCache'))) {
        $dataFull = [IO.Path]::GetFullPath($data).TrimEnd('\')
        if ($full.Equals($dataFull, [StringComparison]::OrdinalIgnoreCase) -or
            $dataFull.StartsWith($full + '\', [StringComparison]::OrdinalIgnoreCase)) { return $false }
    }
    return $true
}

function Remove-Leftovers([string]$ListFile) {
    if (!$ListFile -or !(Test-Path -LiteralPath $ListFile -PathType Leaf)) { return }
    foreach ($line in [IO.File]::ReadAllLines($ListFile)) {
        $space = $line.IndexOf(' ')
        if ($space -lt 1) { continue }
        $kind = $line.Substring(0, $space)
        $path = $line.Substring($space + 1)
        if (![IO.Path]::IsPathRooted($path) -or $path.TrimEnd('\').Length -le 3) { continue }
        if ($env:USERPROFILE -and $path.TrimEnd('\').Equals($env:USERPROFILE.TrimEnd('\'), [StringComparison]::OrdinalIgnoreCase)) { continue }
        try {
            if ($kind -eq 'rm' -and (Test-Path -LiteralPath $path)) {
                Remove-Item -LiteralPath $path -Recurse -Force
                Log "Removed $path"
            } elseif ($kind -eq 'prune' -and (Test-Path -LiteralPath $path -PathType Container) -and
                      !(Get-ChildItem -LiteralPath $path -Force | Select-Object -First 1)) {
                Remove-Item -LiteralPath $path -Force
                Log "Removed empty $path"
            }
        } catch {
            Log "Could not remove ${path}: $($_.Exception.Message)"
        }
    }
    Remove-Item -LiteralPath $ListFile -Force -ErrorAction SilentlyContinue
}

function Show-Failure {
    try {
        Add-Type -AssemblyName System.Windows.Forms
        [void][System.Windows.Forms.MessageBox]::Show("$FailureMessage`n`n$LogFile", 'KittyTune',
            [System.Windows.Forms.MessageBoxButtons]::OK, [System.Windows.Forms.MessageBoxIcon]::Warning)
    } catch {}
}

$newExe = $null
Log "Moving KittyTune to the native build $ExpectedVersion (from $OldExe, PID $TargetPid)"
try {
    $expectedKey = Get-VersionKey $ExpectedVersion
    $OldExe = [IO.Path]::GetFullPath($OldExe)
    $oldDir = [IO.Path]::GetDirectoryName($OldExe)
    # Recorded before the install removes it: whether the old folder holds the JVM launcher.
    $oldIsJvmBuild = (Test-Path -LiteralPath (Join-Path $oldDir 'app\KittyTune.cfg') -PathType Leaf) -or
        (Test-Path -LiteralPath (Join-Path $oldDir 'runtime') -PathType Container)

    try {
        $proc = Get-Process -Id $TargetPid -ErrorAction Stop
        Log 'Waiting for KittyTune 1 to exit...'
        $null = $proc.WaitForExit(30000)
    } catch { Log 'KittyTune 1 has already exited.' }
    Stop-OldKittyTune $oldDir
    Start-Sleep -Seconds 2

    $shortcuts = @(Find-Shortcuts $OldExe)
    Log "Shortcuts opening KittyTune 1: $($shortcuts.Count)"

    $code = Invoke-Msi @('/qn')
    if ($code -notin @(0, 3010, 1641)) {
        Log 'Silent install failed, retrying with the basic interface (elevation may be needed).'
        $code = Invoke-Msi @('/qb')
    }
    if ($code -notin @(0, 3010, 1641)) {
        Log 'Basic install failed, opening the installer.'
        $p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', "`"$Installer`"", '/norestart', '/l*v', "`"$MsiLog`"") -Wait -PassThru
        $code = $p.ExitCode
        Log "Interactive install finished with exit code $code"
    }
    if ($code -notin @(0, 3010, 1641)) { throw "The installer failed with exit code $code." }

    $roots = @(Get-RegisteredLocations (Get-MsiProperty $Installer 'UpgradeCode'))
    $roots += @(
        (Join-Path $env:LOCALAPPDATA 'Programs\KittyTune'),
        (Join-Path $env:LOCALAPPDATA 'Programs\kittytune'),
        $oldDir,
        (Join-Path $env:ProgramFiles 'KittyTune')
    )
    $newExe = Find-NativeExe $roots
    if (!$newExe) { throw 'The native KittyTune executable was not found after the install.' }
    $actual = Get-NativeVersion $newExe
    if ((Get-VersionKey $actual) -ne $expectedKey) { throw "Expected version $ExpectedVersion at $newExe, found $actual." }
    Log "KittyTune $actual is installed at $newExe"

    Update-Shortcuts $shortcuts $newExe

    if ($code -in @(3010, 1641)) {
        Log 'Windows needs a restart to finish; the old folder is left for now.'
    } elseif ($oldIsJvmBuild -and (Test-RemovableOldFolder $oldDir $newExe)) {
        try {
            Remove-Item -LiteralPath $oldDir -Recurse -Force
            Log "Removed the old installation folder $oldDir"
        } catch { Log "Could not remove the old installation folder ${oldDir}: $($_.Exception.Message)" }
    }
    Remove-Leftovers $CleanupList
    Remove-Item -LiteralPath $Installer -Force -ErrorAction SilentlyContinue

    if ($code -notin @(3010, 1641)) {
        Log "Starting KittyTune $actual"
        Start-Process -FilePath $newExe -WorkingDirectory ([IO.Path]::GetDirectoryName($newExe))
    }
    Log 'Migration finished.'
} catch {
    Log "Migration failed: $($_.Exception.Message)"
    $fallback = @($newExe, $OldExe) | Where-Object { $_ -and [IO.File]::Exists($_) } | Select-Object -First 1
    if ($fallback) {
        Log "Starting $fallback"
        try { Start-Process -FilePath $fallback } catch {}
    }
    Show-Failure
    exit 1
}
