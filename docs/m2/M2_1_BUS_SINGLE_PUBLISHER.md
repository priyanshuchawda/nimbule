# M2.1 Bus single-publisher implementation

**Branch:** `m2/bus-single-publisher`  
**Base revision:** `c714396b7e61bc031410d7b13b0a7206e4e2fa86`  
**Device:** Redmi 13 5G, Android 16/API 36, HyperOS, MIUI Home  
**Status:** implementation and review fixes built for the isolated benchmark package; guarded Bus cycle acceptance passed 20/20 on-device. Other lifecycle and resize checks remain open.

## Baseline freeze

Before source changes, the installed `app.nimbule.m0bench` APK was pulled and retained under the local ignored path `captures/m2/baseline-c714396/`. Its SHA-256 is `148509B75B3CA44388DE4B904692D962FAC01EAC537FD0150542D4642C1DE429`; its signing certificate SHA-256 is `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`. The local manifest also records version 52 (`0.9.20-m0bench`), the baseline commit, 11 benchmark instances, 5 daily instances, and hashes of the six existing synthetic image fixtures. These private artifacts and device captures are not committed.

## Change

The Bus provider component remains `.widgets.BusLineReceiver`, preserving provider identity and existing widget placements. It now extends the platform `AppWidgetProvider` and is the only Bus publisher. Glance composition and `updateAll()` paths were removed for Bus. Provider update, resize, restore, and relevant system time/screen callbacks publish through `BusLineFastPush`; route selection in `Bus165Activity` uses the same publisher. The explicit cycle receiver and list/cycle PendingIntents remain.

Each widget instance's host-reported maximum dimensions are converted to pixels and grouped by size, so differently sized Bus widgets receive appropriately sized bitmaps. The arrow hit box is transformed independently on X and Y to follow the bitmap's `fitXY` scaling; using an unscaled square could place its accessibility center outside the visible arrow. The cache is byte-bounded to 8 MiB, keys rendered faces by route, a single captured timetable minute, and clamped render dimensions, and can be invalidated during broad theme refreshes. Rendering and RemoteViews publication have separate trace sections. All Bus publication calls serialize and read the latest stored stop inside the publication lock, preventing a delayed caller from publishing a stale route after a newer update.

The provider no longer lists `ACTION_SCREEN_ON` in its manifest filter. Android requires this action to be received by a dynamically registered receiver. `NimbuleApp` attaches `ClockTicker` at process start; its dynamic screen watcher republishes Bus when a Bus instance exists. This remains subject to ordinary process lifecycle limits. On restore, the provider now marks `OPTION_APPWIDGET_RESTORE_COMPLETED` for replacement IDs and relies on `AppWidgetProvider`'s immediately following `onUpdate` to publish once. The cycle action has an accessibility description; the timetable action now includes the selected stop so automated and assistive technology can identify the actual route state.

The provider still uses `OPTION_APPWIDGET_MAX_WIDTH` and `OPTION_APPWIDGET_MAX_HEIGHT` as its size input. The installed benchmark variant includes `M0BenchWidgetOptionsActivity` for inspecting the host's `OPTION_APPWIDGET_SIZES`; the current Home host's exact size list has not yet been captured. Do not treat the dimensions in this implementation as verified exact-size options until that capture is reviewed.

Unit tests cover dimension grouping, fallback dimensions, widget restore ID mapping, and supported system refresh actions. They do not substitute for launcher, resize, or restore testing on-device.

## Verification

- Full `:app:testDebugUnitTest`: passed, 94 tests total, including 6 `BusWidgetUpdatePlanTest` cases.
- `:app:assembleDebug`: passed.
- `:app:assembleM0Bench`: passed.
- `:app:lintM0Bench`: passed with 0 errors and 53 warnings before the final accessibility-label-only edit; rerun is part of final verification.
- `git diff --check`: passed; Git reported only line-ending normalization notices.
- The rebuilt M0Bench APK signer matched the frozen artifact. It was installed with `adb install -r` only for `app.nimbule.m0bench`; the daily package was untouched.
- Initial M2.1 M0Bench APK installed for the first interaction attempt SHA-256: `71BAC77BC31AFBEC35844DA1E8B3656E5C0121C6AC08CD389C23749CFA646CE8`.
- Latest review-fix M0Bench APK SHA-256: `DE4E9F9C75484BB145A62C63D1CA8BB6D4CEC215D0B283695507237DDF8DB748`; `apksigner` confirms it has the same signing certificate as the frozen baseline. This APK was installed in place only for `app.nimbule.m0bench`.
- After installation, `dumpsys appwidget` showed 11 `app.nimbule.m0bench` instances and 5 `app.nimbule.debug` instances.

The first guarded 20-tap run was not accepted: full-screen image differences could not verify route progression, and some screenshots appeared unchanged. To make the result unambiguous, the widget now exposes its current stop in the timetable action's accessibility description, and the guarded runner reads that state before and after each verified tap. A follow-up run on the isolated benchmark widget completed **20/20 expected transitions** (`Home → Ramwadi → Ma.Na.Pa → Home`) with the target still visible after every tap. This verifies the native cycle control and selected route state on MIUI Home. The raw screenshots and hierarchy captures remain local and ignored; the redacted per-interaction CSV is retained for local evidence only.

## Results and remaining checks

This is an architectural correctness change, not a claimed performance win. No before/after latency or energy comparison has been made. The previously observed Glance-root transition can no longer be caused by a Bus Glance publisher in this source, but the replacement behavior still needs verification with at least 20 guarded launcher cycles.

Still to verify: timetable opening, host-reported size lists and multiple-size rendering, host resize callback, provider restoration callback, screen/time refresh, and visible persistence after launcher recreation/process death. M1 screen-wake and unplugged battery tests remain open. The five daily widgets and 11 benchmark instances were preserved during in-place benchmark updates.

## Official platform references

- [`AppWidgetProvider.onRestored`](https://developer.android.com/reference/android/appwidget/AppWidgetProvider#onRestored(android.content.Context,int%5B%5D,int%5B%5D)): restoration is followed immediately by `onUpdate`; providers should set restore completion.
- [`Intent.ACTION_SCREEN_ON`](https://developer.android.com/reference/android/content/Intent#ACTION_SCREEN_ON): manifest-declared receivers cannot receive this broadcast; use `Context.registerReceiver`.
- [Responsive and exact widget layouts](https://developer.android.com/develop/ui/views/appwidgets/layouts): Android 12+ hosts can provide `OPTION_APPWIDGET_SIZES` with available sizes.
