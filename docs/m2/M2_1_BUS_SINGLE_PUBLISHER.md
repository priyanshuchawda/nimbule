# M2.1 Bus single-publisher implementation

**Branch:** `m2/bus-single-publisher`  
**Base revision:** `c714396b7e61bc031410d7b13b0a7206e4e2fa86`  
**Device:** Redmi 13 5G, Android 16/API 36, HyperOS, MIUI Home  
**Status:** implementation built and installed in the isolated benchmark package; guarded launcher interaction is still pending.

## Baseline freeze

Before source changes, the installed `app.nimbule.m0bench` APK was pulled and retained under the local ignored path `captures/m2/baseline-c714396/`. Its SHA-256 is `148509B75B3CA44388DE4B904692D962FAC01EAC537FD0150542D4642C1DE429`; its signing certificate SHA-256 is `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`. The local manifest also records version 52 (`0.9.20-m0bench`), the baseline commit, 11 benchmark instances, 5 daily instances, and hashes of the six existing synthetic image fixtures. These private artifacts and device captures are not committed.

## Change

The Bus provider component remains `.widgets.BusLineReceiver`, preserving provider identity and existing widget placements. It now extends the platform `AppWidgetProvider` and is the only Bus publisher. Glance composition and `updateAll()` paths were removed for Bus. Provider update, resize, restore, and relevant system time/screen callbacks publish through `BusLineFastPush`; route selection in `Bus165Activity` uses the same publisher. The explicit cycle receiver and list/cycle PendingIntents remain.

Each widget instance's host-reported maximum dimensions are converted to pixels and grouped by size, so differently sized Bus widgets receive appropriately sized bitmaps. The cache is byte-bounded to 8 MiB, keys rendered faces by route, minute, and clamped render dimensions, and can be invalidated during broad theme refreshes. Rendering and RemoteViews publication have separate trace sections.

Unit tests cover dimension grouping, fallback dimensions, widget restore ID mapping, and supported system refresh actions. They do not substitute for launcher, resize, or restore testing on-device.

## Verification

- Full `:app:testDebugUnitTest`: passed, including 5 new `BusWidgetUpdatePlanTest` cases.
- `:app:assembleDebug`: passed.
- `:app:assembleM0Bench`: passed.
- `:app:lintM0Bench`: passed with 0 errors and 53 warnings.
- `git diff --check`: passed; Git reported only line-ending normalization notices.
- The rebuilt M0Bench APK signer matched the frozen artifact. It was installed with `adb install -r` only for `app.nimbule.m0bench`; the daily package was untouched.
- Installed post-change M0Bench APK SHA-256: `71BAC77BC31AFBEC35844DA1E8B3656E5C0121C6AC08CD389C23749CFA646CE8` (same signing certificate as the frozen baseline).
- After installation, `dumpsys appwidget` showed 11 `app.nimbule.m0bench` instances and 5 `app.nimbule.debug` instances.

The guarded 20-tap Bus test did not run. It aborted before the first tap because the notification shade, not MIUI Home, had focus and the exact benchmark `bus_cycle` control was absent from the visible hierarchy. No tap was sent. The phone must be on the benchmark Bus widget page for that test; the guard must remain enabled.

## Results and remaining checks

This is an architectural correctness change, not a claimed performance win. No before/after latency or energy comparison has been made. The previously observed Glance-root transition can no longer be caused by a Bus Glance publisher in this source, but the replacement behavior still needs verification with at least 20 guarded launcher cycles.

Still to verify: genuine route cycling and timetable opening, multiple sizes, host resize callback, provider restoration callback, screen/time refresh, and visible persistence after launcher recreation/process death. M1 screen-wake and unplugged battery tests remain open. The five daily widgets and 11 benchmark instances were preserved during this installation.
