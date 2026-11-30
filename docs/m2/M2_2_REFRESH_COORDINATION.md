# M2.2 Refresh coordination

## Status

Implementation is in progress on `m2/refresh-coordination`, based on M2.1 commit `b631569`. This change routes the existing broad refresh call sites through a process-local, serialized coordinator. It does not change wallpaper content, add a service, or add periodic work.

## Changes in this branch

- Refresh requests carry a reason and a target set. Wallpaper application and wallpaper color notifications request the same affected provider set and are coalesced during a 350 ms window.
- Photo-permission refresh targets Polaroid only. Bluetooth permission and earbud-status refresh target Capsule, Music and Now. Explicit refresh remains immediate and targets all providers.
- Requests are accumulated under synchronization and consumed by one coroutine actor. An immediate request ends the current coalescing window; it is not discarded when mixed with other reasons.
- The old path explicitly called Music Poster and Music Rich `updateAll()` after `MusicPublisher.pushNow()`. Source inspection confirms `pushNow()` already updates Card, Hero, Poster and Rich instances, so the redundant calls were removed.
- Batch and per-target trace spans are emitted through the existing M0Bench-only trace gate. Request spans close in `finally`; unexpected batch errors are logged without permanently terminating the actor.
- M0Bench has a `refresh-burst` diagnostic action that submits paired simulated wallpaper-applied and wallpaper-colors-changed requests. It does not change the system wallpaper. This is a deterministic simulation, not proof of actual wallpaper-event delivery.

## Source baseline observations

Before this change, `WidgetRefresh.all()` rendered Clock, Bus and Polaroid immediately for every call, then canceled and restarted only the delayed Glance fan-out. Wallpaper application and `WallpaperManager` color changes could independently call that method. Also, the delayed fan-out called `MusicPublisher.pushNow()` and then explicitly requested Music Poster and Music Rich again, despite those widgets already being updated by the publisher.

Provider lifecycle callbacks remain provider-owned and direct. The global coordinator is for state-change fan-out, not AppWidgetProvider setup, resize, restore or deletion callbacks.

## Verification

- `:app:testDebugUnitTest`: passed, 107 tests and zero failures; includes concurrent accumulator, reason/target, and late-arriving request tests.
- `:app:assembleDebug` and `:app:assembleM0Bench`: passed.
- `:app:compileM0BenchKotlin`: passed as part of benchmark APK assembly.
- `:app:lintM0Bench`: completed without a reported lint failure.
- `git diff --check`: passed.
- The first combined build attempt failed in M0Bench R8 because the Windows system drive had only about 2.5 MiB free. After space was restored, the complete command `:app:testDebugUnitTest :app:assembleDebug :app:assembleM0Bench :app:lintM0Bench --no-configuration-cache` succeeded.
- The rebuilt M0Bench APK was signer-verified, installed as an in-place update to the isolated benchmark package, and traced. No updated daily APK was installed.

## On-device simulated refresh-burst smoke test

After restoring disk space, the candidate M0Bench APK was rebuilt, signer-checked against the installed benchmark package, and installed with `adb install -r` to `app.nimbule.m0bench` only. The APK SHA-256 before and after installation matched (`DAB933548AA0E7BD94EBC6053B213D7E5A50F5CF86D596FF3CC6F882C5D06BAF`). The widget host still reported 11 M0Bench instances and five `app.nimbule.debug` instances afterward. The daily package was not installed or modified.

Two 20-iteration diagnostic runs submitted 40 simulated requests each (20 `WALLPAPER_APPLIED` plus 20 `WALLPAPER_COLORS_CHANGED`). No wallpaper was changed. The warm-process run excluded the app-initialization request and showed:

| Trace result | Count or duration |
| --- | ---: |
| Wallpaper request markers | 40 (20 of each reason) |
| Coalesced refresh batches | 1 |
| Target dispatches | 7 (one for each target type) |
| Batch elapsed span | 309.79 ms |
| Clock target span | 45.46 ms |
| Bus target span | 24.28 ms |
| Polaroid dispatch span | 0.07 ms |
| Capsule target span | 43.26 ms |
| Music target span | 131.01 ms |
| Now target span | 10.91 ms |
| Weather target span | 54.32 ms |

Additional operation markers showed one Bus publication and one Polaroid operation/publication. One `BusLineFastPush.render` slice was incomplete, so its duration is not accepted from this trace. Polaroid ended with `PUBLISHED_EMPTY_PLACEHOLDER` because the isolated benchmark had no photo fixture or personal-gallery access; this does not measure real-photo decoding. Music update markers included two Music Rich instances. Glance target durations are `updateAll()` call spans and do not establish that all asynchronous composition or launcher-visible updates completed.

The first capture also contained one `APPLICATION_INITIALIZATION` request because it launched the isolated app process. That request joined the same burst batch; it is kept as a separate trace rather than mixed into the warm-run result.

Trace Processor parsed the warm trace and found all expected request, batch and target spans. It reported `power_rail_empty_packet=1`, so no power-rail result is available. It also reported 39 ftrace setup notices and skipped compact scheduler records (8 switch and 2 wake records). The inspected trace-buffer overwrite/read-gap counters were zero. Therefore the marker counts and application spans are usable for this smoke test; scheduler-derived CPU totals are not accepted as a complete measurement.

The M0Bench APK, package identity, device software snapshot, trace hashes and trace-health summary are retained in the local ignored `captures/m2/refresh-burst-run-manifest.json`. Raw traces remain local and are not committed.

## Measurement status and limitations

The M0Bench `refresh-burst` action produced one batch for each measured 40-request burst and one span for each target in the union. This is a deterministic simulation, not proof of actual wallpaper-event frequency or a before/after battery improvement. Glance `updateAll()` spans measure the API call boundary; they do not prove asynchronous Glance rendering or launcher-visible completion. Polaroid publication is also scheduled through its own renderer pipeline, so the coordinator target span represents dispatch rather than confirmed visible completion.

The 350 ms window is a bounded coalescing policy, not a measured optimal delay. Actual wallpaper-related event frequency and battery savings remain unmeasured. Explicit refresh avoids that coalescing window when it starts a batch, but requests still serialize behind work already in progress. M1 screen-wake and unplugged battery trials remain open.

## Next validation

Compare the candidate against the frozen baseline using a matched driver for repeated broad-refresh requests. The frozen APK predates the `refresh-burst` diagnostic action, so the same driver must be added without changing the frozen artifact or must invoke a baseline-supported entry point with equivalent work. Keep daily `app.nimbule.debug` and its widgets untouched. Do not merge this branch into `main` until the baseline comparison and remaining correctness checks are reviewed.
