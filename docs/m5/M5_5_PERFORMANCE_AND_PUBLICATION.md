# M5.5 — Performance and Widget Publication

Date: 2026-12-17

Starting revision: `769e36df44aa9ece1907ee924860b04e77fee8cb`

Build variant: `debug` (`app.nimbule.debug`)

Device: Redmi 13 5G, Android 16 / API 36, HyperOS launcher

## Summary

The source audit found established, widget-specific serialization and coalescing mechanisms, but also found that application startup and `MainActivity` repeatedly call the enqueue methods for the same static weather and calendar periodic work. The focused change switches the conflict policy for those requests from `UPDATE` to `KEEP`: the enqueue calls still occur, while WorkManager leaves an existing pending specification unchanged. If no request exists, WorkManager inserts it.

No cross-widget global lock, framework migration, dependency, or timetable change was introduced. No reproducible stale widget publication defect was found in this review, so the existing independent publisher mechanisms were retained.

## Source-to-publication map

| Surface | Main inputs and triggers | Publication path and ordering |
| --- | --- | --- |
| Smart Glance / Now | Notification events, app initialization, weather and calendar refresh, explicit refresh and card actions | `WidgetRefresh` actor serializes and coalesces requests for 350 ms. `NowWidget.updateAll` has a per-process mutex and reads current data after acquiring it. Weather and calendar workers can also request Now publication directly; these calls still pass through the same mutex. |
| Weather Bubble | Weather refresh and explicit refresh | `WeatherRefreshWorker` publishes only when current conditions changed; `WidgetRefresh` handles explicit and app-level refresh. |
| Music Rich | Media-session callbacks, widget actions, ticker and widget placement | `MusicPublisher` owns state publication and serializes state mutations; artwork work is separately coordinated. Glance updates target the current widget IDs. |
| Bus | Refresh actor, widget actions and placement/size changes | `BusLineFastPush` serializes publication, reads the selected stop under its lock, groups compatible widget sizes and suppresses unchanged fingerprints unless a forced update is requested. Timetable data was not inspected or changed. |
| Polaroid | Refresh actor, receiver actions and photo permission changes | `PolaroidFastPush` uses one rendering executor with one active and at most one coalesced pending request; it reports publication outcomes and recycles the rendered bitmap. |
| Scallop Clock | App attachment, clock ticker and explicit refresh | `ScallopClockFastPush` renders and publishes a bitmap. `WidgetRefresh` invalidates the renderer before requesting a current face. |

The refresh actor is process-local and coordinates only requests routed through it. Each widget retains its own publication mechanism; this avoids serializing unrelated surfaces. ADB showed six active Nimbule widget instances. On the captured home-screen page, Bus, Smart Glance, Clock and Polaroid were visible. The other widget instances remained registered, but were not all visible on that page.

## Confirmed change

`WeatherRefreshWorker.enqueuePeriodic()` and `CalendarRefreshWorker.enqueuePeriodic()` now use `ExistingPeriodicWorkPolicy.KEEP`.

`NimbuleApp.onCreate()` invokes both methods, and `MainActivity` can invoke them again during startup/permission setup. Those enqueue method calls remain. The requests have static 30-minute intervals and unchanged constraints. Previously, `UPDATE` applied the supplied specification to existing unique work; `KEEP` leaves an existing pending specification untouched and inserts a request only when none exists, matching the current static-request use case. If an interval or constraint must change in a future release, update the existing request deliberately rather than relying on `KEEP` to apply the new specification. See the [WorkManager policy reference](https://developer.android.com/reference/androidx/work/ExistingPeriodicWorkPolicy).

## Device measurements

### Method

- Connected ADB device: serial `1431df87`; Redmi 13 5G; Android 16 / API 36.
- Installed the generated debug APK in place with `adb install -r`; no app data was cleared and no widget was removed.
- Captured Perfetto system traces around cold launches after `am force-stop`. Two baseline traces were taken before the change and two after it. The first post-install trace includes package-update rescheduling and is not treated as a like-for-like launch sample.
- Used monotonic Perfetto trace slices for app launch, `Application.onCreate`, periodic enqueue spans and WorkManager scheduler execution. Traces were collected with the Android performance analyzer; its power-rail source was unavailable, so no energy measurement is reported.
- Captured a short foreground-idle CPU sample and `dumpsys meminfo`, `dumpsys appwidget`, `dumpsys jobscheduler`, `dumpsys gfxinfo` and application exit history. The device was USB-powered and approximately 32°C during profiling.

### Results

| Measurement | Before | After | Interpretation |
| --- | ---: | ---: | --- |
| Cold-launch slice, two samples | 2,331 ms; 1,646 ms | 1,777 ms; 1,710 ms | Large run-to-run spread and debug/JIT/profile overhead. These samples do not establish an end-to-end launch improvement. |
| `Application.onCreate` slice | 77 ms; 51 ms | 44 ms in the comparable post-install run | Small sample; not used as a performance claim. |
| Weather periodic-work update trace spans | 137 ms; 48 ms in the baseline traces | Enqueue method still runs; existing-request handling was not separately timed in the post-change traces | The traces show baseline WorkManager processing, but do not establish a zero-cost call or quantify the savings from `KEEP`. |
| Calendar periodic-work update trace spans | 74 ms; 63 ms in the baseline traces | Enqueue method still runs; existing-request handling was not separately timed in the post-change traces | Same limitation as weather. |
| WorkManager replacement slices observed | Baseline traces contained `EnqueueRunnable_REPLACE` slices of 124, 64, 42, 106, 58 and 26 ms alongside periodic-work spans | Generic scheduling/rescheduling slices remained; post-change tracing did not isolate the existing-request `KEEP` path | The generic slices are not attributed exclusively to these periodic requests, so they are not summed as launch savings. |
| Foreground idle CPU, five samples | — | 0%, 0%, 0.5%, 0%, 0% for Nimbule | Warm foreground process was sleeping during the short sample; this does not represent background or interactive workload CPU. |
| Active-process memory snapshot | — | PSS 121,565 KiB; RSS 222,200 KiB; bitmap malloced 8,323 KiB | One debug process snapshot taken after profiling; not a before/after comparison. |
| Active widget bitmap cache from `dumpsys appwidget` | — | About 3,238,012 bytes across six instances | Aggregate host diagnostic, not the bitmap size of one update payload and not directly comparable to the Android 17 per-payload cap. |

The `gfxinfo` sample contained only five frames and was collected during tracing; it is too small and intrusive for a jank conclusion. Debug traces include JIT and profiler overhead. No statistically meaningful total CPU, launch, memory or rendering improvement is claimed.

## Android 17 bitmap limit readiness

The phone runs Android 16 and the app currently targets API 36. Android documents a strict `RemoteViews` bitmap memory ceiling for Android 17 apps targeting API 37 or higher; for targets 36 and lower, Android 17 logs violations rather than rejecting the update. This milestone did not migrate the target SDK or change bitmap rendering. Current active-widget cache totals were recorded as a forward-looking inventory only; they do not prove that every update payload is below a future limit. See [Android 17 behavior changes](https://developer.android.com/about/versions/17/behavior-changes-17).

## Validation

- `:app:testDebugUnitTest`: 220 tests, 0 failures, 0 errors, 0 skipped.
- `:app:lintDebug`: passed; existing warnings remain and were not mass-cleaned.
- `:app:assembleDebug`: passed as part of the same Gradle invocation.
- APK installed in place on `app.nimbule.debug`; package remained version `0.9.24-debug`, code 56.
- Existing widget instances remained registered (six Nimbule instances); current scheduled WorkManager jobs remained present after update.
- Home-screen screenshot after install showed Bus, Smart Glance, Scallop Clock and Polaroid content with the existing wallpaper. No widget removal or app-data clear was used.
- Recent application exit history showed package-update stops from installation and historical low-memory exits. No new crash or ANR was observed in the post-install validation window. Earlier low-memory exits remain unresolved and are deferred to M5.6.
- Transit schedule assets, departure times and timing offsets were not audited, tested or modified, as requested.

## Artifact

- `app/build/outputs/apk/debug/app-debug.apk`
- Size: 54,086,757 bytes
- SHA-256: `E6B295F625984568462B8BBD25B7DA8BA48A431E81F29C7232FE5006D1487360`

## Limitations and follow-up

- The short traces do not quantify time saved by `KEEP` or establish a user-visible launch or CPU improvement. The enqueue methods continue to be called.
- One memory snapshot is not a memory trend. M5.6 should investigate the historical low-memory process exits with repeated, state-matched samples.
- Widget publication counts, per-payload RemoteViews bytes, render timing by surface and launcher-visible latency were not measured consistently enough to support before/after claims.
- Existing widget-level ordering, coalescing and change detection were audited and retained; no new global publication coordinator was justified by reproducible evidence.
- Periodic work request changes require an explicit policy/update path because `KEEP` intentionally preserves a pending request's existing specification.

## Commands used

```powershell
adb -s 1431df87 shell am force-stop app.nimbule.debug
adb -s 1431df87 shell monkey -p app.nimbule.debug 1
adb -s 1431df87 shell dumpsys meminfo app.nimbule.debug
adb -s 1431df87 shell dumpsys appwidget
adb -s 1431df87 shell dumpsys jobscheduler
adb -s 1431df87 shell dumpsys gfxinfo app.nimbule.debug
adb -s 1431df87 shell dumpsys activity exit-info app.nimbule.debug
adb -s 1431df87 shell screencap -p /sdcard/m55-home.png
adb -s 1431df87 pull /sdcard/m55-home.png "$env:TEMP\m55-home.png"
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The collected Perfetto traces and screenshots remain outside Git under the Windows temporary directory.
