# M2.2 Refresh coordination

## Status

The refresh coordinator and matched simulated comparison are complete on `m2/refresh-coordination`. The implementation is based on M2.1 source revision `b631569` and remains process-local and serialized. No wallpaper content was changed; no service or periodic work was added. Actual scheduled wallpaper delivery, screen-wake behavior, and unplugged battery trials remain unverified.

## Changes

- Refresh requests carry a reason and target set. Wallpaper application and wallpaper color notifications share a 350 ms coalescing window. Permission changes target only their affected widgets; explicit refresh is immediate and covers all providers.
- Requests are accumulated under synchronization and consumed by one coroutine actor. Requests arriving during a batch are kept for the next batch. Provider failures are isolated so other targets continue.
- Removed redundant Music Poster and Music Rich `updateAll()` calls after `MusicPublisher.pushNow()`, which already updates those provider instances.
- Added `requestAndAwait()` for wallpaper alarm refreshes. Wallpaper receivers keep `goAsync()` pending through wallpaper application and actor batch completion, with a 7 second actor wait and 8 second receiver bound. Timeouts and target failures are logged. Work that exceeds this bound cannot be guaranteed to survive process termination.
- Clock scheduling and cancellation share a lock. Startup wallpaper reconciliation no longer uses `force=true`; it applies only when the stored day-part is stale and retains the next alarm.
- At M2.2 closure, the process-start `APPLICATION_INITIALIZATION` refresh for Polaroid and Music remained, with frequency and necessity unmeasured. M2.4 later split this into Polaroid and Music target-specific refreshes gated on whether those widget groups are placed; frequency with active consumers remains unmeasured.

## Matched simulated comparison

The predecessor comparison APK was built from production source revision `b631569cb423b8892bdd63c660aa2cafa09aaf84`, with a change only in the isolated M0Bench diagnostic activity to invoke the existing `WidgetRefresh.all()` path. It is an instrumented comparator, not the frozen M1 APK. Candidate production source is the closure changes in this branch based on `5135b85`, including the lifecycle fixes described below. Both variants used `app.nimbule.m0bench`, the same debug signer, the synthetic photo fixture, the connected Redmi 13 5G/API 36/HyperOS device, Android CLI System Tracing, and Perfetto v49.0. No actual wallpaper was changed.

Each burst iteration sent one simulated `WALLPAPER_APPLIED` plus one `WALLPAPER_COLORS_CHANGED` request. The predecessor harness called `WidgetRefresh.all()` twice per iteration.

| Workload | Pre-M2.2 comparator | Candidate |
| --- | --- | --- |
| 2 closely spaced requests | 2 `WidgetRefresh.all()` calls; 2 Bus shows; 2 Polaroid operations | 2 request markers; 1 batch; 1 Bus target; 1 Polaroid target |
| 10 closely spaced requests | 10 `WidgetRefresh.all()` calls; 10 Bus shows; 10 Polaroid operations | 10 request markers; 1 batch; 1 dispatch per target |
| 40 closely spaced requests | 40 `WidgetRefresh.all()` calls; 41 Bus shows and Polaroid operations in trace | 40 request markers; 1 batch; 1 dispatch per target |
| 6 requests as 3 pairs spaced 500 ms apart | 6 `WidgetRefresh.all()` calls; 6 Bus shows and Polaroid operations | 3 batches; 3 dispatches per target |

The 40-request predecessor trace includes one additional Bus and Polaroid operation beyond the 40 explicit calls. The predecessor application startup path also refreshes these widgets; the additional operation is treated as startup work and is not attributed to the burst. The directly matched 2- and 10-request captures show the expected request-to-operation counts without that extra event.

This establishes fewer target dispatch/render/publication requests for the simulated burst. It does not establish a CPU, battery, energy, or launcher-visible latency improvement. The 350 ms window is a policy choice; the 500 ms spacing workload showed three candidate batches for three separated pairs.

## Trace details and limitations

The candidate 40-request trace contained 40 complete reason markers, one batch, and one target span each for Clock, Bus, Polaroid, Capsule, Music, Now, and Weather. The batch span was 87.95 ms in that single captured run. It is a trace observation, not a generalized performance result. The Bus render slice was incomplete, so no rendering-duration comparison uses it. The Polaroid fixture was synthetic; personal media was not accessed.

The predecessor `WidgetRefresh.all` synchronous slices were incomplete in 1/2, 5/10, and 20/40 events. Those durations are excluded. Complete Bus and Polaroid operation markers are used for operation counts only. All traces reported `power_rail_empty_packet=1`; no power-rail or app-specific energy result is available. Scheduler records were incomplete in some traces, so full-window CPU totals are not treated as operation-scoped CPU. Glance `updateAll()` spans represent the API call boundary and do not prove completed composition or visible launcher updates.

## Lifecycle and source audit

`WallpaperDayPartTickReceiver` and the boot receiver use `goAsync()` and await the actor batch through the wallpaper engine. The next day-part alarm is scheduled before waiting on the refresh. A timeout is logged and the receiver finishes; Android process lifetime beyond the bounded receiver execution remains a limitation.

`NimbuleApp` performs non-forced wallpaper reconciliation on process start. The existing initialization request for Polaroid and Music remains and may run when another component starts the process; its real-world frequency is not established. `ClockTicker.schedule()` and `cancel()` are now serialized, preventing their scheduling updates from racing each other.

Actual alarm delivery, wallpaper callback behavior, screen-wake behavior, and unplugged battery use were not exercised. No energy savings are claimed. M1 screen-wake and battery measurements remain open.

## Verification

- `:app:testDebugUnitTest`: 116 tests passed, 0 failures.
- `:app:assembleDebug` and `:app:assembleM0Bench`: passed for the candidate with paired burst and spacing controls.
- `:app:lintM0Bench`: passed with 54 warnings and 0 errors. The warnings remain for focused follow-up; no blanket suppressions were added.
- `git diff --check`: passed.
- Device in-place M0Bench replacement retained 11 benchmark widget instances and 5 daily widgets after each install. Daily `app.nimbule.debug` was not installed, cleared, or removed.

## Evidence retention

The APKs, predecessor M0Bench-only harness patch, run manifest, and Perfetto traces are retained locally under ignored path `captures/m2/refresh-comparison/`. Do not commit APKs, raw traces, or device dumps. A redacted manifest records reproducible hashes and counts.

- Predecessor production source: `b631569cb423b8892bdd63c660aa2cafa09aaf84`
- Candidate source: `m2/refresh-coordination` closure changes based on `5135b85`
- Predecessor instrumented APK SHA-256: `F7186FAA6A9115CB73A7118F8EADE7E7D38DBAAF74E63685EDA1D416F12BC394`
- Candidate M0Bench APK SHA-256: `51DFF3BE33D5C6327C04E294752B5A4BBE9552874C159B92CCE5229FCD166D79`
- Final verified candidate APK after source cleanup SHA-256: `398C1DD365BBD7C79E899AAA6A05A66EEC7C07B3F5F898635348BBF183CA5F3C`; pulled installed APK matched this hash after the final in-place M0Bench update.
- Signing certificate SHA-256: `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`
- Traces: `b631569-2requests`, `b631569-10requests`, `b631569-40pairs`, `b631569-6requests-500ms`, and matching `5135b85` captures; hashes and sizes are in the local ignored run manifest.

M2.2 acceptance covers actor behavior, deterministic coalescing, separated requests, target-failure isolation, bounded receiver waiting, and matched dispatch counts. Real wallpaper delivery and battery tests are accepted limitations for this phase and remain on the M1 follow-up list.
