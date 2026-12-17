# M5.7 — Integrated Benchmarks and Foundation Acceptance

Date: 2026-12-17
Source revision: `ef328f864f9a9ea23dcf4c085e974be2e7074aec`
Benchmark target: isolated, minified `app.nimbule.m0bench`
Daily variant: `app.nimbule.debug`
Device: Redmi 13 5G, model 2406ERN9CI, Android 16 / API 36, HyperOS OS3.0

## Status

The M5.7 build, automated regression suite and connected startup Macrobenchmark completed. All four benchmark cases passed with 20 iterations each (80 measured launches total). This establishes a startup baseline for the isolated M0Bench target. It does not establish full foundation acceptance: the user's manual checklist and independent source review remain pending. Do not start M6 until those checkpoints are complete.

The first connected run could not execute the cold-start case because HyperOS did not deliver AndroidX Benchmark's shader-cache-drop broadcast. AndroidX documents `androidx.benchmark.dropShaders.enable=false` as a way to disable shader-cache dropping when that operation is unavailable. The complete suite was rerun with this instrumentation argument and passed. Consequently, the reported cold case measures a cold process launch with the existing graphics shader cache retained; it is not a shader-cache-cold result. No production source or dependency was changed for this workaround.

## Build, regression, and artifact results

| Item | Result |
| --- | --- |
| `:app:testDebugUnitTest --rerun-tasks` | 222 passed; 0 failures, errors, or skipped |
| `:app:lintDebug` | Passed; 75 warnings, 0 errors |
| `:app:assembleDebug` | Passed / up-to-date |
| `:app:assembleM0Bench` | Passed / up-to-date; minified isolated target |
| `:macrobenchmark:assembleM0Bench` | Passed; instrumentation APK built |
| `:macrobenchmark:connectedM0BenchAndroidTest` | 4 benchmark tests passed; 20 iterations per case |

The M0Bench variant uses application ID `app.nimbule.m0bench`; it removes wallpaper, calendar, media-image, location, Bluetooth, notification-posting and exact-alarm permissions, removes the notification-listener service, disables wallpaper mutation in `BuildConfig`, and is profileable for shell. Benchmark runs targeted this isolated package, not the daily app. HyperOS required the user-authorized USB install approval before the instrumentation run could proceed.

| APK | Bytes | SHA-256 |
| --- | ---: | --- |
| Debug `app-debug.apk` | 54,087,086 | `D60B704B7E18D39558927809C644B6EFF9CC10BFD25153C3D841C5F9861C5C51` |
| Isolated `app-m0Bench.apk` | 13,240,565 | `810ACF1B06983BBE00E52B13A8E548FE3E8C79B007C7772E702D3EBE0BEBCBC2` |
| Macrobenchmark instrumentation APK | 46,438,373 | `87E4909D2C98EBC8F8C6507339100A1D455B5EF5486363F2323A3F75A06EEE07` |

The local daily debug APK and APK pulled from the installed `app.nimbule.debug` were byte-identical at the time of validation. The installed daily app was not replaced by the isolated benchmark run.

## Device and benchmark conditions

- Build fingerprint: `Redmi/breeze_in/breeze:16/BP2A.250605.031.A3/OS3.0.304.0.WNUINXM:user/release-keys`.
- Eight CPU cores; reported maximum frequency 2.304 GHz. CPU frequency was not locked; sustained-performance mode was disabled.
- Total memory reported to the benchmark: 5,663,887,360 bytes.
- The phone remained USB-powered. Battery temperature plateaued at approximately 38°C; Android thermal status reported 0 during the run. This was not a controlled ambient-temperature or external power-meter experiment.
- Each case used 20 repetitions. The benchmark generated Perfetto traces for each iteration; traces are build artifacts and were not checked into Git.
- Startup metric: `timeToInitialDisplayMs`. This is initial display, not full-draw or fully-drawn latency.
- Percentiles use nearest-rank over the 20 observed samples. Coefficient of variation is taken from the Macrobenchmark JSON.
- All cases used the final run's shader-cache-drop-disabled setting. Compilation behavior differs by scenario as indicated below.

## Startup results

Times are milliseconds. The machine-readable values are in [M5_7_STARTUP_RESULTS.csv](M5_7_STARTUP_RESULTS.csv).

| Scenario | Compilation mode | N | Min | Median | P90 | P95 | Max | CV |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Cold process startup | None | 20 | 758.8 | 820.8 | 896.1 | 956.3 | 1,126.9 | 0.101 |
| Warm startup | None | 20 | 271.8 | 293.0 | 410.9 | 432.3 | 507.3 | 0.191 |
| Warm startup | Default | 20 | 279.2 | 335.9 | 492.6 | 730.7 | 801.6 | 0.349 |
| Hot startup | None | 20 | 119.9 | 148.8 | 203.3 | 213.3 | 234.1 | 0.191 |

The warm/default case showed higher sample variation than the other three (CV 0.349). These values are a baseline, not a claimed improvement. They must not be compared as an improvement over older M5.5 debug/JIT samples because the build variant, compilation state, protocol and sample counts are not comparable. M0Bench is a separate minified/profileable package; these values do not directly represent the installed daily debug build or a Play/release build.

## Background memory and CPU snapshot

Before the Macrobenchmark run, the daily debug process was left in the background. Three `dumpsys meminfo` samples were taken five seconds apart without force-stop, data clearing or simulated memory pressure.

| Sample | PSS (KiB) | RSS (KiB) | Bitmap malloced (KiB) |
| ---: | ---: | ---: | ---: |
| 1 | 74,923 | 153,652 | 6,650 |
| 2 | 72,771 | 150,792 | 6,650 |
| 3 | 72,767 | 150,788 | 6,650 |

PSS and RSS settled in these brief samples. This does not establish leak freedom or characterize peak workload memory. Java/native heap and graphics allocation were not measured in a matched workload sequence. Two `dumpsys cpuinfo` point samples five seconds apart showed 0.1% for Nimbule; that interval is too short to characterize background CPU. JobScheduler showed three Nimbule-associated WorkManager jobs and zero running background jobs. This does not measure execution frequency or battery consumption.

## What this benchmark did not measure

The existing Macrobenchmark suite covers startup timing only. No frame-time/jank metric, interactive navigation or map gesture, photo workload, real music session, live widget publication, launcher-visible latency, app CPU/GPU workload profile, or energy counter was measured. Perfetto trace sources were available and traces were generated, but no claim of GPU speedup or detailed trace analysis is made here.

The benchmark package had no home-screen widget instances. We did not add or remove widgets to benchmark publication because that would alter the user's launcher setup. Real WhatsApp delivery and real-player acceptance remain on the manual checklist. The user's manual visual review has not yet been completed.

The current exit history showed package-update and user-requested stop events; no new Nimbule crash or ANR was observed in the inspection window. Historical `LOW_MEMORY` exits remain system-pressure events and are not proof of an application leak.

## Device state preservation and exclusions

After the benchmark, package inventory contained `app.nimbule.debug` as the Nimbule app package; the isolated benchmark target/runner had been removed by the test task. The daily debug APK hash matched the local APK, and Nimbule notification-listener authorization and widget provider records remained present. No wallpaper, settings, app data, widget placement or notification authorization was changed by this work.

No bus or metro timetable data, schedule accuracy, departure/arrival time, or timing offsets were inspected or changed. No release signing, package migration, dependency upgrade, widget removal, data clearing or CI/CD work was performed.

## Reproducibility and references

The successful connected run used:

```powershell
.\gradlew.bat --no-daemon --console=plain :macrobenchmark:connectedM0BenchAndroidTest -P "android.testInstrumentationRunnerArguments.androidx.benchmark.dropShaders.enable=false"
```

The connected test XML reported four tests, zero failures, zero errors, and zero skips. The aggregate JSON and per-iteration Perfetto traces are under `macrobenchmark/build/outputs/connected_android_test_additional_output/` and are intentionally not committed.

- [Macrobenchmark overview](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview)
- [Macrobenchmark metrics](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics)
- [AndroidX Benchmark release notes and shader-cache argument](https://developer.android.com/jetpack/androidx/releases/benchmark)
- [Perfetto Android tracing](https://perfetto.dev/docs/quickstart/android-tracing)

## Next checkpoint

M5.7 automated measurement and reporting are complete. The user should now work through [M5_MANUAL_ACCEPTANCE_CHECKLIST.md](M5_MANUAL_ACCEPTANCE_CHECKLIST.md), report issues and optionally share screenshots with private content hidden. Independent source review and manual acceptance are still required before the foundation is accepted or M6 begins.
