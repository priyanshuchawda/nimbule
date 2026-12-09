# V3 Transit T1 — Lifecycle and adaptive refresh

## Scope

T1 changes only visible-screen transit execution policy for the offline Metro map and PMPML bus tracker. It preserves the existing Compose UI, route data, schedule matching, map rendering, polling source, and widget implementations. No worker, service, wake lock, exact alarm, dependency, or new network request was added.

## Execution policy

| Work | Normal mode | Battery Saver | Idle behavior |
|---|---:|---:|---|
| Offline bus prediction, vehicles active | 5 seconds | 15 seconds | When empty, sleep to the next route departure; check at least every 15 / 30 minutes |
| Offline Metro positions, trains active | 5 seconds | 15 seconds | When empty, sleep to the next service departure; check at least every 15 / 30 minutes |
| Live PMPML refresh | 30 seconds | 60 seconds | After failures, exponential retry with jitter, capped at 5 minutes |
| Selected bus GPS-age text | At age-minute or stale threshold | Same | No per-second timer; isolated to the details panel |
| Static full Metro network map | Event-driven | Event-driven | No periodic loop |

Each map effect still runs under `repeatOnLifecycle(RESUMED)`. Entry, resume, route/mode change, and Battery Saver change restart the relevant effect and perform an immediate refresh. No active service event is skipped: bus daily matrices search the previous, current, and next two service dates (to cover after-midnight times); Metro checks active calendars and exceptions through the next two weeks. A safety wake handles longer service gaps and wall-clock changes.

Live refresh continues to use the existing Reclaim feed and 30-second baseline cadence. Backoff is only used after failed refreshes; success resets the failure count. Battery Saver changes the normal live cadence to 60 seconds. An ordinary resume or route selection still causes an immediate refresh.

## Cancellation and stale responses

- Screen lifecycle scopes remain the cancellation boundary.
- Transit UI catches rethrow `CancellationException` rather than turning it into a displayed error or fallback.
- Route detail loading checks coroutine activity between variants; live snapshot loading checks between bounded blocking feed requests.
- Live HTTP requests retain their existing 6-second connect and 8-second read timeouts and response-size cap. A blocked `HttpURLConnection` call may take until its timeout to return; cancellation is therefore bounded rather than guaranteed to interrupt the socket immediately.
- Request generations prevent responses from an older route/mode effect from publishing after a newer request begins. Selected-route UI filtering remains an additional guard.
- GPS timestamp freshness remains based on the observation timestamp, not the fetch time.

## Files changed

- `app/src/main/java/app/nimbule/data/TransitRefreshPolicy.kt` — shared cadence, idle wake, retry, age-label, cancellation, and request-generation policy.
- `app/src/main/java/app/nimbule/ui/TransitPowerSaver.kt` — observes the system Battery Saver broadcast only while a transit screen is composed.
- `app/src/main/java/app/nimbule/metro/engine/MetroScheduleResolver.kt` — next-departure lookup respecting service calendars, exceptions, frequency blocks, and after-midnight times.
- `app/src/main/java/app/nimbule/data/PmpmlBusScheduleResolver.kt` — next departure lookup for the selected daily timetable routes.
- `app/src/main/java/app/nimbule/data/PmpmlLiveDataSource.kt` — coroutine cancellation propagation and cancellation checks between live feed requests.
- `app/src/main/java/app/nimbule/ui/MetroMapActivity.kt` — 5/15-second active prediction cadence, event-aware idle wait, immediate resume/entry calculation.
- `app/src/main/java/app/nimbule/ui/PmpmlBusMapActivity.kt` — 5/15-second offline cadence, 30/60-second live cadence, retry backoff, isolated age refresh, and stale-response guards.
- `app/src/test/java/app/nimbule/data/TransitRefreshPolicyTest.kt` — cadence, Battery Saver, backoff, idle, age boundary, cancellation, and request generation cases.
- Existing Metro and bus schedule resolver tests — next departure, route filtering, calendar exception, and midnight cases.

## Verification

The following command completed successfully with strict dependency verification:

```powershell
.\gradlew.bat --no-daemon --dependency-verification=strict :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

- **174 JVM unit tests passed** (0 failures, errors, or skips).
- `lintDebug` passed with **58 warnings and no errors**.
- `assembleDebug` produced `app/build/outputs/apk/debug/app-debug.apk`.
- Kotlin compilation reported three existing unnecessary non-null assertion warnings in `PmpmlBusMapActivity.kt`; no compilation errors.
- `git diff --check` passed.

No physical-device benchmark or APK installation is part of T1. These code changes target less frequent work; they do not establish a measured battery-life or CPU improvement. A later user check should confirm the map markers update acceptably at the new cadence and that Battery Saver changes are observed on-device.

## Deliberate limits

- No exact-departure sleep beyond the two-week Metro lookahead; long or unusual closures use the capped safety check.
- Live failures use bounded exponential backoff; this does not add retries when the app is backgrounded.
- Blocking HTTP is timeout-bounded and checked for cancellation between requests, but not guaranteed to interrupt mid-read immediately.
- No rendering, trip-matching algorithm, route cache, widget, timetable, or dataset optimization is included; those remain later V3 tasks.
