# Nimbule M0 report

**Evidence date:** 2026-11-29. **Application-source anchor:** `23055e09cabd7144a6c3c4949ef580533006bee3`. **Scope:** device knowledge, current source architecture, API constraints and M1.0 setup. No production application feature code changed and no performance benchmark ran. A separate non-debuggable, profileable `m0Bench` build type and test-only widget-options screen were added, built, installed, cold-launched once, and used to read the ten benchmark widget options. One short trace-path smoke test captured the foreground benchmark process; it is not performance evidence.

## Executive result

The device identity and broad CPU/GPU/memory/storage capabilities are well established by the existing Redmi research and targeted live ADB reads. Current source was inspected for build configuration, manifest, app startup, scheduling, photo rendering, clock/music/wallpaper, weather/calendar, selected data and widget pathways. All 84 production Kotlin files were enumerated; 38 cross-cutting lifecycle, trigger, permission, allocation, publication and time-zone files received focused detailed review; the other 46 are indexed and deferred. This is not a line-by-line semantic audit of every renderer or formatter.

The daily app remains `app.nimbule.debug` 0.9.20-debug with min SDK 31, compile SDK 36, and backup enabled, while the current production source declares min SDK 36, compile SDK 37.1 and backup disabled. Its signer does not match the local default debug key. The standard optimized release artifact remains unsigned and was not installed. M1.0 instead installed `app.nimbule.m0bench` under a separate ID, local debug signing, release optimization, non-debuggable mode and shell profiling; B0 stayed installed with its original data and placements. Eleven B3 widget instances across ten types and their `AppWidgetManager` sizes are recorded. Runtime evidence from B3 applies to that isolated current-source package, not to B0's code or data.

## Evidence classes

- **Runtime verified:** directly observed on connected Android device in this pass.
- **Source verified:** read from the checked-out source at the anchor commit.
- **Historical measured:** present in the earlier device-intelligence capture, with that capture's date and method.
- **Manufacturer documented:** advertised/specification value, not measured on this handset.
- **Exploratory measurement:** local experiment that is not a standardized benchmark.
- **Inference / untested / unavailable:** explicitly not promoted to fact.

## Findings that shape design

1. Let Android schedule CPU work; avoid core pinning and forced frequencies.
2. Keep bitmap rendering bounded and serialized where the source already does so; establish budgets only through M1 measurements.
3. Use standard Canvas/HWUI/launcher composition. Source has no direct Vulkan/OpenGL renderer; software Bitmap Canvas work is not automatically GPU work.
4. Minimize frequency and duration of background work. Inventory wake-capable alarms and validate desired freshness before removing behavior.
5. A dynamically registered screen receiver does not promise delivery after process death. Manual widget interaction and restoration paths are separate requirements.
6. Current device dumps provide five B0 widget instances and aggregate serialized payload, but not B0 per-instance options. The isolated B3 variant reports all ten of its provider instances and host-reported sizes; its total RemoteViews bitmap payload is not app PSS.
7. Live RAM was `MemTotal 5,531,140 KiB` = 5.275 GiB / 5.664 decimal GB, not 5.53 GiB. Available RAM/swap free vary by snapshot; old ~1.98 GiB available and live ~1.78 GiB are both point-in-time readings.
8. Wallpaper apply and wallpaper-color listener can each call broad `WidgetRefresh.all`; duplicate work is a source-level possibility, not measured behavior. Music `pushNow` is mutex-protected while `pushOptimistic` is not.

## M0 decision

M0 research is accepted, with remaining limits classified in `M0_EXIT_CHECKLIST.md`. No general hardware pass is needed. B0-to-current-source equivalence remains unresolved and is not required for B3 measurements. M1.0 package identity, separate installation, and B3 widget size capture are complete. M1.1 captured setup conditions; M1 performance and energy benchmarks remain unrun. No unsupported energy, speed, or memory improvement is claimed.
