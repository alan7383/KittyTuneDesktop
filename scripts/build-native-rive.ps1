param(
    [string]$BuildDir = "build/native-rive-win",
    [string]$OutDir = "src/main/resources/native",
    [string]$RiveDepsRoot = ""
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$CppDir = Join-Path $RepoRoot "src/main/cpp/rive"
$ResolvedBuild = Join-Path $RepoRoot $BuildDir
$ResolvedOut = Join-Path $RepoRoot $OutDir

$cmakeArgs = @(
    "-S", $CppDir,
    "-B", $ResolvedBuild,
    "-G", "Ninja",
    "-DCMAKE_BUILD_TYPE=Release"
)
if (Get-Command g++ -ErrorAction SilentlyContinue) {
    $cmakeArgs += @("-DCMAKE_C_COMPILER=gcc", "-DCMAKE_CXX_COMPILER=g++")
}
if ($RiveDepsRoot -ne "") {
    $cmakeArgs += "-DRIVE_DEPS_ROOT=$RiveDepsRoot"
}

$env:CMAKE_BUILD_PARALLEL_LEVEL = [Environment]::ProcessorCount
& cmake @cmakeArgs
if ($LASTEXITCODE -ne 0) { throw "CMake configure failed ($LASTEXITCODE)" }

& cmake --build $ResolvedBuild
if ($LASTEXITCODE -ne 0) { throw "CMake build failed ($LASTEXITCODE)" }

$dll = Join-Path $ResolvedBuild "libkittytune_rive.dll"
if (-not (Test-Path $dll)) { throw "Expected $dll was not produced" }

New-Item -ItemType Directory -Force -Path $ResolvedOut | Out-Null
Copy-Item $dll (Join-Path $ResolvedOut "libkittytune_rive.dll") -Force
Write-Host ("Built libkittytune_rive.dll ({0:N0} bytes) -> {1}" -f (Get-Item $dll).Length, $ResolvedOut)
