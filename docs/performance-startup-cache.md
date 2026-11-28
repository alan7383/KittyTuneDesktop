# Optional startup acceleration

Performance → Caches now offers **Faster startup**, disabled by default. It prepares a Java 25 AOT cache while playback is paused and KittyTune has been in the background for ten seconds. Returning to the app or starting playback cancels preparation. Turning it off removes the cache. The player and its appearance are unchanged.

The archive uses approximately 100 MB of extra local storage. Windows preparation took about four minutes on the tested laptop with the worker limited to one CPU core. This is a one-time cost per application/runtime change, not part of normal startup. This feature does not promise lower idle RAM or CPU.

## Implementation

- The regular launcher uses `AOTMode=auto`, so missing, damaged or incompatible archives fall back to ordinary startup.
- The cache lives in the user's `KittyTuneCache/startup-cache` directory, outside the installation. Windows uses LocalAppData; Linux follows the existing HOME/.cache convention.
- Packaging copies the existing launcher to `KittyTuneCache` with the same runtime and classpath, but without production AOT options. It gets no shortcut or file associations. MSI, Debian and RPM consume the prepared app image.
- The worker receives a fresh guest profile and a small environment allowlist. Account files and service tokens are not copied. Windows uses a separate desktop and a CPU-limited job; Linux uses a separate Xvfb display and D-Bus session at low priority. Linux needs Xvfb, dbus-run-session and util-linux.
- Recording, assembly and strict validation must all succeed. Validation checks the actual candidate filename and linked-class use before atomic activation. Metadata includes JAR timestamps/sizes, runtime identity, platform and JVM compatibility options. Cache publication/clearing is protected by a cross-process lock.
- A preparation error leaves ordinary startup available. Retry is explicit after a failure. Diagnostics are saved as `preparation.log` next to the archive. Java 21 builds and unsupported launch configurations leave the option unavailable.
- The older `optimizeWindowsStartup` script remains available for a manual cache beside the app. It selects its own archive instead of the managed per-user archive; use either the script or the settings option, not both.

## Measurements

Same-image, restarted-process comparisons of the installed 1.8.0 release. Filesystem caches were warm. Both Windows arms used identical test-only media/Zapret isolation; profiles were offline guests without playback. Every accepted slow trial was retained. The endpoint required the real main-screen draw, main router and an owned visible window; renderer and scale were checked after timing.

| Experiment | Paired runs | Cache off, median | Cache on, median |
|---|---:|---:|---:|
| Windows x64, original cache | 8 | 6.960 s | 3.701 s |
| Windows x64, invisibly prepared cache | 4 | 7.689 s | 4.094 s |
| Linux x64, GitHub runner/software graphics | 6 | 3.159 s | 1.381 s |
| Linux ARM64, GitHub runner/software graphics | 6 | 3.896 s | 1.388 s |

The original Windows comparison saved 46.8% in median wall time; paired median savings were 3.391 s (95% bootstrap interval 3.045–3.828 s). The privately prepared cache retained that improvement. Its archive occupied 101.97 MB. Three additional 30-second idle-resource pairs showed overlapping memory ranges and no reliable RAM or idle-CPU improvement. The short observations do not establish long-session memory behavior.

Linux figures describe functional CI workloads with software rendering, not physical Linux desktop performance. Both architectures passed cache creation/loading, native environment expansion, read-only image relocation and missing/corrupt/stale cache fallback in [run 46182324088](https://github.com/ilgiova237/KittyTuneDesktop/actions/runs/46182324088).

Forty additional Windows minimal-main launcher pairs tested the absent-cache path: paired median overhead +6.7 ms, bootstrap95 −21.3 to +56.2 ms. This isolates launcher/VM overhead and is not a full application benchmark. Live Windows checks also verified removal of a mapped, single-link cache file using the packaged runtime.

These are feasibility measurements, not measurements of the final packaged feature with real accounts and playback. The actual Kotlin Windows worker separately completed recording, assembly and strict validation in isolation. Project and packaging checks cover the final implementation.

Reference: [Java 25 AOT compatibility and fallback](https://docs.oracle.com/en/java/javase/25/docs/specs/man/java.html#ahead-of-time-cache).
