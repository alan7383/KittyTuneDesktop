            # KittyTune Windows Auto-Updater Script
            $ErrorActionPreference = 'Stop'
            # The installed copy is the native executable and the libraries beside it (no Java runtime, no jars).
$KittyTuneRequiredFiles = @('nucleus_tao.dll', 'bin\skiko-windows-x64.dll')

function Get-KittyTuneVersion([string]$Executable) {
    if (![IO.File]::Exists($Executable)) { throw 'Installed executable is missing.' }
    $dir = [IO.Path]::GetDirectoryName($Executable)
    foreach ($file in $KittyTuneRequiredFiles) {
        $path = Join-Path $dir $file
        if (!(Test-Path -LiteralPath $path -PathType Leaf)) { throw "Installed application file is missing: $path" }
    }
    $versionFile = Join-Path $dir 'version.txt'
    if (Test-Path -LiteralPath $versionFile -PathType Leaf) {
        $version = ([IO.File]::ReadAllText($versionFile)).Trim()
        if ($version) { return $version }
    }
    $info = [Diagnostics.FileVersionInfo]::GetVersionInfo($Executable)
    $version = @($info.ProductVersion, $info.FileVersion) | Where-Object { $_ -and $_.Trim() } | Select-Object -First 1
    if (!$version) { throw 'Cannot determine the installed application version.' }
    return $version.Trim()
}

function Get-KittyTuneVersionKey([string]$Version) {
    $number = ($Version.Trim() -replace '^v', '') -replace '-.*$', ''
    $parsed = $null
    if (![Version]::TryParse($number, [ref]$parsed)) { throw "Invalid application version: $Version" }
    return '{0}.{1}.{2}.{3}' -f $parsed.Major, $parsed.Minor, [Math]::Max(0,$parsed.Build), [Math]::Max(0,$parsed.Revision)
}

function Get-KittyTuneMsiProperty([string]$Package, [string]$Property) {
    $installer = $database = $view = $record = $null
    try {
        $installer = New-Object -ComObject WindowsInstaller.Installer
        $database = $installer.OpenDatabase($Package, 0)
        $view = $database.OpenView("SELECT Value FROM Property WHERE Property = '$Property'")
        [void]$view.Execute()
        $record = $view.Fetch()
        if (!$record) { throw "Installer property $Property is missing." }
        return [string]$record.StringData(1)
    } finally {
        foreach ($item in @($record,$view,$database,$installer)) {
            if ($null -ne $item) { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($item) }
        }
    }
}

function Get-KittyTuneMsiVersion([string]$Package) {
    Get-KittyTuneMsiProperty $Package 'ProductVersion'
}

function Get-KittyTuneRelatedInstallLocations([string]$Package) {
    $upgradeCode = Get-KittyTuneMsiProperty $Package 'UpgradeCode'
    $installer = $products = $null
    try {
        $installer = New-Object -ComObject WindowsInstaller.Installer
        $products = $installer.RelatedProducts($upgradeCode)
        for ($i = 0; $i -lt $products.Count; $i++) {
            $product = $products.Item($i)
            $location = [string]$installer.ProductInfo($product, 'InstallLocation')
            if ([string]::IsNullOrWhiteSpace($location) -or ![IO.Path]::IsPathRooted($location)) {
                throw "Cannot determine the directory of registered KittyTune installation $product."
            }
            $location
        }
    } finally {
        foreach ($item in @($products, $installer)) {
            if ($null -ne $item) { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($item) }
        }
    }
}

function Assert-KittyTuneMsiTarget([string]$Package, [string]$InstallDir) {
    $target = [IO.Path]::GetFullPath($InstallDir).TrimEnd([char[]]'\/')
    foreach ($location in Get-KittyTuneRelatedInstallLocations $Package) {
        $registered = [IO.Path]::GetFullPath($location).TrimEnd([char[]]'\/')
        if (!$target.Equals($registered, [StringComparison]::OrdinalIgnoreCase)) {
            throw "KittyTune is registered in '$registered', but the running copy is in '$target'. Start the registered copy to update it, or download the portable ZIP for this copy."
        }
    }
}

function Save-KittyTuneShortcuts {
    param([string]$Executable, [string[]]$Folders = @(
        [Environment]::GetFolderPath('Desktop'),
        [Environment]::GetFolderPath('StartMenu'),
        [Environment]::GetFolderPath('CommonDesktopDirectory'),
        [Environment]::GetFolderPath('CommonStartMenu'),
        (Join-Path $env:APPDATA 'Microsoft/Internet Explorer/Quick Launch/User Pinned/TaskBar')
    ))
    $shell = New-Object -ComObject WScript.Shell
    try {
        foreach ($folder in $Folders | Select-Object -Unique) {
            if (!$folder -or !(Test-Path -LiteralPath $folder -PathType Container)) { continue }
            foreach ($file in Get-ChildItem -LiteralPath $folder -Filter '*.lnk' -File -Recurse -ErrorAction SilentlyContinue) {
                $link = $null
                try {
                    $link = $shell.CreateShortcut($file.FullName)
                    if ($link.TargetPath -and [IO.Path]::GetFullPath($link.TargetPath).Equals($Executable,[StringComparison]::OrdinalIgnoreCase)) {
                        [pscustomobject]@{Path=$file.FullName; Bytes=[IO.File]::ReadAllBytes($file.FullName)}
                    }
                } catch { Write-Warning "Could not inspect shortcut $($file.FullName): $($_.Exception.Message)" }
                finally { if ($null -ne $link) { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($link) } }
            }
        }
    } finally { [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($shell) }
}

function Restore-KittyTuneShortcuts([object[]]$Snapshot) {
    foreach ($link in $Snapshot) {
        try {
            [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($link.Path))
            [IO.File]::WriteAllBytes($link.Path, $link.Bytes)
        } catch { Write-Warning "Could not restore shortcut $($link.Path): $($_.Exception.Message)" }
    }
}

            $exePath = '@EXE@'
            $logFile = '@LOG@'
            function Log($msg) {
                $ts = Get-Date -Format "yyyy-MM-dd HH:mm:ss"
                "[$ts] $msg" | Out-File -LiteralPath $logFile -Append -Encoding utf8
            }

            Log "Starting updater for PID 2147483000"
            try {
                if (![IO.File]::Exists($exePath)) { throw 'Cannot determine the running KittyTune installation.' }
                $installDir = [IO.Path]::GetDirectoryName($exePath)
                $expectedVersion = '@VERSION@'
                if (![string]::IsNullOrWhiteSpace($expectedVersion)) {
                    $expectedKey = Get-KittyTuneVersionKey $expectedVersion
                } else {
                    $expectedVersion = Get-KittyTuneMsiVersion '@INSTALLER@'
                    $expectedKey = Get-KittyTuneVersionKey $expectedVersion
                }
                Assert-KittyTuneMsiTarget '@INSTALLER@' $installDir
            } catch {
                Log "Cannot start update: $($_.Exception.Message)"
                throw
            }
            $targetPid = 2147483000
            try {
                $proc = Get-Process -Id $targetPid -ErrorAction Stop
                Log "Waiting for process $targetPid to exit..."
                $null = $proc.WaitForExit(30000)
            } catch {
                Log "Process $targetPid is not running or already exited."
            }

            Log "Stopping processes for $exePath..."
            $bridgePath = [IO.Path]::GetFullPath((Join-Path $installDir 'app/smtc/KittyTune.exe'))
            $procs = Get-Process -Name "KittyTune", "WindowsSmtcBridge" -ErrorAction SilentlyContinue | Where-Object {
                try {
                    $processPath = [IO.Path]::GetFullPath($_.Path)
                    $processPath.Equals($exePath,[StringComparison]::OrdinalIgnoreCase) -or
                        $processPath.Equals($bridgePath,[StringComparison]::OrdinalIgnoreCase)
                }
                catch { $false }
            }
            if ($procs) {
                $procs | Stop-Process -Force -ErrorAction SilentlyContinue
                $procs | ForEach-Object {
                    try { $null = $_.WaitForExit(10000) } catch {}
                }
            }
            Start-Sleep -Seconds 2

            $shortcuts = @(Save-KittyTuneShortcuts -Executable $exePath)
            $installed = $false
            try {
                Log "Executing msiexec..."
$p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"@INSTALLER@"', '/qn', 'REINSTALLMODE=amus', ('APPLICATIONFOLDER="{0}"' -f $installDir), '/norestart', 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"@MSI_LOG@"') -Wait -PassThru -WindowStyle Hidden
Log "msiexec silent install finished with exit code $($p.ExitCode)"

# Fallback 1: If exit code 1638 (same version already installed), retry with REINSTALL=ALL
if ($p.ExitCode -eq 1638) {
    Log "Detected exit code 1638 (same version). Retrying silent reinstall..."
    $p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"@INSTALLER@"', 'REINSTALL=ALL', '/qn', 'REINSTALLMODE=amus', ('APPLICATIONFOLDER="{0}"' -f $installDir), '/norestart', 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"@MSI_LOG@"') -Wait -PassThru -WindowStyle Hidden
    Log "msiexec silent reinstall finished with exit code $($p.ExitCode)"
}

# Fallback 2: If silent install failed (e.g. 1603 due to UAC elevation required), retry with basic UI (/qb)
if ($p.ExitCode -notin @(0, 3010, 1641)) {
    Log "Silent install failed ($($p.ExitCode)). Retrying with basic UI (/qb)..."
    $p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"@INSTALLER@"', '/qb', 'REINSTALLMODE=amus', ('APPLICATIONFOLDER="{0}"' -f $installDir), '/norestart', 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"@MSI_LOG@"') -Wait -PassThru
    Log "msiexec basic UI install finished with exit code $($p.ExitCode)"
    if ($p.ExitCode -eq 1638) {
        Log "Retrying basic UI install with REINSTALL=ALL..."
        $p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"@INSTALLER@"', 'REINSTALL=ALL', '/qb', 'REINSTALLMODE=amus', ('APPLICATIONFOLDER="{0}"' -f $installDir), '/norestart', 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"@MSI_LOG@"') -Wait -PassThru
        Log "msiexec basic UI reinstall finished with exit code $($p.ExitCode)"
    }
}

# Fallback 3: Full interactive wizard if basic UI still failed
if ($p.ExitCode -notin @(0, 3010, 1641)) {
    Log "Basic UI install failed ($($p.ExitCode)). Retrying with interactive installer..."
    $p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '"@INSTALLER@"', '/norestart', 'REINSTALLMODE=amus', ('APPLICATIONFOLDER="{0}"' -f $installDir), 'MSIINSTALLPERUSER=1', 'ALLUSERS=2', 'REBOOT=ReallySuppress', '/l*v', '"@MSI_LOG@"') -Wait -PassThru
    Log "msiexec interactive install finished with exit code $($p.ExitCode)"
}
                if ($p.ExitCode -notin @(0, 3010, 1641)) { throw "Installer failed with exit code $($p.ExitCode)." }
                if ($p.ExitCode -in @(3010, 1641)) { Log 'Update installed; Windows restart is required before relaunch.'; return }
                $actualVersion = Get-KittyTuneVersion $exePath
                if ((Get-KittyTuneVersionKey $actualVersion) -ne $expectedKey) {
                    throw "Expected version $expectedVersion at $exePath, found $actualVersion."
                }
                try {
                    [IO.File]::WriteAllText((Join-Path $installDir 'version.txt'), $actualVersion + [Environment]::NewLine)
                } catch { Log "Could not refresh version.txt: $($_.Exception.Message)" }
                $installed = $true
            } catch {
                Log "Update failed: $($_.Exception.Message)"
                throw
            } finally { Restore-KittyTuneShortcuts -Snapshot $shortcuts }
            if ($installed) {
                Log "Relaunching verified version $actualVersion from $exePath"
                Start-Process -FilePath $exePath
            }
            Log "Updater script finished."
