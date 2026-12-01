# M2.4 Background Activity Audit — Initial Evidence

## Status

This is an initial source audit and one read-only Android 16 device snapshot, with a focused follow-up on music scheduling. It is not a background-energy measurement. The music receiver is placement-gated and its fallback is now non-wakeup; other scheduling changes remain measurement-gated. M1 screen-wake and unplugged battery tests remain open.

## Source inventory

| Path | Current behavior verified in source | Screen-off / placement behavior |
| --- | --- | --- |
| `app/src/main/java/app/nimbule/NimbuleApp.kt` | Every process start enqueues unique periodic weather/calendar work, installs a wallpaper-color listener, attaches clock/music screen receivers, requests photo/music recovery refresh only for the corresponding placed widget groups, and reconciles wallpaper schedule asynchronously. | Photo/music startup refresh is placement-gated. Periodic work registration remains unconditional; execution frequency and enqueue cost are not measured. |
| `app/src/main/java/app/nimbule/widgets/ScallopClockWidget.kt` (`ClockTicker`) | Attaches a dynamic receiver for screen on/off/user-present; `showNow` and `schedule` check for a placed clock. While interactive, a main-thread Handler and a non-wakeup `AlarmManager.RTC` alarm both align updates to minute boundaries. Screen off removes Handler callbacks and cancels the alarm. | Clock drawing is placement-gated and stops on screen off. The alarm is RTC/non-wakeup, so it does not itself wake the device. Handler plus alarm may duplicate delivery and should be measured before changing. |
| `app/src/main/java/app/nimbule/widgets/ScallopClockWidget.kt` (`ClockTicker` screen callback) | Screen on refreshes a placed clock, schedules its next minute, invokes Polaroid unlock coordination, and refreshes Bus only when a Bus widget exists. | Dynamic receiver exists only while the process is alive. There is no guarantee after process death. |
| `app/src/main/java/app/nimbule/widgets/PolaroidUnlock.kt` | Tracks screen-on/unlock state and submits a shuffle when the applicable screen/unlock event arrives; manual shuffle uses its own receiver. | Event-driven; no Polaroid polling alarm or service. Dynamically registered delivery depends on process lifetime. |
| `app/src/main/java/app/nimbule/widgets/MusicTicker.kt` and `app/src/main/java/app/nimbule/receivers/MusicTickReceiver.kt` | A dynamic screen receiver cancels fallback on screen off. On screen on it calls `MusicPublisher.pushNow(force=true)`. The five-minute fallback now uses `ELAPSED_REALTIME` (non-wakeup), with a ten-minute window, and is scheduled only while interactive, `keepAlive` is true, and a music widget is placed. | `pushNow` checks placement before capturing MediaSession/audio-device state or persisting music data. With no dedicated music widget it skips that work and cancels any stale fallback. `pushOptimistic` and `writeStateFor` are separate widget-driven paths and remain intact. The non-wakeup type is covered by a unit test; real device delivery and energy impact are unmeasured. |
| `app/src/main/java/app/nimbule/data/MusicPublisher.kt` | Normal `pushNow` checks placed Glance IDs, writes state/art and updates each placed widget; it schedules the fallback only when a widget is placed and a track exists. `writeStateFor` has a separate scheduling path based on track presence. | Multiple entry points mean placement gating must be checked at the call site, not inferred from `pushNow` alone. No behavior changed in this audit. |
| `app/src/main/java/app/nimbule/widgets/WallpaperDayPartScheduler.kt` and `app/src/main/java/app/nimbule/receivers/WallpaperDayPartTickReceiver.kt` | When automatic wallpaper scheduling is enabled, schedules one `RTC_WAKEUP` day-part boundary with `setAndAllowWhileIdle`; receiver uses bounded `goAsync`, applies only current configured state, and reschedules. | Intentional wake-capable alarm for a user-enabled feature. Preserve until a matched functional and battery comparison establishes a safe alternative. |
| `app/src/main/java/app/nimbule/workers/WeatherRefreshWorker.kt` | Unique 30-minute periodic work requires connected network; one-time refresh also requires network. It reads location/cache, calls Open-Meteo on IO, persists results, then requests Glance updates for capsule, weather and Now. | Enqueued at every app process start, regardless of weather/capsule/Now placement. WorkManager uniqueness prevents duplicate named periodic work; enqueue calls may still perform scheduling/database work. Actual execution count not measured here. |
| `app/src/main/java/app/nimbule/workers/CalendarRefreshWorker.kt` | Unique 30-minute periodic work; reads calendar, calculates day counts, persists, updates capsule and Now. | Enqueued at every app process start, regardless of calendar/capsule/Now placement. No network constraint. Actual execution count not measured here. |
| `app/src/main/java/app/nimbule/ui/MainActivity.kt` | Permission actions can enqueue immediate and periodic weather/calendar work. Permission-result flows also request affected widget updates. | User-driven except the unconditional application-start calls above. |

## Read-only device snapshot

Captured 2026-12-01 on Redmi 13 5G, Android 16/API 36, with both `app.nimbule.debug` and `app.nimbule.m0bench` installed. The snapshot is state at capture time, not a long-running trial.

- Screen state: asleep; USB powered; battery 63%; reported temperature 30.0 °C. This is not a valid discharge baseline.
- `app.nimbule.m0bench` AppOps for `READ_MEDIA_IMAGES` and `READ_MEDIA_VISUAL_USER_SELECTED` were both `ignore`; no personal media access was granted.
- `dumpsys alarm` showed a `CLOCK_TICK` RTC alarm for each Nimbule package in the pending-alarm section observed earlier in the same session. The clock alarm is non-wakeup by source and device alarm type. `MUSIC_TICK` entries also occur in alarm history; history entries are not evidence of a currently pending alarm or present energy use.
- `dumpsys jobscheduler` showed scheduled Weather/Calendar worker records for both package variants and Glance `SessionWorker` records. Do not count every historical/active job record as a periodic run. The M0Bench weather job shown in the snapshot had an unsatisfied connectivity constraint.
- `dumpsys activity exit-info app.nimbule.m0bench` contained recent `LOW_MEMORY` process exits during the benchmark session. This demonstrates that process absence occurs under the test workload, but is not a controlled screen-wake test and does not establish failure or success of a wake-triggered refresh.
- No battery saver state, app-specific energy attribution, wake-lock duration, or unplugged interval was measured. No alarms, jobs, permissions, widgets, or app settings were changed.

## M2.4 hypotheses to test before changing behavior

1. Measure screen-on receiver calls and music publications with/without music widgets. The no-widget guard now runs before MediaSession/audio-device reads, while music-widget rendering and state initialization retain their dedicated paths.
2. Determine whether the clock Handler and RTC alarm both cause duplicate publications at a minute boundary. `lastShownMinute` already gates same-minute rendering and `schedulingLock` serializes updates; compare actual receiver/update counts, not schedule-call counts alone.
3. Determine whether unconditional periodic work enqueueing on process creation is material. `ExistingPeriodicWorkPolicy.UPDATE` is used with fixed request specifications; do not remove weather/calendar freshness behavior based on enqueue call frequency alone.
4. Count Glance composition and publication after one scheduled day-part event, distinguishing intended wallpaper-derived changes from unrelated refresh fan-out.
5. Correlate app process starts/exits with system jobs, alarms, and receiver events during an unplugged controlled trial. Report whole-device discharge separately from app-specific activity.

## Next validation

Further clock, WorkManager, wallpaper, and application-initialization schedule changes are deferred until current event frequencies are captured. The next safe measurements are resident/cached/naturally absent screen-wake tests and a matched unplugged interactive/screen-off trial. USB charging, historical alarm counters, scheduled job records, and `ApplicationExitInfo` alone cannot establish battery savings or an app-attributed energy figure.

## Platform references

- [`AlarmManager.RTC` and `RTC_WAKEUP`](https://developer.android.com/reference/android/app/AlarmManager): RTC is non-wakeup; RTC_WAKEUP can wake the device. This documents the API contract, not HyperOS delivery timing.
- [WorkManager periodic work](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work): minimum interval and constraints; execution may be deferred by OS scheduling.
- [Updating existing unique work](https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/update-work): UPDATE modifies an existing unique periodic work request; this is not a guarantee that no enqueue bookkeeping occurs on process start.
