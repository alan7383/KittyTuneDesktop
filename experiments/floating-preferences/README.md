# Floating player preference invalidations

On nucleus-v2 at d12139aa, both the floating bar and the MainAccountScreen branch read the complete preference map. Updating an unrelated volume/effect preference therefore invalidates their composition scopes.

The change maps preferences to FloatingBarLook before exposing them to Compose and shares that reader between the bar and the main screen. Its four original settings and defaults remain unchanged.

## Regression and measurement

Windows x64, Temurin 21.0.12.1, Kotlin 2.4.21, Compose runtime 1.13.0-rc01. The harness compiles the actual baseline/current composable reader, actual preference getter/data class, and complete Prefs/AtomicFiles sources. Only AppDirs is replaced with a temporary test directory. No application profile or installed player is used.

The Compose Recomposer runs with a controlled frame clock and an empty applier. After excluded warmups, eight alternating AB/BA pairs each apply 200 unrelated updates, settling the collector/recomposer between events. Every trial also changes all four relevant settings and checks the displayed data against the actual getter.

| Composition executions after initial composition | Before, each of 8 trials | After, each of 8 trials |
|---|---:|---:|
| 200 unrelated preference updates | 200 | 0 |
| Four floating-bar setting changes | 4 | 4 |

baseline-results.json records the failing pre-fix run (both readers still used the full map); results.json records the passing run. The pre-fix gate failed because the current reader also recomposed 200 times.

This counts preference-triggered recompositions in an isolated real Compose runtime. It does not measure physical frame delivery, application CPU, RAM or GPU rendering. It does not eliminate other reasons for recomposition or affect docked-bar layouts. Visual layout code is unchanged; full packaged UI validation remains separate.

## Reproduce

With JDK 21+ and Python 3:

    python experiments/floating-preferences/run.py

The Gradle wrapper downloads the declared Kotlin/Compose dependencies. Generated sources, build output and fresh raw results go under this experiment's build/ directory. The probe compares the current working tree to the pinned baseline, so full git history must include that commit.
