# Verify the memory trim on Linux

Compare `b33120ac` (before the fix) and [`c3d16f2d`](https://github.com/alan7383/KittyTuneDesktop/commit/c3d16f2d0d642ac7af0a1641ad03281eb489ad5f) (the fix) on the same Linux machine. The original macOS report showed 242 MB on opening, 227 MB after minimizing, and 254 MB on restoring the window. The log showed that trimming started and that GraalVM rejected the runtime change to `MaxNewSize`. The fix temporarily limits `MaxHeapFree` during the native Serial GC collection. The Linux run should establish whether the old error occurs there and whether the fixed build returns memory during the same playback and window actions. [GraalVM memory management](https://www.graalvm.org/jdk25/reference-manual/native-image/optimizations-and-performance/MemoryManagement/#serial-garbage-collector)

## Build the two native executables

Use a Linux desktop session with audio output and a window manager or compositor that supports minimization. A desktop tray or StatusNotifier host is needed for the tray scenario. Record the distro, architecture, desktop/compositor, and whether the session uses Wayland or X11. Follow the [native build prerequisites](../native/README.md#building) and use the same toolchain and build options for both revisions.

From the repository root in Bash, build in temporary worktrees.

```bash
test_dir=$(mktemp -d "${TMPDIR:-/tmp}/kittytune-linux-memory.XXXXXX")
printf 'Test files: %s\n' "$test_dir"
(
    set -e -o pipefail
    git fetch origin master
    git worktree add --detach "$test_dir/before" b33120ac
    git worktree add --detach "$test_dir/after" c3d16f2d
    for build in before after; do
        git -C "$test_dir/$build" rev-parse HEAD
        (cd "$test_dir/$build" && bash gradlew createGraalvmNativeDistributable \
            -PdesktopOnly=true --no-configuration-cache) 2>&1 | tee "$test_dir/$build-build.log"
    done
)
```

Check both build logs for the GraalVM version and `Garbage collector: Serial GC`. Use the executable from each app folder so it loads the bundled Linux libraries. `./gradlew run` uses HotSpot and exercises a different memory trim.

```bash
grep -E 'Java version:|Garbage collector:' "$test_dir"/{before,after}-build.log
```

## Launch with a test profile and collect samples

Run one KittyTune build at a time in the test session. Paste these functions into the same Bash shell as the build commands. Each launch gets a fresh profile and uses the same bundled rain audio file.

```bash
start_build() {
    local build=$1
    exe="$test_dir/$build/build/compose/binaries/main/graalvm-app/kitty-tune/KittyTune"
    test -x "$exe" || { printf 'Executable missing: %s\n' "$exe" >&2; return 1; }
    run_dir=$(mktemp -d "$test_dir/$build-run.XXXXXX") || return
    mkdir -p "$run_dir"/{config,cache,data}
    KITTYTUNE_DEBUG=1 APPDATA="$run_dir/config" LOCALAPPDATA="$run_dir/cache" \
        XDG_CONFIG_HOME="$run_dir/config" XDG_CACHE_HOME="$run_dir/cache" \
        XDG_DATA_HOME="$run_dir/data" \
        "$exe" "-Duser.home=$run_dir" "$test_dir/before/src/main/resources/raw/rain.mp3" \
        >"$run_dir/kittytune.log" 2>&1 &
    pid=$!
    printf 'KittyTune PID=%s, results=%s\n' "$pid" "$run_dir"
}

sample() {
    local proc="/proc/$pid"
    if [[ "$(readlink "$proc/exe")" != "$(readlink -f "$exe")" ]]; then
        printf 'PID %s no longer points to the test executable\n' "$pid" >&2
        return 1
    fi
    {
        printf '\n%s %s pid=%s log_lines=%s\n' "$(date -Is)" "$1" "$pid" \
            "$(wc -l < "$run_dir/kittytune.log")"
        awk '/^(Rss|Pss|Private_Dirty|Private_Clean|Swap):/' "$proc/smaps_rollup" 2>/dev/null ||
            awk '/^(VmRSS|VmSwap):/' "$proc/status"
    } | tee -a "$run_dir/memory.txt"
}

start_build before  # Use start_build after for the second build.
```

Complete first-run setup in guest mode if prompted. Open `src/main/resources/raw/rain.mp3` from the test checkout if playback did not start. Enable repeat and keep the same screen, playback, and renderer settings on both builds.

`sample` checks the executable behind the PID and captures Linux memory counters with a time and the current log line count. Use `Pss` for the process's proportional share of resident memory and `Private_Dirty` to see whether private dirty pages decreased. Keep `Rss` and `Private_Clean` for context. Record any use of the `VmRSS` and `VmSwap` fallback. Convert the kernel's `kB` counts to MiB by dividing by 1024. [Linux kernel `/proc` documentation](https://docs.kernel.org/filesystems/proc.html)

## Exercise window behavior during playback

Take each sample from a terminal or second display while the window is in the recorded state. After each restore, give the interface a few seconds to settle. If `playerctl` is available, `playerctl --player=kittytune position` before and after the wait can confirm that playback advanced. Listen for interruptions and confirm the same PID and window recovery.

1. **Visible control.** Let startup settle, with the player visible and audio playing. Run `sample visible-start`. Give focus to another window while KittyTune stays visible for 35 seconds, then run `sample visible-35s`. Expect zero new `[MemoryTrim]` release entries.
2. **Quick minimize and restore.** Minimize from the desktop and restore within five seconds. Keep the window open for 35 seconds and run `sample quick-restore`. Expect zero release entries for this cycle.
3. **Sustained minimize.** Run `sample minimize-before`. Use the desktop's minimize action and leave KittyTune minimized for at least 35 seconds. Run `sample minimize-35s` while it is still minimized, then restore and run `sample minimize-restored`. The trim should start after roughly 10 seconds, with a second allocator pass roughly eight seconds later. Repeat this cycle after restoring to check that it can trigger again.
4. **Close to tray.** Turn off **Stop music on app close** for the test profile and confirm the tray icon is available. Run `sample tray-before`, close the main window with its close button, wait at least 35 seconds, and run `sample tray-35s` before reopening. The tray path disposes the main window after about 20 seconds and requests a separate trim after disposal. Reopen using the tray icon or menu and run `sample tray-restored`. Confirm the player kept playing and the window returned.

Show the trim-related log entries for the run, then quit the test instance before launching the other revision. Use the same sequence on the second build.

```bash
grep -nE '^\[MemoryTrim\]|^NativeHeapTuning:' "$run_dir/kittytune.log"
```

## Decide what reproduced and what passed

- **Original error reproduced.** The baseline shows `[MemoryTrim] Window put away: releasing memory` followed by `Could not narrow MaxNewSize` with the immutable-option error. The baseline can still release some memory through its other cleanup. A `NativeHeapTuning:` error at startup confirms the rejected startup tuning. A release entry and its accompanying error establish the minimize-time failure.
- **Baseline runs without the error.** If the baseline repeatedly reaches the release entry without a `MaxNewSize` error, report that the original error did not reproduce on that runtime. If the baseline cannot reach the release entry, record its result as inconclusive.
- **Fixed trim verified.** In the fixed build, each sustained minimize reaches `[MemoryTrim] Committed Java heap: <before> -> <after> MiB` after the release entry. Expect a smaller committed heap on a warmed workload and zero warnings about limiting or restoring the native heap reserve. The tray path should recover after reopening, and playback should continue in both cases. Treat the size of the process-level drop as a measured result for that session.
- **Missing trigger.** If the tray check reaches the release entry and a true minimize on the same build never does, check the desktop's minimize state and note the backend. The detection goes through `isShowingOnScreen()` in [AppWindow.kt](../src/main/kotlin/com/alananasss/kittytune/core/AppWindow.kt). Run the same check in an X11 or Wayland session if available and report each result separately.
- **Small or flat result.** If the fixed build reports little change in the committed heap, give both builds the same additional UI workload, such as scrolling a populated list before returning to the player, and repeat. If the heap drops and overall RSS is flat, compare `Pss`, `Private_Dirty` and `Private_Clean` and report both observations. If the heap line is missing, verify `KITTYTUNE_DEBUG=1`, the executable path, and the collector before drawing a conclusion.

Report the full revision, architecture, compositor, GraalVM version and collector, and each scenario's samples before hiding, at 35 seconds, and after reopening. Include the relevant log lines, whether playback advanced and whether the window restored. Report separately whether the original runtime error reproduced and whether the fixed build reclaimed heap during playback. Record any scenario you could not exercise, such as tray reopening on a desktop without a tray host.
