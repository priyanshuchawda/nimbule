# Nimbule M0 report

**Evidence date:** 2026-11-29. **Repository:** `23055e09cabd7144a6c3c4949ef580533006bee3`. **Scope:** device knowledge, current source architecture, API constraints and feasibility; no app-code changes, builds, tests, or optimization experiments.

## Executive result

The device identity and broad CPU/GPU/memory/storage capabilities are well established by the existing Redmi research and targeted live ADB reads. Current source was inspected for build configuration, manifest, app startup, scheduling, photo rendering, clock/music/wallpaper, weather/calendar, selected data and widget pathways. All 84 production Kotlin files were enumerated and grouped; this is not a line-by-line semantic audit of every renderer or formatter.

The most consequential discrepancy is that the device has `app.nimbule.debug` 0.9.20-debug installed with min SDK 31, compile SDK 36, and backup enabled, while the current checkout declares min SDK 36, compile SDK 37.1 and backup disabled. Thus the runtime process/exit/widget observations apply to the installed older build, not demonstrably to source commit 23055e09. No replacement was installed.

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
6. Current device dumps do not provide exact home-screen coordinates or actual dimensions per widget instance.

## M0 decision

The evidence is sufficient to prepare a controlled M1 measurement plan, but not to claim fully closed M0: source/install identity and widget dimensions remain unresolved, and some per-process exit data is from the old APK. See `M0_EXIT_CHECKLIST.md`. No unsupported energy, speed, or memory improvement is claimed.
