# Windows native-image comparison, 29 November 2026

The startup gain here belongs to Alan's Native Image implementation. The Windows manifest restores display-scale parity. These results compare the normal native build with the same-source JVM app; they do not measure a startup improvement caused by the manifest alone.

| Metric | JVM | Native |
|---|---:|---:|
| Startup median, 8 runs | 6.89 s | 1.37 s |
| Empirical startup p95 | 7.35 s | 1.47 s |
| Resident working set, process tree | 347.2 MB | 217.6 MB |
| Private resident working set | 230.1 MB | 57.2 MB |
| Private committed memory | 251.6 MB | 304.6 MB |
| Idle process CPU, equivalent cores | 0.277 | 0.220 |

MB are decimal. Resource values are medians of three independent 60-second trials per mode, using the second half of each trial. Private resident memory is sampled once per second; CPU is the process-tree CPU-time delta divided by elapsed wall time. Resident working set includes file-backed pages; committed memory is a different metric and is higher in the native build. GPU memory is excluded.

Startup uses eight alternating AB/BA pairs after warmups. The endpoint requires a newly written main-content draw mark, the main-screen route mark and a visible KittyTune window. A copied seed's previous startup log is removed before every launch. Timing is external with a 20 ms polling interval. The median of paired startup savings is 5.54 s; its paired bootstrap 95% interval is 5.08–5.87 s. The p95 above is descriptive for eight observations.

Hardware: i7-6700HQ, Intel HD Graphics 530, OpenGL, driver 26.20.100.7870. Both modes loaded the same graphics-driver modules. Every window had 120 DPI and a 1213 x 621 client area. The original native executable had no manifest and produced 96 DPI and different dimensions on this 125% display.

The JVM uses the official bundled Zulu 25.0.5.1 runtime with the CI-built unshrunk application classpath. Native uses GraalVM CE 25.5.5.0.3, a portable CPU target and normal reporting. The experimental build includes the DPI manifest and all system locales. Native build: https://github.com/ilgiova237/KittyTuneDesktop/actions/runs/46257489988 .

Both modes run with an isolated returning guest profile, the same external font, no account and no playback. The existing startup-training guards disable OS registration, SMTC, global shortcuts and Zapret for both. The benchmark-only main-source change prevents automatic exit at first show; an optional thread-dump path stays disabled during timed trials. Background load is checked before launch and both processes run below normal priority. Helper processes are included.

A separate diagnostic build was excluded from the final measurements. Its missing-registration warning mode printed many optional native-library probes during JavaCPP initialization and distorted CPU observations. A normal-build thread dump showed the JavaCPP deallocator waiting; the repeated normal-build trials did not reproduce the apparent CPU regression.

Raw paired timings, trial medians, build identifiers and conditions are in windows-native-2026-11-29.json. Full logs and subsecond samples remain on the test machine.

Scope: warm-filesystem Windows guest startup and visible idle UI. These numbers do not cover physical playback, protected tracks, imports, a populated library, Linux native AWT/D-Bus or macOS. This is an experimental build, not an installer or a release-package size comparison.
