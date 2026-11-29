$ErrorActionPreference = 'Stop'
$testRoot = Join-Path $PSScriptRoot '../../build/native-manifest-test'
New-Item -ItemType Directory -Force -Path $testRoot | Out-Null
$source = Join-Path $testRoot 'dpi.c'
$exe = Join-Path $testRoot 'dpi.exe'
@'
#define _WIN32_WINNT 0x0A00
#include <windows.h>
#include <stdio.h>
int main(void) {
    DPI_AWARENESS_CONTEXT context = GetThreadDpiAwarenessContext();
    printf("%d %d\n", GetAwarenessFromDpiAwarenessContext(context),
        AreDpiAwarenessContextsEqual(context, DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2));
    return 0;
}
'@ | Set-Content -LiteralPath $source -Encoding utf8
& cl.exe /nologo /O2 $source user32.lib /link /MANIFEST:NO "/OUT:$exe"
if ($LASTEXITCODE -ne 0) { throw 'DPI probe compilation failed.' }
$before = (& $exe).Trim()
if ($before -ne '0 0') { throw "Expected an unaware baseline, got $before" }
& (Join-Path $PSScriptRoot '../tools/windows/embed-manifest.ps1') -Executable $exe
$after = (& $exe).Trim()
if ($after -ne '2 1') { throw "Expected PerMonitorV2, got $after" }
Write-Host "DPI awareness: $before -> $after"
