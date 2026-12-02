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
