param(
    [string]$BuildDir = "build/native-rive-win",
    [string]$OutDir = "src/main/resources/native",
    [string]$RiveDepsRoot = "",
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$FetchContentBaseDir = ""
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$CppDir = Join-Path $RepoRoot "src/main/cpp/rive"
$ResolvedBuild = if ([System.IO.Path]::IsPathRooted($BuildDir)) { $BuildDir } else { Join-Path $RepoRoot $BuildDir }
$ResolvedOut = if ([System.IO.Path]::IsPathRooted($OutDir)) { $OutDir } else { Join-Path $RepoRoot $OutDir }

if (-not (Get-Command g++ -ErrorAction SilentlyContinue)) {
    $winLibsBin = Join-Path $env:LOCALAPPDATA "Microsoft\WinGet\Packages\BrechtSanders.WinLibs.POSIX.UCRT_Microsoft.Winget.Source_8wekyb3d8bbwe\mingw64\bin"
    if (Test-Path (Join-Path $winLibsBin "g++.exe")) {
        $env:PATH = "$winLibsBin;$env:PATH"
    }
}

$cmakeArgs = @(
    "-S", $CppDir,
    "-B", $ResolvedBuild,
    "-DCMAKE_BUILD_TYPE=Release"
)
if (Get-Command ninja -ErrorAction SilentlyContinue) {
    $cmakeArgs += @("-G", "Ninja")
} elseif (Get-Command mingw32-make -ErrorAction SilentlyContinue) {
    $cmakeArgs += @("-G", "MinGW Makefiles")
}
if (Get-Command g++ -ErrorAction SilentlyContinue) {
    $cmakeArgs += @("-DCMAKE_C_COMPILER=gcc", "-DCMAKE_CXX_COMPILER=g++")
}
if ($JavaHome -ne "") {
    # CMake 4.5's FindJNI re-parses JAVA_HOME as CMake code, where the backslashes of a Windows path
    # ("C:\hostedtoolcache\...") are invalid escapes and abort the configure. Forward slashes work everywhere.
    $JavaHome = $JavaHome -replace '\\', '/'
    $env:JAVA_HOME = $JavaHome
    $cmakeArgs += "-DJAVA_HOME=$JavaHome"
}
if ($RiveDepsRoot -ne "") {
    $cmakeArgs += "-DRIVE_DEPS_ROOT=$RiveDepsRoot"
}
if ($FetchContentBaseDir -ne "") {
    $cmakeArgs += "-DFETCHCONTENT_BASE_DIR=$FetchContentBaseDir"
}

$env:CMAKE_BUILD_PARALLEL_LEVEL = [Environment]::ProcessorCount
& cmake @cmakeArgs
if ($LASTEXITCODE -ne 0) { throw "CMake configure failed ($LASTEXITCODE)" }

& cmake --build $ResolvedBuild --config Release --parallel
if ($LASTEXITCODE -ne 0) { throw "CMake build failed ($LASTEXITCODE)" }

$candidates = @(
    (Join-Path $ResolvedBuild "libkittytune_rive.dll"),
    (Join-Path $ResolvedBuild "Release\libkittytune_rive.dll"),
    (Join-Path $ResolvedBuild "kittytune_rive.dll"),
    (Join-Path $ResolvedBuild "Release\kittytune_rive.dll")
)
$dll = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $dll) { throw "Expected libkittytune_rive.dll was not produced in $ResolvedBuild" }

New-Item -ItemType Directory -Force -Path $ResolvedOut | Out-Null
Copy-Item $dll (Join-Path $ResolvedOut "libkittytune_rive.dll") -Force
Write-Host ("Built libkittytune_rive.dll ({0:N0} bytes) -> {1}" -f (Get-Item $dll).Length, $ResolvedOut)
