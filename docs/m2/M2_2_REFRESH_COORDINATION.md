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

- `:app:testDebugUnitTest`: passed before the final combined build; includes concurrent accumulator and reason/target tests.
- `:app:assembleDebug`: passed.
- `:app:compileM0BenchKotlin`: passed.
- `:app:lintM0Bench`: completed without a reported lint failure.
- `git diff --check`: passed.
- Combined `:app:testDebugUnitTest :app:assembleDebug :app:assembleM0Bench :app:lintM0Bench` did not complete: the M0Bench R8 task failed while Gradle attempted to store the `outputDex` cache entry because the Windows system drive had only about 2.5 MiB free. This is an environment capacity failure, not a Kotlin compilation error.
- No M0Bench APK containing this change was installed. No updated-code Perfetto capture, on-device refresh burst, widget-publication count or battery result is claimed.

## Measurement status and limitations

The M0Bench `refresh-burst` action is prepared for a short Perfetto smoke capture. The expected evidence is a request span per submitted reason, one coalesced batch for a burst that fits the window, and target spans only for the union of requested targets. Glance `updateAll()` spans measure the API call boundary; they do not prove asynchronous Glance rendering or launcher-visible completion. Polaroid publication is also scheduled through its own renderer pipeline, so the coordinator target span represents dispatch rather than confirmed visible completion.

The 350 ms window is a bounded coalescing policy, not a measured optimal delay. Wallpaper-related execution counts and savings remain unmeasured. Explicit refresh avoids that coalescing delay when it starts a batch, but requests still serialize behind work already in progress. M1 screen-wake and unplugged battery trials remain open.

## Next validation

After freeing sufficient build space, rebuild and verify the M0Bench APK, confirm its signer and package, install only `app.nimbule.m0bench`, and capture a trace of a simulated duplicate-wallpaper burst. Then compare target/render/publication counts against the same deterministic burst on the frozen baseline. Keep the daily `app.nimbule.debug` installation and widgets untouched. Do not merge this branch into `main` until the candidate build and device checks pass.
