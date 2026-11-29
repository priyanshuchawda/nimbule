# Nimbule M0 report

**Evidence date:** 2026-11-29. **Application-source anchor:** `23055e09cabd7144a6c3c4949ef580533006bee3`. **Scope:** device knowledge, current source architecture, API constraints and M1.0 preparation. No app-code changes, tests, runtime feature tests or optimization experiments; one optimized release assembly was built for artifact identity only.

## Executive result

The device identity and broad CPU/GPU/memory/storage capabilities are well established by the existing Redmi research and targeted live ADB reads. Current source was inspected for build configuration, manifest, app startup, scheduling, photo rendering, clock/music/wallpaper, weather/calendar, selected data and widget pathways. All 84 production Kotlin files were enumerated; 38 cross-cutting lifecycle, trigger, permission, allocation, publication and time-zone files received focused detailed review; the other 46 are indexed and deferred. This is not a line-by-line semantic audit of every renderer or formatter.

The most consequential discrepancy is that the device has `app.nimbule.debug` 0.9.20-debug installed with min SDK 31, compile SDK 36, and backup enabled, while the current checkout declares min SDK 36, compile SDK 37.1 and backup disabled. The installed APK signer is not compatible with the local default debug key. The current optimized release artifact built successfully but is unsigned and was not installed. Thus runtime/process/widget observations do not validate current source. Keep the daily install untouched; M1 should use an isolated, release-like profileable variant with a separate application ID and local debug signing.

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
6. Current device dumps provide five widget instances and aggregate serialized payload, but not per-instance provider options/dimensions. A test variant can report dimensions for its own controlled widget instances.
7. Live RAM was `MemTotal 5,531,140 KiB` = 5.275 GiB / 5.664 decimal GB, not 5.53 GiB. Available RAM/swap free vary by snapshot; old ~1.98 GiB available and live ~1.78 GiB are both point-in-time readings.
8. Wallpaper apply and wallpaper-color listener can each call broad `WidgetRefresh.all`; duplicate work is a source-level possibility, not measured behavior. Music `pushNow` is mutex-protected while `pushOptimistic` is not.

## M0 decision

M0 research is accepted, with its remaining limits classified in `M0_EXIT_CHECKLIST.md`. No general hardware pass is needed. B0-to-current-source equivalence remains intentionally unresolved; it is not required if M1 uses the isolated current-source release-like build. The unsigned release artifact/profileable installation and repeatable widget size capture are M1.0 gates. No performance benchmark ran and no unsupported energy, speed, or memory improvement is claimed.
