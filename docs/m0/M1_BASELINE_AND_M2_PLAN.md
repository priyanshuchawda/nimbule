# Nimbule M1 consolidated baseline and M2 plan

**Evidence cut:** 2026-11-30  
**Source revision:** `944e9a57156580be4cc8743179b124917ef61316` before this documentation-only update  
**Device:** Redmi 13 5G, Android 16/API 36, HyperOS, MIUI Home  
**Purpose:** authoritative summary of M1 results and the next measured optimization work. Detailed setup, traces and limitations remain in [`M1_MEASUREMENT_PLAN.md`](M1_MEASUREMENT_PLAN.md), [`M1_0_BENCHMARK_RESULTS.md`](M1_0_BENCHMARK_RESULTS.md), and [`M1_3_WIDGET_RESULTS.md`](M1_3_WIDGET_RESULTS.md).

## M1 disposition

M1 is **not closed**. The baseline is sufficient to begin preparing M2, but screen-wake behavior and controlled unplugged background behavior remain unresolved. The phone was attached to USB during the latest device inventory, so no battery-discharge result is claimed.

| Work package | Status | Evidence / limitation |
|---|---|---|
| M1.0 isolated benchmark install | Complete | B3 `app.nimbule.m0bench`; five daily `app.nimbule.debug` widgets preserved; 11 benchmark instances across ten widget types. |
| M1.1 controlled conditions | Partial | Device, launcher and ART snapshots are recorded in earlier evidence. Sessions varied in thermal, power and CPU-lock state; cross-run comparisons are not causal. |
| M1.2 startup | Adequate initial baseline | 20 iterations per mode; cold result retained shaders and is not a standard cold-cache run. TTID only; TTFD was unavailable. |
| M1.3 widget workload | Partial, useful baseline accepted | Provider request timings and synthetic photo decode are measured. Visible Bus sequence stopped at ten when the control disappeared; screen-wake, controlled music, and end-to-end latency remain open. |
| M1.4 memory | Initial baseline only | One 100-request run per Bus, Polaroid and two-instance Music Rich; snapshots through 5-second cooldown. No rising PSS trend after warm-up, but not a leak-free or long-idle conclusion. |
| M1.5 background/battery | Pending controlled trials | Current snapshot is USB-powered. Alarm/job dumps are cumulative and include both app variants; no app-specific energy attribution. |
| M1.6 consolidated baseline | This report; partial pending M1.5 | Results and limitations are consolidated here. Final closeout requires screen-wake outcomes and controlled background trial or explicit acceptance of their limits. |

## Accepted measurements

### Startup

Twenty iterations per workload; TTID in milliseconds. These are different startup states, not before/after optimization comparisons.

| Workload | Median | P95 | Maximum | Qualification |
|---|---:|---:|---:|---|
| Hot, `CompilationMode.None` | 131 | 152 | 157 | App process/activity hot. |
| Warm, `CompilationMode.DEFAULT` | 287 | 406 | 501 | Default compilation mode. |
| Warm, `CompilationMode.None` | 293 | 421 | 460 | Unprofiled mode. |
| Cold process, shaders retained | 846 | 910 | 954 | HyperOS workaround disables shader cache dropping; not standard cold-cache startup. |

Fully-drawn time was not reported, so these values represent time to initial display, not fully usable UI. The warm/None capture also reported a different CPU-lock state; avoid attributing differences to compilation mode alone. See the startup report for trace CPU totals and artifact identity.

### Widget requests and visible interactions

App-side request timings are not visible launcher latency. The per-provider distributions below are from 20 sequential direct update requests for each provider. Glance `updateAll()` is a suspend API whose `provideGlance` work runs in WorkManager; return/request completion does not prove the launcher has displayed the new result. See [Glance API lifecycle](https://developer.android.com/reference/kotlin/androidx/glance/appwidget/GlanceAppWidget#provideGlance(android.content.Context,androidx.glance.GlanceId)) and the [Glance update guide](https://developer.android.com/develop/ui/compose/glance/glance-app-widget).

| Provider | Median / P95 | Maximum |
|---|---:|---:|
| Bus | 25.6 / 82.7 ms | 102.6 ms |
| Polaroid, synthetic | 22.6 / 57.0 ms | 63.3 ms |
| Now | 10.0 / 14.0 ms | 15.8 ms |
| Clock | 9.9 / 72.6 ms | 75.6 ms |
| Music Rich, two instances | 9.5 / 31.4 ms | 43.1 ms |
| Music Hero | 8.2 / 16.6 ms | 19.4 ms |
| Capsule | 5.7 / 22.0 ms | 168.0 ms |
| Weather | 4.4 / 18.8 ms | 156.5 ms |
| Music Poster | 3.2 / 10.5 ms | 11.4 ms |
| Music Card | 2.7 / 9.9 ms | 10.9 ms |

Independent direct-path results include Bus Canvas render median 9.6 ms (P95 14.3 ms), synthetic Polaroid operation median 11.3 ms (P95 17.7 ms), and all-provider sequential pass median 127.0 ms (P95 182.6 ms; maximum 625.7 ms). These have different boundaries and must not be compared as equivalent durations.

Guarded launcher verification: the M0Bench Polaroid crop changed in 30/30 before/after pairs. The Bus crop changed in 10/10 pairs; the test aborted before tap 11 after its expected `bus_cycle` node was replaced by a Glance accessibility root. ADB input round-trip times are not interaction latency. No daily widget was tapped during the corrected run.

### Synthetic image decode and rendering

Five samples per image; P95 for five samples is the maximum. Decode uses production `LatestPhotoReader.thumbnail()`/`ContentResolver.loadThumbnail()` against an isolated synthetic content provider; it includes provider IPC and the provider's file-backed image open. Canvas render is timed separately. There is no MediaStore query, widget publication, launcher display or personal image access.

| Fixture | Encoded bytes | Decode median / P95 | Canvas render median / P95 | Result bitmap |
|---|---:|---:|---:|---:|
| JPEG 1920×1080 | 1,161,810 | 30.3 / 56.2 ms | 4.69 / 7.20 ms | 640×360, 921,600 bytes |
| JPEG 4000×3000 | 3,892,559 | 81.2 / 146.2 ms | 2.82 / 3.91 ms | 571×428, 977,552 bytes |
| JPEG 8000×6000 | 10,633,297 | 170.2 / 277.5 ms | 2.81 / 3.16 ms | 533×400, 852,800 bytes |
| PNG 1920×1080 | 4,396,667 | 48.8 / 86.3 ms | 2.79 / 9.82 ms | 640×360, 921,600 bytes |
| PNG 4000×3000 | 13,188,265 | 205.7 / 308.1 ms | 2.65 / 2.88 ms | 571×428, 977,552 bytes |
| PNG 8000×6000 | 34,982,141 | 718.1 / 847.4 ms | 2.57 / 2.89 ms | 533×400, 852,800 bytes |

The largest measured decode is materially longer than Canvas composition. It is a candidate for M2 work, not proof that real MediaStore photos have the same latency: provider caching, encoded data and thumbnail availability may differ. Five samples are only exploratory tail evidence.

**Fixture provenance:** generated locally with Python 3/Pillow 11.3.0 as synthetic noise-pattern image fixtures at the six dimensions/formats above; never included in GitHub. The original generator source and complete seed/encoder parameter record were not retained, so the measurements cannot be regenerated from source yet. Exact input file identity is preserved by SHA-256:

| Fixture | SHA-256 |
|---|---|
| `jpeg-1080p.jpg` | `556D0A201B5085F4E0C1FA4CE529B2B916CA6F296CD870CE49EB2B007E180D18` |
| `jpeg-12mp.jpg` | `7880663803713856A44E1ED03F68F8816122E1C952CB57B9C5306E05CC540292` |
| `jpeg-48mp.jpg` | `1C42320448910FE0C5A94A196D2EA09632F1583AB45F9742CC0403DC15EBD5C7` |
| `png-1080p.png` | `EB62569B0301F7FDF3E1A1BEFD2BB54AC1F0B732E9B578B2CE0E5E5D188B5999` |
| `png-12mp.png` | `D48477E1CF64CC47D6668C097A6D153806320611BBC4E62C74A36F49663F10D9` |
| `png-48mp.png` | `DE4960624DDCE501D5F5C7B9B1A29BCDA1AA904EC13793F28C231C6D129BD3C4` |

The files are retained only in the local ignored folder `captures/m1/photo-fixtures/`. To repeat measurements with those exact retained inputs:

```powershell
adb push captures/m1/photo-fixtures/. /sdcard/Android/data/app.nimbule.m0bench/files/m1-fixtures/
adb shell am start -n app.nimbule.m0bench/app.nimbule.m0bench.M0BenchDiagnosticsActivity --es m1.action photo-decode --ei m1.iterations 5
adb logcat -d -s M0BenchDiagnostics:I
```

Optionally add `--es m1.fixture jpeg-48mp` to select one fixture. The APK reads only the fixed fixture names and rejects path traversal. Exact regeneration is an open reproducibility item, not claimed complete.

### Memory

One actual update-request run each for Bus, synthetic Polaroid and Music Rich (two instances). Host `dumpsys meminfo` showed no upward PSS trend after warm-up; 100-request to 5-second cooldown PSS was 56,941→55,237 KiB for Bus, 52,549→52,273 KiB for Polaroid, and 52,916→52,898 KiB for Music Rich. Samples are single-run, short-cooldown process snapshots. They do not prove no leak or long-term bounded retention. MIUI Home PSS is the full launcher process and cannot be attributed to Nimbule. Serialized RemoteViews bitmap bytes are reported separately in the detailed widget report and are not resident app/launcher RAM.

### Background snapshot and limits

At the 2026-11-30 device snapshot, ADB reported USB-powered, charging, 71% and battery temperature 31.0°C. The global low-power setting query returned `0`. Alarm/job dumps showed both Nimbule variants had scheduled work, including each variant's `app.nimbule.action.CLOCK_TICK`; the daily package also had WorkManager jobs with differing constraints. A single snapshot cannot establish their actual firing frequency, whether they are needed, or screen-off execution. These dumps are cumulative host snapshots, not controlled wakeup-rate or execution measurements. Batterystats contains historical activity across the whole device and cannot be attributed to the current Nimbule session. App standby command output was retained as raw evidence but its numeric mapping was not independently verified here.

Accordingly, there is **no Nimbule battery-use result**, no unplugged 30-minute/two-hour/overnight comparison, and no per-app energy claim. Both `app.nimbule.debug` and `app.nimbule.m0bench` coexist, so future total-device discharge needs a stable layout and record of both packages. GPU utilization and power-rail attribution were unavailable in successful traces; GPU frequency/memory tracks do not equal utilization or energy.

## Source findings to carry into M2

### Bus has competing publication paths (source-confirmed; temporal cause not fully isolated)

`BusLineReceiver` extends `GlanceAppWidgetReceiver` and its `BusLineWidget.provideGlance()` publishes Glance composition. `BusLineFastPush.show()` separately sends a native `RemoteViews` layout to the *same* `BusLineReceiver` widget IDs. `Bus165Activity` also calls `BusLineWidget().updateAll()`. Therefore, two independent publishers can replace the host view for the same widget instances. This confirms an architecture conflict and makes Glance overwriting the native cycle control plausible; the exact event/order responsible for the observed tap-10 transition is not proven. M2 should select one authoritative publisher and preserve both list and cycle actions, then verify repeated launcher taps and widget restoration after process death.

### Potential redundant Polaroid restore work (hypothesis)

`PolaroidFastPush.show(shuffle=false)` currently queries a recent-photo pool and decodes a selected image again before full `RemoteViews` publication. This path is necessary to restore a widget after process death because the launcher-held bitmap is not a durable app-side source. Within a live process, a bounded in-memory rendered result might avoid repeat decoding for unchanged photo/size, but only after permission checks, deleted/modified photo handling, dimension/appearance keys, stale request ordering and cache invalidation are designed. A persistent personal-photo cache is out of scope without a separate privacy decision. Keep `ContentResolver.loadThumbnail()` as the comparison baseline.

### Broad wallpaper refresh fan-out (source-confirmed paths; runtime count unmeasured)

Successful wallpaper application in `WallpaperDayPartEngine` calls `WidgetRefresh.all()`. `NimbuleApp` also registers a wallpaper-color listener that calls `WidgetRefresh.all()`, and wallpaper application uses `WallpaperManager.setBitmap()`. One wallpaper change can therefore reach the broad refresh fan-out through both the direct apply path and the color callback. This is a duplicate-refresh hypothesis until event counts/traces establish whether both fire for one apply on this device. `WidgetRefresh.all()` redraws the clock, Bus and Polaroid and schedules a Glance fan-out for Capsule, music, Now and Weather; target only affected providers if measurements and requirements allow.

### Other known boundaries

- Screen-triggered Polaroid receiver registration occurs from `ClockTicker.attach()` during app process startup. Dynamic receiver delivery after process death is not guaranteed; no screen-off/on/unlock test is accepted yet.
- Music normal publishing is mutex-protected, but `pushOptimistic()` is a separate path and must be measured for duplicated artwork work.
- Existing clock minute scheduling and wallpaper `RTC_WAKEUP` day-part alarm remain behavior/requirements questions; do not remove on theory alone.

## M2 order and validation

| Priority | Candidate | Evidence strength / expected benefit | Risk | Required before/after validation |
|---:|---|---|---|---|
| 1 | Establish screen-wake/manual refresh behavior and fix only confirmed delivery/reliability defects | Critical user behavior; delivery currently unmeasured and OS process lifecycle limits apply | High if changing receiver or scheduling semantics | 30 eligible screen cycles in resident/cached/naturally absent states, visible crop confirmation, manual shuffle, ordinary process death separately from force-stop |
| 2 | Make Bus use one publisher | Two same-instance publishers and observed control-tree replacement; can fix functional predictability | Medium due host restoration, resize and Glance state migration | 20 guarded launcher cycles, visible state/control ID after each, list launch, screen-on/update callback, process death/re-add |
| 3 | Avoid repeated Polaroid decode where safely reusable | Synthetic decode 30–718 ms; real MediaStore cost unknown | High privacy/correctness risk if stale or permission-revoked bitmap reused | Compare MediaStore baseline and cache candidate with identical photo/size; test delete, modify, partial permission revoke, empty gallery, process death, dimension change; measure app/launcher PSS |
| 4 | Deduplicate wallpaper-triggered broad refresh | Source shows two possible routes; actual duplicate count unknown | Medium risk of stale themed widgets | Count refresh and provider publications per wallpaper change; compare appearance and event count before/after |
| 5 | Share expensive music artwork/state preparation | Duplicate Music Rich instances exist; repeated work not measured | Medium | Controlled MediaSession/artwork workload, instance-wise publication and visible checks, CPU/bitmap allocations |
| 6 | Tune other cache/scheduler/renderer details | No evidence raw Canvas drawing is dominant; Bus cache-miss pattern needs identical-input comparison | Low to medium | Profile exact workload and compare distributions, allocations and event counts |

For every accepted M2 change, preserve the baseline APK identity and widget layout, record one workload at a time, compare same device conditions, verify visible output, run unit tests/lint/build, and report distributions, error counts, memory and battery limitations. Do not claim app-specific energy savings from whole-device discharge alone.

## Physical test actions still required

When the phone is available for supervised interaction:

1. Put the M0Bench Polaroid and Bus widgets on the same visible home page, with the M0Bench controls confirmed in accessibility hierarchy. Leave the five daily widgets and all 11 benchmark instances in place.
2. For screen cycles, begin with the phone unlocked on that page. Let the harness record current widget crop and process state, turn the screen off using the phone's power button, wake it, and unlock normally with the owner's configured method. Do not automate lock bypass. Repeat only when each starting state is confirmed; classify resident/cached/absent process separately. Never use force-stop as ordinary process death.
3. For battery trials, unplug USB and allow temperature/state to stabilize. Keep brightness, refresh rate, Wi-Fi/mobile connectivity, location and widget layout constant; collect short before/after ADB snapshots and then disconnect tracing for the 30-minute interactive and two-hour screen-off trials. An overnight run is useful only if the device can remain undisturbed. Record both Nimbule variants and report total-device discharge separately from app-attributed activity.

Until these physical sessions occur, M1.3 screen-wake and M1.5 battery remain pending. Do not leave the phone locked or unplugged as part of an unsupervised run.
