# M2.4 Background Efficiency — Initial Implementation

## Scope and status

This report tracks M2.4 background-efficiency changes on top of `a03a8a7`. It gates the dynamic music screen receiver on actual music-widget placement and changes the music fallback to a non-wakeup alarm. Clock scheduling, weather/calendar freshness, wallpaper alarms, and photo wake behavior are unchanged.

## Change

`MusicTicker.attach()` now checks the `AppWidgetManager` instance IDs for Music Card, Hero, Poster, and Rich. It registers the process-local screen-on/off receiver only if at least one of those providers has a hosted widget. If none are present, it unregisters any existing listener and cancels the fallback alarm.

All four music provider lifecycle callbacks reconcile this registration on `onEnabled()` and `onDisabled()`. The application-start call remains safe: it registers only when a music widget exists. Screen-on refresh behavior remains unchanged when at least one music widget is placed.

Pure policy tests cover no placed widgets, one placed widget, multiple widget types, and the conditions required to keep a fallback alarm. They do not replace launcher lifecycle verification.

## Non-wakeup music fallback

The five-minute music safety-net now uses `AlarmManager.ELAPSED_REALTIME` instead of `ELAPSED_REALTIME_WAKEUP`. The alarm can still run while the device is awake, but Android documents that if it expires while asleep it is delivered only after the device wakes; it does not wake the device itself. The existing dynamic screen-on callback also requests a fresh media snapshot when the process is alive. This intentionally trades a potentially delayed fallback during sleep for avoiding an alarm-induced wake. Music control taps and media callbacks remain event-driven and are unchanged. Battery impact and HyperOS delivery behavior have not yet been measured.

The fallback alarm type is covered by a unit test. Device-side alarm inspection and a matched unplugged comparison remain future validation.

## Process-start refresh gating

`NimbuleApp` previously submitted one initialization batch for Polaroid and Music on every process start, even when neither provider had a hosted widget. It now submits a target-specific initialization reason only for a placed consumer. `MusicTicker.attach()` returns the placement result from its existing provider scan, avoiding a second four-provider lookup at startup. This avoids starting a Polaroid worker or music capture for an absent widget group; when a widget is present, its previous recovery refresh remains. The change does not eliminate initialization work for the owner's current layout, which has both groups. Frequency and energy impact remain unmeasured.

The clock's Handler pulse and non-wakeup RTC alarm remain in place: the Handler services minute transitions while the process is live, while the alarm preserves refresh after ordinary process death. `lastShownMinute` prevents duplicate same-minute draws, and `schedulingLock` serializes scheduling changes. No source evidence justified removing either path without weakening one of those behaviors.

Weather and Calendar periodic registrations also remain in `NimbuleApp.onCreate()`. Their unique periodic requests use `ExistingPeriodicWorkPolicy.UPDATE`, which applies the current specification while preserving the enqueue schedule. Replacing it with `KEEP` would ignore a changed request specification; no measured enqueue cost justifies that trade-off yet. The wallpaper startup path's sunset pin is persisted as a one-time migration, and automatic mode calls `applyCurrentIfNeeded()`, which checks the last applied day-part and skips `WallpaperManager` when it is already current. No wallpaper or periodic-worker policy was changed in this pass.

## Follow-up: last-widget removal race

An in-flight `MusicPublisher.pushNow()` could observe a placed widget, then finish after the final instance was removed and recreate the fallback alarm after `onDisabled()` had canceled it. The follow-up change closes this race:

- `MusicTicker.schedule()` now rechecks current widget placement while holding the same lock used for receiver registration changes. It cancels instead of scheduling when the last widget is gone.
- `MusicTicker.cancel()` now uses that same lock, serializing screen-off/last-widget cancellation against fallback scheduling. If a schedule operation is already checking placement, cancellation follows it and removes the resulting alarm; if cancellation wins first, the later schedule rechecks screen and placement state before setting an alarm.
- `MusicPublisher.pushNow()` checks placement before reading MediaSession/audio-device state or persisting music state. With no dedicated music widget, it skips that work and cancels any stale fallback.
- A repository-wide Kotlin reference search found `MusicRepository` is only written by `MusicPublisher` and has no current `.latest()` consumer. Widget initialization uses the separate Glance state path in `writeStateFor()`, and optimistic media-control actions continue to persist and publish their snapshot. No observed Capsule/Now/settings consumer depends on the skipped no-widget `pushNow()` persistence path.
- Provider `onDisabled()` callbacks run the Glance superclass lifecycle before reconciling registration.
- Tests cover fallback eligibility for no track, non-interactive screen, no widget, and an active placed widget.

## Evidence and limits

- Source review confirmed the old startup path registered the music screen receiver unconditionally. Its screen-on callback forced a `MusicPublisher.pushNow()` even when no music provider was hosted.
- A filtered read-only scheduler snapshot was captured on the Redmi 13 5G at 2026-12-01 15:07:38 +05:30. USB power was connected, battery level was 76%, and reported temperature was 32.0 °C. These readings are excluded from battery comparisons.
- The filtered AlarmManager output showed a pending `CLOCK_TICK` using `AlarmManager.RTC` for the daily package. This is a non-wakeup alarm. Alarm history was not counted as currently pending work.
- The filtered JobScheduler output contained three WorkManager/SystemJobScheduler records for each installed Nimbule package. Some records reported unmet network or charging constraints. Scheduler records do not establish that a worker ran or how often it ran.
- The device's current music-widget placement set includes benchmark widgets; consequently, this device session did not exercise the no-music-widget branch. The branch is unit-tested but not yet launcher-verified.
- A candidate APK was built and its signer SHA-256 matched the installed M0Bench signer (`b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`). It was installed in place over USB. The 11 M0Bench widget instances remained, and `READ_MEDIA_IMAGES` stayed granted with AppOps `allow`. The daily app remains `0.9.20-debug`, version code 52; it was not installed or changed.
- Candidate M0Bench APK SHA-256: `F5B71E6C5C65B6786CCF509F7693516614E9E55072BA932D32FE0D3F36348A6D`.
- No unplugged trial, CPU comparison, per-app energy attribution, or battery improvement was measured. The no-music-widget branch has not been device-tested because the benchmark layout contains music widgets and its 11 instances were preserved.

## Verification

Command:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleM0Bench :app:lintM0Bench --no-daemon
```

Result after the initial change: `BUILD SUCCESSFUL` in 5m37s; 125 unit tests passed with 0 failures, 0 errors, and 0 skipped. After the race fix: `BUILD SUCCESSFUL` in 7m44s; 126 unit tests passed with 0 failures, 0 errors, and 0 skipped. M0Bench lint completed with 0 errors and 56 warnings. `git diff --check` passed.

After changing the fallback alarm to non-wakeup, the same command completed successfully in 7m33s. All 127 unit tests passed with 0 failures, 0 errors, and 0 skipped; M0Bench lint completed with 0 errors and 56 warnings. The new policy test asserts `ELAPSED_REALTIME`.

After serializing fallback cancellation with scheduling and gating process-start refreshes by placed Polaroid/Music consumers, the same test/build/lint tasks completed successfully in 3m28s. All 128 unit tests passed with 0 failures, 0 errors, and 0 skipped; M0Bench lint completed with 0 errors and 56 warnings. The latest candidate was not installed during this pass; no phone state was changed.

The candidate APK SHA-256 is `D02CA699235868C35B1725375551407B3153745A1865A4755F14E41EBE9E18E4`. Before installation, `apksigner` reported the same signer digest for the installed and candidate M0Bench APKs: `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`. `adb install -r` succeeded for `app.nimbule.m0bench`; package version remained `0.9.20-m0bench` / version code 52. The read-only widget-host snapshot still listed the 11 existing M0Bench instances, and `READ_MEDIA_IMAGES` remained `allow`. No daily-app APK was installed.

After reconnecting USB ADB at 2026-12-01 17:31:37 IST, a filtered AlarmManager inspection showed the M0Bench `CLOCK_TICK` pending as `RTC` and no currently pending `MUSIC_TICK`. Alarm history showed seven `MUSIC_TICK` wakeups attributed to the unchanged daily `app.nimbule.debug` UID; M0Bench's alarm statistics showed zero wakeups (its listed alarm activity was the non-wakeup clock tick). This supports keeping the daily package separate and unchanged, but does not prove a fallback alarm was scheduled by the candidate. Since no M0Bench fallback was pending, this device snapshot cannot verify the new alarm type in AlarmManager. The phone was USB-powered; `settings global low_power` returned `0` in this charging snapshot. This does not alter the earlier unplugged Battery-Saver-on smoke result and is not a battery measurement. No permissions or settings were changed.

## Wireless battery-saver idle smoke — 2026-12-01

The owner confirmed battery saver is normally enabled. It was left enabled as the test condition; saver-off behavior was not compared.

- Wireless ADB connected successfully. At both captures the phone reported `USB powered=false`, `AC powered=false`, and `status=3` (discharging); global `low_power=1`.
- A 15m38s screen-off idle interval ran from 15:52:33 to 16:08:11 local time. No continuous ADB polling was used. The owner began waking the phone at the end of the interval, so the end capture may include a brief screen-wake transition.
- Battery level remained 80%. The reported charge counter changed from 3,369,505 µAh to 3,351,352 µAh (−18,153 µAh, approximately −18.2 mAh). Voltage changed from 4,059 mV to 4,089 mV; reported temperature changed from 31.0 °C to 29.0 °C. These are single whole-device readings, not an Nimbule energy measurement or a reliable battery-life estimate.
- The filtered pending-alarm view showed one `RTC` alarm for each installed Nimbule package at both ends. These are non-wakeup clock alarms; no Nimbule wakeup alarm appeared in the filtered pending entries. Alarm history was not used as a count of executions.
- JobScheduler records were present for both app variants, but the snapshot cannot establish that those jobs executed during this interval. No start/end per-app Batterystats delta or CPU-runtime delta was captured.
- Local redacted start/end snapshots are in ignored build outputs: `app/build/m2_4_wifi_smoke_start.txt` and `app/build/m2_4_wifi_smoke_end.txt`. No trace or personal content was collected.

This completes only the short idle smoke. Matched two-hour screen-off trials and longer daily-use comparisons remain open. The sample is too short and too noisy to claim a battery improvement or app-attributed energy use.

## Remaining M2.4 work

- Verify add/remove receiver registration on a test layout without changing the owner's daily widgets or the 11-widget benchmark layout.
- Measure screen-on receiver calls and MusicPublisher invocations with and without music widgets in a controlled isolated package.
- Capture a matched unplugged trial over wireless ADB before claiming battery impact.
- Audit clock Handler/alarm callback duplication, periodic WorkManager registration, and application-initialization refresh frequency before changing those behaviors.
- Preserve the intentional user-enabled wallpaper `RTC_WAKEUP` schedule until a matched correctness and power comparison justifies a change.

## Android API reference

- [AlarmManager `ELAPSED_REALTIME`](https://developer.android.com/reference/android/app/AlarmManager#ELAPSED_REALTIME): elapsed-realtime alarm that does not wake the device; delivery is deferred until the next wake if it expires during sleep. Retrieved 2026-12-01.
- [ExistingPeriodicWorkPolicy](https://developer.android.com/reference/androidx/work/ExistingPeriodicWorkPolicy): `UPDATE` applies a new specification to existing pending unique periodic work and preserves its enqueue time unless periodicity changes. Retrieved 2026-12-01.
