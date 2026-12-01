# M2.4 Background Efficiency — Initial Implementation

## Scope and status

This is the first narrowly scoped M2.4 source change on top of `a03a8a7`. It gates the dynamic music screen receiver on actual music-widget placement. It does not change the five-minute music fallback, clock scheduling, weather/calendar freshness, wallpaper alarms, or photo wake behavior.

## Change

`MusicTicker.attach()` now checks the `AppWidgetManager` instance IDs for Music Card, Hero, Poster, and Rich. It registers the process-local screen-on/off receiver only if at least one of those providers has a hosted widget. If none are present, it unregisters any existing listener and cancels the fallback alarm.

All four music provider lifecycle callbacks reconcile this registration on `onEnabled()` and `onDisabled()`. The application-start call remains safe: it registers only when a music widget exists. The existing `MusicPublisher.pushNow()` behavior, including screen-on refresh when a music widget is placed, is unchanged.

Pure policy tests cover no placed widgets, one placed widget, and multiple widget types. They do not replace launcher lifecycle verification.

## Evidence and limits

- Source review confirmed the old startup path registered the music screen receiver unconditionally. Its screen-on callback forced a `MusicPublisher.pushNow()` even when no music provider was hosted.
- A filtered read-only scheduler snapshot was captured on the Redmi 13 5G at 2026-12-01 15:07:38 +05:30. USB power was connected, battery level was 76%, and reported temperature was 32.0 °C. These readings are excluded from battery comparisons.
- The filtered AlarmManager output showed a pending `CLOCK_TICK` using `AlarmManager.RTC` for the daily package. This is a non-wakeup alarm. Alarm history was not counted as currently pending work.
- The filtered JobScheduler output contained three WorkManager/SystemJobScheduler records for each installed Nimbule package. Some records reported unmet network or charging constraints. Scheduler records do not establish that a worker ran or how often it ran.
- The device's current music-widget placement set includes benchmark widgets; consequently, this device session did not exercise the no-music-widget branch. The branch is unit-tested but not yet launcher-verified.
- No unplugged trial, CPU comparison, per-app energy attribution, or battery improvement was measured. No app was installed or replaced during this M2.4 change.

## Verification

Command:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleM0Bench :app:lintM0Bench --no-daemon
```

Result: `BUILD SUCCESSFUL` in 5m37s; 125 unit tests passed with 0 failures, 0 errors, and 0 skipped. M0Bench lint completed with 0 errors and 56 warnings. `git diff --check` passed.

## Remaining M2.4 work

- Verify add/remove receiver registration on a test layout without changing the owner's daily widgets or the 11-widget benchmark layout.
- Measure screen-on receiver calls and MusicPublisher invocations with and without music widgets in a controlled isolated package.
- Capture a matched unplugged trial over wireless ADB before claiming battery impact.
- Audit clock Handler/alarm callback duplication, periodic WorkManager registration, and application-initialization refresh frequency before changing those behaviors.
- Preserve the intentional user-enabled wallpaper `RTC_WAKEUP` schedule until a matched correctness and power comparison justifies a change.
