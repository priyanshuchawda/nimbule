# Nimbule V3 — Phase 0 engineering audit

**Audit snapshot:** `4b078a5a4f91cbce092bc6ef37fa98e649c546d7` (`main`, 2026-12-09)
**Purpose:** establish a reproducible baseline and research-backed V3 experiment backlog.
**Scope:** read-only source/configuration review, current asset inventory, historical evidence review, device capability snapshot, and verification. No production source or dependency changes were made.

## Executive summary

The repository already has substantial M0–M4 work: lifecycle-aware bus polling, off-main network and offline work, cached schedule parsing, route geometry caches, widget request coordination, optimized release builds, a dedicated non-debuggable benchmark variant, dependency locking, and meaningful historical measurements. These should be preserved and measured against the current commit.

The most credible new opportunities are (1) reducing repeated timetable work while a map is open, (2) measuring/caching work in custom Canvas renderers, (3) making cancellation and cache growth behavior explicit, and (4) adding benchmarks for the transit journeys that the existing startup-only Macrobenchmark does not cover. These are candidates; no runtime bottleneck or performance gain is claimed without a matched measurement.

The current device snapshot is suitable for interactive diagnostics but not a battery-discharge comparison: the Redmi is attached over USB and reports 58% charge. Existing historical battery trials also document charging-mode limitations. Keep battery optimization claims open until controlled unplugged trials are run.

## 1. Frozen baseline and inventory

| Item | Verified value |
|---|---|
| Git revision | `4b078a5a4f91cbce092bc6ef37fa98e649c546d7` |
| Branch / remote | `main` / `origin/main` |
| Tracked files | 339 |
| Production Kotlin files | 102 |
| Unit-test Kotlin files | 12 |
| App version | 0.9.20 / version code 52 |
| Android Gradle Plugin | 9.5.3 |
| Gradle wrapper | 9.9.3 |
| Kotlin | 2.4.21 |
| Compose BOM / Material 3 | 2026.11.01 / 1.5.0 |
| Compile / target / minimum SDK | 37.1 / 36 / 36 |
| Java toolchain / bytecode target | JDK 25 / JVM 21 |
| WorkManager / Glance / Coroutines | 2.12.0 / 1.2.0 / 1.11.0 |
| Release optimization | Enabled using AGP `optimization { enable = true }` |
| Dependency controls | Gradle locking and strict dependency verification configured |

Fresh strict dependency verification and release/benchmark APK builds succeeded for this snapshot. The release APK produced by this build is `app-release-unsigned.apk`; `app.nimbule` is not installed on the attached device. The installed daily package is `app.nimbule.debug`, so this release output is not currently a drop-in update for the installed package. The `m0Bench` APK verifies with the local Android Debug certificate. No signing keys were changed or created.

Local toolchain check: Temurin JDK 25.0.5, Android SDK root `C:\Android`, ADB 37.0.3. The checked SDK NDK folder contains 30.0.16248370; no production source currently configures or requires NDK code.

### Transit assets in the frozen revision

| Asset | Exact bytes | Content |
|---|---:|---|
| `metro/metro-runtime.json` | 493,051 | 1,584 journey records; 23,022 stop-time entries; 46 stop records; 3 calendars; 3 runtime lines |
| `metro/pune-network.json` | 45,602 | 144 merged map stations, 13 line records, 31 geographic features, 8 transfers; includes planned/construction records |
| `bus/route-165-schedule.json` | 22,466 | 57 journeys per direction; 21 / 20 stops |
| `bus/route-133a-schedule.json` | 26,930 | 41 journeys per direction; 30 / 32 stops |
| `bus/pmpml-routes.json` | 11,942 | Four bundled route-direction geometries |

The older reported Metro totals of 1,600 trips, 44 stops and 23,298 stop-time rows do not match the current runtime asset. This audit verified the current JSON directly; the source GTFS feed archive is not present in the repository, so the origin of the 16-trip, 2-stop and 276-row differences could not be reconciled in this pass. The compiler source confirms that the Pink runtime trips are constructed from the operator timetable overrides because the bundled GTFS predates the revised headways and station openings. The 144-station full map is a distinct, broader map dataset, not 144 operating Metro stations. The full-map dataset is based on a captured Reclaim website module whose README reports source data as of 2026-11-02; the Pink Line operating status is based on the owner's confirmation and the separate timetable check, not that older status field.

## 2. Device and tool capability snapshot

ADB identified model `2406ERN9CI`, SoC `SM4450`, Android 16 / API 36. Thermal service reported status 0; battery temperature was 35°C. Battery was at 58%, USB-powered, not AC-powered. The package inventory included `app.nimbule.debug`, `app.nimbule.buspreview`, `app.nimbule.benchmark`, and `app.nimbule.mediafixture`; the separate `app.nimbule.m0bench` package was absent at the time of the initial check.

Perfetto is version 49 on device. Its reported data sources include `android.surfaceflinger.frametimeline`, `android.power`, and `android.gpu.memory`. Availability of per-rail energy or useful GPU counters is device/HAL-dependent; source registration alone does not prove those counters work. No trace was captured during this audit. The running application was not in the foreground during the memory snapshot, so no current app PSS baseline was obtained.

## 3. Historical M0–M4 evidence and comparability

Historical documents under `docs/m0`, `docs/m2`, `docs/m3`, and `docs/m4` were reviewed. The most useful accepted M1 startup measurements (source revision `944e9a5`, evidence cut 2026-11-30) are: hot TTID median 131 ms (P95 152); warm/default compilation median 287 ms (P95 406); warm/no compilation median 293 ms (P95 421); and a 846 ms cold-process value with shaders retained. TTID is not fully drawn time. These are historical results, not measurements of `4b078a5`.

Other historical evidence includes 20-sample provider request distributions, a direct Bus Canvas render median/P95 of 9.6/14.3 ms, synthetic photo decode results, M3 matched workload diagnostics, and 143 passing tests in the M4 verification. M3 trace runs explicitly note instrumentation overhead, sequential ordering, USB charging, ftrace setup warnings, or non-visible app-call semantics where applicable. Do not infer daily battery life, user-visible widget latency, current map jank, or causality from those values.

The M4 audit inspected 91 production files at its earlier source baseline. The current tree has 102. This pass rechecked current build configuration and major transit, map, networking, test, and manifest paths, and ran broad source searches, but does not claim that every one of the 102 files was re-read line-by-line. Historical finding status must be revalidated against this SHA before acting on it.

## 4. Current implementation findings

Severity describes audit priority, not proven user impact.

### P0 — Fresh, matched baseline does not exist for this revision

The checked-in Macrobenchmark module covers four startup modes (hot, warm with/without compilation, and cold-process) at 20 iterations each. It has no benchmark journey for Metro pan/zoom, station selection, bus map rendering, timetable resolution, or selected-bus detail expansion. No M0–M4 value is a matched before/after measurement for the current full-map and dynamic-bus commit.

**Action:** add transit CUJs and isolated algorithm benchmarks in V3.1 after baseline capture. Keep daily app data and installed packages untouched. For startup comparison, use the same non-debuggable/profileable artifact, compilation mode, device state and repetitions.

### P1 — Timetable work repeats while maps remain open (source-confirmed)

- `MetroMapActivity.kt` updates the current time and calls `MetroScheduleResolver.resolve()` every second while resumed. The resolver rebuilds calendar and exception lookup collections, iterates scheduled journey templates, processes frequency templates, and sorts the positions.
- `PmpmlBusMapActivity.kt` runs its foreground loop every second in offline mode. Each pass calls the estimator, which recreates route maps and intermediate track collections before schedule resolution. Live mode polls on a 30-second interval.

This is measurable repeated work, but not yet a demonstrated CPU or battery bottleneck. Train/bus movement and ETA freshness are product requirements, so any cadence reduction must preserve them. Candidate design: pre-index calendars/active intervals and update only active journeys; compute positions only when displayed time crosses a schedule-relevant boundary, while rendering smooth interpolation independently.

### P1 — Canvas draw paths allocate objects on redraw (source-confirmed)

`MetroMapActivity.kt`, `PmpmlBusMapActivity.kt`, and `PuneMetroNetworkActivity.kt` create `Path`/`Paint` objects and temporary collections inside Canvas drawing. The network map also recomputes visible station lists, importance ordering, and label collision rectangles while drawing. The network asset has 144 stations and 31 geographic features. These allocations occur when a draw is invalidated (for example, pan/zoom), not necessarily continuously at display refresh rate.

Candidate: profile a repeatable pan/zoom interaction first; then compare stable path/paint and label-metric caching, geographic viewport culling, and low-zoom label/geometry LOD. `drawWithCache` is appropriate for objects that stay valid for a measured cache key; screen-space paths depend on viewport/zoom and should not be cached under a false key.

### P1 — Coroutine cancellation can be caught as an ordinary error (source-confirmed)

Several `LaunchedEffect` paths in `PmpmlBusMapActivity.kt` catch broad `Exception` around lifecycle-bound work; `PmpmlLiveDataSource.kt` has broad `Exception`/`runCatching` paths around network/catalog/detail operations. Kotlin cancellation is represented by `CancellationException`, an `Exception`, so a cancelled request can be converted into a normal error/fallback and may publish stale state during route changes or lifecycle teardown. This is primarily a correctness/resource-release concern, not a measured CPU issue.

Candidate fix in a later implementation phase: rethrow `CancellationException` before handling expected IO/parse failures; test cancellation during catalogue, route details and live polling. Review blocking `HttpURLConnection` teardown separately because coroutine cancellation does not necessarily interrupt a blocking read immediately; current connect/read timeouts are 6/8 seconds and `disconnect()` is in `finally`.

### P1 — Dynamic route detail cache has no visible capacity limit (source-confirmed)

`PmpmlLiveDataSource.routeDetailsCache` is a process-wide `ConcurrentHashMap`. The route catalogue is cached on disk with a 24-hour age, while route detail objects can accumulate as the user selects many different routes. This is bounded in normal short sessions, but route-count or byte capacity is not enforced. Measure retained heap during repeated route selection, then use a bounded cache only if growth is material.

### P2 — Schedule match sorts candidates to obtain only two (source-confirmed, likely small workload)

`PmpmlLiveScheduleMatcher.match()` builds candidate objects and sorts them by score to select the best and runner-up. It also filters schedules, copies stop distances and scans route segments. Current fixed schedules have 57 trips per Route 165 direction and 41 per Route 133A direction; matching is done for a selected live vehicle when the input state changes, not every rendered frame. A linear best-two selection is algorithmically O(n) versus O(n log n), but the current candidate count is small. Benchmark CPU and allocated bytes before changing it; preserve deterministic tie/confidence behavior and midnight logic.

### P2 — Network failures use a fixed retry cadence

Live GPS polling is lifecycle-bound and uses a 30-second interval, with bounded 6-second connect/8-second read timeouts and a 4 MiB response limit. A live snapshot may fetch vehicle positions and, when trip IDs are present, trip updates. Failures are surfaced and another loop begins at the same cadence; no exponential backoff/jitter is visible in this screen loop. Measure upstream update cadence and request bytes/failures before changing polling. If prolonged failures cause repeated wasted work, use bounded backoff that resets after success and remains foreground-only.

### P2 — Release profile optimization needs explicit app-owned journey coverage

Release optimization is enabled and the project has a non-debuggable `m0Bench` build and Macrobenchmark support. No app Baseline Profile generator module/plugin or checked-in app baseline profile source is present in the tracked tree. The benchmark dependency includes ProfileInstaller, but that alone does not establish an app-generated profile covering Nimbule's journeys. Inspect the produced release APK/AAB and generated profile metadata before drawing a packaging conclusion. Generate a profile only after critical journeys are chosen and compare matched release builds.

### P2 — Map data provenance and operation status are separate concerns

The full map capture combines source modules from a website and contains planned/construction sections. The dataset README reports approximate station coordinates and a source capture date; it is not a survey-grade track centerline or an authoritative current service-status feed. The owner's confirmation is authoritative for the Pink Line being in service; expose status/opening claims with provenance where the source is stale. This is a data correctness issue, not a rendering optimization.

### Preserve

- Existing `repeatOnLifecycle(RESUMED)` behavior for active bus polling.
- IO dispatch for blocking network/file parsing and Default dispatch for offline work.
- Cached timetable parse and cumulative bus-track geometry.
- Existing request coordination, widget update deduplication and native RemoteViews paths.
- Release R8/optimization, dependency locks and strict artifact verification.
- Existing music and clock widget designs and features.

## 5. Official research and what it means for Nimbule

- [Compose performance overview](https://developer.android.com/develop/ui/compose/performance) and [Compose phases](https://developer.android.com/develop/ui/compose/performance/phases): state reads can invalidate composition, layout or drawing; move frequently changing reads to the latest needed phase, but measure actual impact.
- [Compose graphics modifiers](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers): `drawWithCache` can retain size/state-dependent draw objects until their inputs change. It is a targeted tool, not a blanket cache for geometry whose transform changes each gesture.
- [Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview): use a non-debuggable, profileable target close to release, physical devices, controlled compilation and system traces. Macrobenchmark is for user-visible journeys; [Microbenchmark](https://developer.android.com/topic/performance/benchmarking/microbenchmark-overview) isolates CPU code after a system-level profile identifies a hot path.
- [Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview) and [profile generation](https://developer.android.com/topic/performance/baselineprofiles/create-baselineprofile): profiles should cover Nimbule's own common critical journeys and be measured on device. Do not assume a library's ProfileInstaller dependency is equivalent to an app profile.
- [Android memory profiling](https://developer.android.com/topic/performance/memory): inspect allocations, heap growth and GC under a repeatable workload; object pooling is not a default optimization.
- [Perfetto FrameTimeline](https://perfetto.dev/docs/data-sources/frametimeline): attribute missed frame deadlines to app/system work using frame tracks, not screenshot inspection alone.
- [Perfetto Android power source](https://perfetto.dev/docs/reference/trace-config-proto): battery counters and power-rail collection are supported only where device/HAL provides them. Our device advertises `android.power`, but energy counter availability remains unverified.
- [Qualcomm Snapdragon profiling guide](https://developer.qualcomm.com/qfile/33472/80-nb295-11_c.pdf): Qualcomm's tools can expose CPU/GPU/memory/power/thermal/network dimensions on supported device/tool combinations. SM4450-specific Adreno counters and Snapdragon Profiler compatibility were not verified in this pass.

The governing order is: eliminate unnecessary work; profile the remaining work; change one cause at a time; compare matched builds; keep the change only when correctness is unchanged and the improvement is repeatable.

## 6. V3 experiment registry

| ID | Experiment | Primary evidence | Acceptance gate |
|---|---|---|---|
| E01 | Metro active-trip index / time-boundary update | Microbenchmark + map CUJ trace | Same active journeys, positions and ETAs; lower CPU/allocations beyond run variance |
| E02 | Offline bus prepared estimator context | Microbenchmark over fixed 165/133A matrices | Identical bus positions/trip IDs; reduced per-refresh allocations/CPU |
| E03 | Matcher best-two scan | Microbenchmark with 41/57-trip matrices and ambiguity fixtures | Exact confidence/tie/midnight parity; repeatable CPU or allocation win |
| E04 | Static map-path and label cache | Perfetto FrameTimeline + app CPU/allocation trace during scripted pan/zoom | No geometry/selection/label regressions; improved P95 frame time or allocations |
| E05 | Viewport culling and LOD | Same map CUJ at overview and high zoom | No missing visible stops/track topology; lower draw cost |
| E06 | Bounded route-detail cache | Heap snapshots after 100 distinct route selections | Enforced byte/entry ceiling without repeated refetch regression |
| E07 | Cancellation and stale-result stress | Rapid route switches, background/foreground, forced slow response | No stale route publication; cancelled work exits promptly; errors remain visible |
| E08 | Adaptive live failure backoff | Request count/bytes and freshness over controlled network failures | Fewer retries with bounded stale state and prompt recovery |
| E09 | Widget publication deduplication recheck | Existing M0Bench traces with daily widgets preserved | No lost required update; fewer duplicate publications under same burst |
| E10 | App Baseline Profile | Matched release Macrobenchmark | Repeatable startup/CUJ gain exceeding noise; profile packaged and validated |
| E11 | Unplugged idle and map power | BatteryStats/Perfetto over matched discharge sessions | Reproducible energy/charge reduction; all clock/music/calendar features preserved |

Proposed minimum controls: same phone/OS/build variant, brightness/refresh/network conditions, battery range, thermal status and idle time; alternate A/B order; repeat enough runs to report median, P95, max and spread. Capture APK hashes, exact commands, trace-health warnings and scenario script. A single run or source-level complexity argument is not an accepted optimization.

## 7. Verification performed in this pass

Command completed successfully (exit code 0):

```powershell
.\gradlew.bat --no-daemon --dependency-verification=strict :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:lintM0Bench :app:assembleRelease :app:assembleM0Bench
```

The fresh unit-test XML reports **162 tests, 0 failures, 0 errors, 0 skipped**. The Metro GTFS compiler suite reports **11 tests passed**. Debug, release and `m0Bench` lint tasks all passed; each generated report contains warnings only (58 debug, 58 release, 59 `m0Bench`), with no lint errors. Release and `m0Bench` APK assembly passed under strict dependency verification. Kotlin compiler reported three unnecessary non-null assertion warnings in `PmpmlBusMapActivity.kt` (around lines 841, 847 and 858); these are cleanup notices, not established performance problems.

No Macrobenchmark was run, following the user's direction that benchmarking may be skipped to save time. The checked-in macrobenchmark target is `app.nimbule.m0bench`; that separate app package was absent when the device was inventoried. A fresh startup suite would reinstall it and adds little evidence for the currently highest priority map/timetable questions. No APK was installed by this audit pass.

## 8. Phase 0 completion and gates

### Completed

- Frozen exact Git baseline and configuration/toolchain inventory.
- Inspected current transit assets and reconciled their current record counts.
- Reviewed M0–M4 evidence and its comparability limits.
- Inspected key current schedule, polling, cache, renderer, and benchmark paths.
- Researched current official Android, Perfetto, and Qualcomm profiling guidance.
- Captured a device capability/power/thermal snapshot.
- Ran 162 Android unit tests, 11 Python GTFS compiler tests, all three lint variants, strict dependency verification, and release/benchmark APK assembly.
- Created a source-linked experiment backlog without modifying production code.

### Required before Phase 0 is closed

1. Reconcile the current Metro runtime asset totals to the original GTFS feed and any validator report when that source archive is available; do not silently rewrite the asset based on old counts.
2. Define a safe release signing/package migration path before attempting a daily-app update. Current build output is unsigned and the installed daily app uses the `.debug` application ID.
3. Decide whether the historical M0–M4 measurements are sufficient as a provisional Phase 0 baseline. Fresh matched current-SHA map, timetable, network and unplugged battery trials remain open before accepting runtime optimizations.

**No optimization is accepted from this audit alone.** Phase 1 starts by capturing current-SHA, matched baselines for startup, selected map interactions, offline schedule refresh, live request cadence, and memory growth. Battery claims require unplugged measurements.
