# Application metadata generation benchmark

Windows x64, Intel i7-6700HQ, Python 3.14. Four alternating before/after pairs, each in a new Python process, with the same cached official 1.8.0 application JAR.

| Pair | Previous generator | Single archive reader |
|---|---:|---:|
| 1 | 108.027 s | 2.308 s |
| 2 | 111.477 s | 2.482 s |
| 3 | 114.011 s | 2.397 s |
| 4 | 113.339 s | 2.508 s |
| Median | 112.408 s | 2.439 s |

This is a 46.08x improvement in this build preparation step. It is not an app startup measurement or an estimate for the whole native build.

Input: `KittyTuneWindows-1.8.0.jar`, 33,355,817 bytes, SHA-256 `1b064f44a710818f0aa484f147dff6cf442d675afb4de0b927975a6deeb6623a`. The archive has 5,655 app classes. Each version generated the same 2,379 class entries, 164 resources, five Retrofit proxies and 26 JNA proxies. Parsed JSON equality was checked on every run.

The previous script reopened the archive and rebuilt its directory index for each retained class. The updated script opens it once and reuses the class bytes already read for interface discovery.

To reproduce, compare the generator at `a7f7bd925d7d38fe9d1311edc7e72f680014279d` with the updated generator in separate checkouts. Run `python native/generators/gen_app_reflect.py <jar> <output-directory>`, alternate checkout order between pairs, and compare the generated JSON. Use the same JAR for both versions.

The compiled-fixture regression checks model registration, Retrofit annotations, inherited JNA interfaces, anonymous/composable exclusions and resource filtering.
