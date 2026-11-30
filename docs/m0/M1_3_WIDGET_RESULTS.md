# M1.3 widget interaction and rendering — partial

**Status:** instrumentation and local validation are in place; the controlled on-device workload matrix is incomplete. This report separates direct renderer timings from launcher interactions and does not infer visible latency from an AppWidgetService call or an ADB input round trip.

## Environment and safety boundary

- Target: isolated `app.nimbule.m0bench`; daily `app.nimbule.debug` package and its five widgets were not reinstalled or removed.
- The benchmark install was updated only after matching the installed package signer to the local benchmark APK signer. The observed counts after installation were 11 M0Bench instances (10 provider types) and five daily debug instances.
- Synthetic Polaroid fixture is persisted only in the isolated benchmark app. When enabled, its render path bypasses MediaStore, so test operations do not read personal photos.
- The launcher tap script requires the exact benchmark widget control resource ID, verifies the launcher is foreground before every tap, and checks the recorded screen coordinate is inside that control's bounds. It records ADB input round-trip time, not receiver or visible-update latency.
- A prior accidental interaction with a daily Polaroid was disclosed at the time. No further taps were made on a non-benchmark control.

## Verified results

### Synthetic Polaroid launcher interactions

Thirty guarded taps on `app.nimbule.m0bench:id/polaroid_shuffle` completed on the MIUI Home page. The script checked launcher focus before each tap, confirmed the exact M0Bench resource ID and point bounds, and aborted if focus changed. It recorded 30 successful ADB input command round trips: median 168.176 ms, nearest-rank p95 193.910 ms, min 119.251 ms, max 200.466 ms. These numbers measure host-to-device `adb shell input tap` command round trip, not app event handling or visible-update latency.

The before/after screenshot shows the synthetic illustration changing its color pattern in the M0Bench Polaroid. The exact widget control remained visible after the run. This confirms a 30-tap sequence was delivered and the final synthetic widget state changed; there are no per-tap screenshots, so it does not establish 30/30 visually distinct updates. Captures are retained only in ignored local `captures/m1/home-widget-taps/20261129-221848-polaroid-shuffle-30/`.

An earlier single-tap smoke is retained in ignored local `captures/m1/home-widget-taps/20261129-215613-polaroid-shuffle-1/`.

### Direct Bus renderer smoke

An earlier 10-iteration diagnostic rendered the Bus Line bitmap directly offscreen at 760 × 250 px. Recorded render durations were 18.570, 13.776, 14.941, 11.596, 15.757, 11.329, 18.577, 14.487, 13.287, and 13.688 ms. These are renderer-only timings, not provider updates, Binder transfer, launcher rendering, or user-visible interaction. They were collected before the current instrumentation changes and should be treated as exploratory.

The earlier diagnostic observed a summed positive native-heap snapshot delta of 13,342,688 bytes. The current 100-render diagnostic reported a summed positive native-heap snapshot delta of 108,547,296 bytes. These are noisy differences between process snapshots, not allocation attribution or memory-retention results.

### Existing provisional Polaroid trace

The local artifact `captures/m1/20261129-m13-widget-traces/polaroid-home-taps-v2.perfetto-trace` contains 30 operation spans. Its prior analyzer output reported median span 10.019 ms, p95 14.803 ms, max 17.003 ms, 30 publish markers, no duplicate/missing operation cookies, 30 query markers, and no thumbnail-decode spans. It predates the current persistent synthetic-fixture behavior and its run did not establish that each displayed result was correct. Treat it as provisional instrumentation evidence only; do not use it as the accepted Polaroid interaction baseline.

An additional trace session was terminated before usable workload completion. An earlier Bus launcher attempt stopped before its first tap because the Bus control was absent from the currently visible page; no Bus taps were sent. The current page did contain the exact isolated Polaroid control, so the later guarded Polaroid run proceeded. No input was sent to an unverified or daily-app widget.

### Direct app-originated benchmark workloads

These are separate from the launcher tap results. The isolated diagnostics Activity was invoked through ADB and did not access personal media.

| Workload | Samples | Median | p95 | Range | Meaning |
|---|---:|---:|---:|---:|---|
| Bus cycle ordered broadcast | 20 | 18.125 ms | 35.975 ms | 15.406–123.898 ms | App-originated explicit ordered broadcast through receiver result callback; not launcher tap or visible latency |
| Synthetic Polaroid shuffle | 30 | 11.286 ms | 17.725 ms | 4.943–17.998 ms | App call through renderer and RemoteViews update request callback; not launcher tap or visible latency |
| Bus renderer, 760 × 250 px | 100 | 9.633 ms | 14.299 ms | 8.996–24.503 ms | Offscreen Canvas/bitmap renderer only; not provider update or launcher display |
| All installed widget providers, one sequential pass | 20 passes | 127.007 ms | 182.580 ms | 75.195–625.732 ms | Each pass directly updates clock, bus, synthetic Polaroid and seven Glance provider types; Music Rich has two instances. Not a launcher interaction |

For the 20 direct Bus cycles, a 20-second Perfetto trace contained 20 spans each for `BusLineCycleReceiver.onReceive`, `BusLineFastPush.show`, `BusLineRenderer.render`, `BusLineCache.miss`, and `WidgetSurfaceFactory.glassCard`. Inclusive span medians / p95s were 11.851 / 28.028 ms, 11.693 / 27.839 ms, 8.139 / 23.217 ms, 10.894 / 25.291 ms, and 4.518 / 12.594 ms respectively. Nested spans overlap and must not be summed. These are elapsed span durations, not on-CPU time. The trace had one `power_rail_empty_packet` health issue and provides no energy value. Its local SHA-256 is `926BE4D34FA52B4E034747FDF67161DFA87B640031211F9C4C1A1FFB883481AF`.

The corrected 30-operation direct Polaroid trace did not contain any `NimbuleM1.Polaroid.*` spans (0 observed of 30 expected), despite the direct callback result containing 30 samples. The Trace Processor health report again contained `power_rail_empty_packet`. Do not derive operation-level CPU or rendering spans from it. Trace SHA-256: `84C010194FEE7377674EF9479381FF100713F5FE5BB21EC0E7EAD976231681A1`.

A separate 50-second trace captured 20 sequential all-provider update passes. It contained 20 complete `NimbuleM1.Polaroid.operation` spans and 20 corresponding `remoteViewsPublish` markers; the analyzer found no missing, duplicate, or incomplete Polaroid operation cookies. Polaroid operation duration median/p95 was 17.929/47.337 ms; queue wait 0.296/1.310 ms; renderer 2.651/13.597 ms; and RemoteViews publish call 1.111/4.778 ms. The trace also contained 20 Bus render and cache-miss markers plus 20 markers for each Glance provider update. Durations are elapsed spans, not CPU time; nested spans overlap. Trace Processor reported one out-of-order event sorting warning and one empty power-rail packet. Treat tails as provisional and do not infer energy. Trace SHA-256: `A89DA18712BDC8AEB6EAA094728926F6883567B859DCF8655C14B5A0D0F07889`.

In that same trace, all 20 `NimbuleM1.BusLineFastPush.show` slices had duration `-1` (begin without a matched end), even though child Bus render/cache markers were present. This span is invalid and excluded from timing conclusions. The direct ordered-broadcast trace from the separate 20-cycle test did contain complete FastPush spans. The all-provider trace also showed 30 `WidgetSurfaceFactory.glassCard` spans for the 20 passes, so that operation is not necessarily one-to-one with Bus updates.

## Instrumentation and validation

Benchmark-only Trace sections/async spans now cover widget rendering and publication, Polaroid event/query/decode/render/publish, bus rendering/cache, broad refresh entry points, music normal and optimistic publishing, wallpaper events, and clock/music receivers. Synthetic music updates are limited to the isolated M0Bench package and do not read MediaSession, album art, or Bluetooth state. The diagnostics activity reports structured `M1_RESULT` JSON to logcat.

Validation completed locally:

- `python -m unittest discover -s scripts -p 'test_m1_trace_report.py' -v`: 5 passed.
- `scripts/test-m1-home-widget-guard.ps1`: 5 passed.
- `:app:assembleM0Bench`, `:macrobenchmark:assembleM0Bench`, `:app:testDebugUnitTest`, `:app:lint`: build successful; lint completed without errors.
- `git diff --check`: passed (Git reports only line-ending normalization notices).
- Rebuilt benchmark APK: 12,279,159 bytes; SHA-256 `522D6FA576E832538F06D920C4C00C876AB97DBF15ECC081FEF8CC54EFA3DF16`; pulled installed APK bytes matched exactly.

The current rebuilt APK was installed only to `app.nimbule.m0bench` using `adb install -r` after confirming the installed and rebuilt certificate SHA-256 both equaled `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`. A read-only pull of the installed APK matched the local build byte-for-byte. The daily `app.nimbule.debug` application was not reinstalled. The post-install host count remained 11 M0Bench plus five daily debug widget instances. APK size was 12,279,159 bytes; SHA-256 `522D6FA576E832538F06D920C4C00C876AB97DBF15ECC081FEF8CC54EFA3DF16`.

The 100-render memory checkpoints reported PSS 73,102 KiB at iteration 10, 89,290 KiB at 25, 77,873 KiB at 50, 83,943 KiB at 100, and 60,219 KiB after explicit GC. In a later separate snapshot, with M0Bench still resident after the workload, `dumpsys meminfo` reported 39,122 KiB PSS, 153,660 KiB RSS and 400 KiB swap PSS. MIUI Home in the same snapshot reported 275,418 KiB PSS, 227,452 KiB RSS and 129,548 KiB swap PSS. These are individual uncontrolled process snapshots, not Nimbule-attributable launcher memory, and their variation is not evidence of growth or improvement. The phone was awake and USB-powered during the captures; they are not a battery test.

## M1.3/M1.4 outstanding

Not yet measured with controlled, accepted evidence:

- 20 Bus Line launcher interactions (the control was absent from the currently visible page).
- Per-interaction visible result validation for all 30 Polaroid taps; only final state was captured.
- 30 eligible screen wake/unlock cycles.
- 20 controlled music metadata events and duplicate Music Rich simultaneous-update behavior.
- 20 distinct update iterations per provider type (the all-provider workload performs 20 sequential passes covering all provider types, but not isolated per-provider experiments) and cross-provider refresh-cascade counts.
- Receiver-to-visible-update latency distributions (current timings stop before launcher-visible confirmation).
- Workload-scoped CPU/scheduler/Binder/GC analysis for Polaroid; its direct trace missed the expected custom spans.
- App and launcher PSS/heap/graphics characterization across absent, foreground, repeated-update and idle states.
- 10/25/50/100 actual widget update memory checkpoints and cooldown retention.
- Controlled unplugged background and battery trials (M1.5).

The 100-render Bus memory diagnostic performs renderer-only bitmap allocation and recycling; it is useful as a harness smoke test but cannot substitute for actual widget-update retention, process-absent comparison, or a controlled cooldown protocol.

## 2026-11-30 harness follow-up (source verified; device run pending)

After commit `09d1c55`, the local harness was tightened before collecting another device sample:

- The launcher interaction runner now rechecks launcher focus and the exact `app.nimbule.m0bench` control before every tap, derives the tap center from the current accessibility bounds, checks the target again after the tap, and captures per-interaction before/after screenshots. It records hierarchy-validation time separately from the ADB input round trip. Screenshot hashes are retained as evidence of screen change only; they do not certify expected widget content or visible-update latency.
- Polaroid operation, publication and terminal-outcome trace slices share a cookie. The analyzer uses that cookie for one-to-one publication correlation and rejects missing/duplicate outcomes, duplicate publications and unmatched markers. Its tests include overlapping operations.
- Polaroid now reports terminal outcomes for successful publication, coalescing, superseding, rejection, absent widgets, empty gallery, query/decode/render/publication failures. Receiver completion remains exactly once regardless of outcome.
- Bus fast publication uses an asynchronous trace slice, avoiding a synchronous same-thread slice around a potentially cross-thread caller.
- M0Bench has direct isolated-provider update and actual Bus widget-publication memory workloads. Those actions have not yet been run on the phone.

Local checks on 2026-11-30: 10 Python analyzer tests and 7 PowerShell launcher-guard checks passed; the tap script parsed successfully; `:app:assembleM0Bench :app:testDebugUnitTest --offline --no-configuration-cache` and `:app:lint --offline --no-configuration-cache` passed. Lint reported 0 errors and 50 warnings. The updated M0Bench APK was installed in place only after its signing certificate matched the installed package. The installed APK SHA-256 is `AE55FE8CF8382828951B8D8854E732EBFA5B7491DD232E38D0602EB8D6C42FC7` and matches the local artifact. The five daily debug widgets and all 11 M0Bench widgets remained registered; the daily debug APK SHA-256 remained `8EE5335FABBB9A53FE64E1040E75802EB48DFAA9C89D2DA9A64CBD06EEFCFCFD`.

### Direct provider update run

On the connected Redmi (Android API 36, build `BP2A.250605.031.A3`), the updated M0Bench activity completed 20 sequential direct update iterations for each of the ten widget provider types. Polaroid used the isolated synthetic fixture. The `music-rich` provider update targets both installed M0Bench instances. The phone was USB-powered at 62% battery and reported 35.0 °C battery temperature; this was a widget-operation timing run, not a battery trial. The previous foreground conversation app was restored after each temporary no-history benchmark activity.

| Provider | Iterations | Median | P95 | Maximum |
|---|---:|---:|---:|---:|
| Bus | 20 | 25.64 ms | 82.68 ms | 102.63 ms |
| Clock | 20 | 9.88 ms | 72.59 ms | 75.63 ms |
| Polaroid, synthetic | 20 | 22.59 ms | 56.98 ms | 63.33 ms |
| Capsule | 20 | 5.65 ms | 21.97 ms | 168.01 ms |
| Music Card | 20 | 2.71 ms | 9.92 ms | 10.88 ms |
| Music Hero | 20 | 8.17 ms | 16.62 ms | 19.37 ms |
| Music Poster | 20 | 3.17 ms | 10.54 ms | 11.43 ms |
| Music Rich, two instances | 20 | 9.49 ms | 31.45 ms | 43.07 ms |
| Now | 20 | 9.99 ms | 13.99 ms | 15.84 ms |
| Weather | 20 | 4.35 ms | 18.79 ms | 156.51 ms |

These measurements time app-side provider update calls through their return/completion boundary (including Glance `updateAll` completion or Polaroid's terminal outcome callback). They are **not** launcher-visible refresh latency, operation-scoped CPU time, or energy. The high maxima for Capsule and Weather are retained, not discarded; their cause is not established. No launcher taps were sent because MIUI Home was not foreground. No screenshot-based correctness check, photo decode workload, memory-retention run or trace was part of this batch. Raw per-iteration JSON and the run manifest are retained locally under ignored `captures/m1/device-provider-runs/20261130-131227/` and are not committed.

M1.3/M1.4 remain open, as do real image decode, launcher-visible correctness/latency, wake/process-state tests, memory cooldown/retention and all M1.5 battery trials.

## Next safe execution step

When the phone is left on the MIUI launcher with the benchmark widget visible, first run a read-only focus and hierarchy preflight. Then execute the guarded Bus and synthetic Polaroid workloads one at a time, checking screenshots and provider counts before/after. Keep the daily app untouched, and stop immediately if the launcher loses focus or the expected benchmark resource ID is absent. Keep raw traces/screenshots in ignored `captures/m1/`; commit only redacted summaries.
