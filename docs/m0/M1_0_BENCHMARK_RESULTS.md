# M1.0 startup benchmark — 2026-11-29

## Scope and identity

This is an initial startup measurement of the isolated, optimized, profileable `app.nimbule.m0bench` variant. It does not measure the older daily `app.nimbule.debug` build or widget workloads. The production source anchor is `23055e09cabd7144a6c3c4949ef580533006bee3`; benchmark harness changes are test-only. The benchmark APK is signed by the local debug key and remains a separate package. The daily package was not overwritten or uninstalled.

The Macrobenchmark test module uses AndroidX Macrobenchmark 1.5.0. Its `m0Bench` target is non-debuggable and minified, with `profileable android:shell=true`; test APK is `app.nimbule.benchmark`. The target has `ProfileInstaller` 1.4.1 for benchmark profile commands. Build variants and checksum/lock metadata were updated locally. Raw traces and device captures remain in `%TEMP%`, outside the repository.

Final offline verification on 2026-11-29: `:app:assembleM0Bench :macrobenchmark:assembleM0Bench --offline --no-configuration-cache` succeeded in 50 seconds (79 actionable tasks; 4 executed, 75 up-to-date). The currently installed target APK matches the current build artifact byte-for-byte: 12,262,747 bytes, SHA-256 `B91200E3D29585A9D192ACF1E9C2707D20EF625130D79767E4D72F17C185F40D`. The current benchmark test APK is 46,438,373 bytes, SHA-256 `F426AAC966D9CB1BE341F277BDCB7CCB54D5A44B7BB1A21FE6C0EC15EDF05514`. `git diff --check` passed. The earlier startup runs used this package ID and variant, but an APK hash was not recorded immediately before those runs, so exact run-to-artifact byte identity cannot be proven retroactively.

## Results

| Method | Workload | Repetitions | Result | Interpretation |
|---|---|---:|---|---|
| AndroidX Macrobenchmark | Initial warm startup, before M0Bench widgets were re-added | 10 | TTID median 433.69 ms; min 352.03 ms; max 1,130.39 ms; coefficient of variation 0.466 | One high outlier. JSON/traces are under `%TEMP%\nimbule-m1-warm-startup-2026-11-29\app.nimbule.benchmark\`. |
| AndroidX Macrobenchmark | Warm startup after widget placement, same metric and compilation mode | 10 | TTID median 365.98 ms; min 296.27 ms; max 482.17 ms; standard deviation 59.58 ms; coefficient of variation 0.163 | 11 M0Bench instances present. Separate sample; the difference from the first run cannot be attributed to widget placement. JSON/traces are under `%TEMP%\nimbule-m1-warm-startup-widgets-2026-11-29\app.nimbule.benchmark\`. |
| Host ADB | `am force-stop` followed by `am start -W` | 20 | TotalTime median 638 ms; mean 643.1 ms; p90 693 ms; min 589 ms; max 747 ms; all 20 status `ok` | Cold-process launch with filesystem/kernel caches likely warm. This is not Macrobenchmark cold startup and `TotalTime` is not directly interchangeable with TTID. Raw output and CSV are in `%TEMP%\nimbule-m1-cold-start-2026-11-29\`. |

The AndroidX cold-start case did not complete under HyperOS: its UiAutomation shell received only the `Broadcasting...` line for the profile/shader-cache broadcast, while AndroidX requires a parsed broadcast result. A direct host ADB broadcast returned a result, but that does not repair the Macrobenchmark runner path. Do not report a Macrobenchmark cold-start value from this attempt.

## Device and workload conditions

- Redmi 13 5G (`2406ERN9CI`, `breeze_in`), Android 16/API 36, HyperOS `OS3.0.304.0.WNUINXM`; ART APEX version code 374200420.
- Initial sample battery snapshot: 65%, 3,995 mV, 34.0°C, USB powered/charging. After the widget-present rerun: 67%, 4,020 mV, 33.0°C, USB powered/charging. Both snapshots are excluded from battery/discharge claims.
- `app.nimbule.m0bench`, `app.nimbule.benchmark`, and the daily `app.nimbule.debug` were installed at verification. No production package replacement occurred.
- The first startup sample had zero M0Bench widget instances after failed connected-test installation attempts removed the target package and placements. The owner has since placed all 10 distinct M0Bench widget types on the last three launcher pages. Current `dumpsys appwidget` records 11 M0Bench instances because Music Rich appears twice, plus five daily `app.nimbule.debug` instances. The dump does not expose page numbers, so page placement is owner-reported. Provider size options were refreshed after placement through the benchmark-only options activity.
- The M0Bench instances' current `dumpsys appwidget` `views_bitmap_memory` total is 12,617,860 bytes (~12.03 MiB), including two Music Rich instances. This is host-reported RemoteViews bitmap payload, not app PSS or launcher PSS.
- A later snapshot after one Bus Line cycle interaction showed 12,820,420 bytes (~12.23 MiB) for the same 11 M0Bench instances. Per-instance provider sizes were unchanged. Treat bitmap payload as content/update-dependent host accounting; neither value is app PSS or launcher PSS.
- A single Bus Line cycle tap generated an AppWidgetService update for M0Bench widget ID 200; this confirms the launcher delivered an update request, but is not a repeated interaction test or proof that every route rendered correctly.
- Visual inspection covered the final three of six home pages. The Polaroid test widget showed its empty-gallery placeholder; `READ_MEDIA_IMAGES` and `READ_MEDIA_VISUAL_USER_SELECTED` are denied for the separate M0Bench package. No gallery permission was granted or personal photo data accessed.
- A post-run `dumpsys meminfo` sample from before widget re-placement, while the benchmark app's activity was open, reported 31,656 KiB PSS for `app.nimbule.m0bench`; this is an active foreground snapshot, not idle memory or a baseline. It is not used to claim memory efficiency.
- The initial warm sample contained a 1.13 s outlier; the second sample's CV was 0.163. Both are small startup samples and not a before/after optimization comparison.

## Verification and limitations

- Both APKs were manually installed with `adb install`; this avoided invoking Gradle's connected test task after that task's HyperOS installation flow had removed the target package. Direct instrumentation execution completed the warm benchmark.
- `git diff --check` passed. No source implementation changes were made.
- USB charging invalidates battery measurement. No GPU counters, power-rail data or widget-workload measurements were captured by this startup test.
- The measurements are a first B3 startup sample only. They do not establish battery life, GPU utilization, idle RAM, widget latency, or causal improvement versus the older B0 build.

## Next M1.0/M1.1 actions

1. Ten unique isolated widget types are now placed, with Music Rich duplicated; keep the five daily `app.nimbule.debug` widgets untouched.
2. Use the refreshed host count and provider dimensions for widget workloads; the launcher dump confirms instances but does not identify page numbers.
3. Investigate a supported AndroidX cold-start route compatible with HyperOS, or retain the host `am start -W` series explicitly as a distinct cold-process measurement.
4. Continue CPU, memory, and widget interaction measurements before attempting unplugged, controlled battery trials.
