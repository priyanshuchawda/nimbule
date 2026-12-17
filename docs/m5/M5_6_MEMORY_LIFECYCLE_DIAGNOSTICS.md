# M5.6 — Memory, Lifecycle and Diagnostics

## Scope and result

This milestone adds a background memory-trim path for rebuildable caches, prevents stale in-flight music-art decodes from repopulating a cleared bitmap cache, and makes selected failure diagnostics content-free. It also fixes actionable Smart Glance layout/accessibility lint findings and removes resources confirmed to be unreferenced.

No timetable data, timing offsets, dependencies, release signing, package identity, or CI configuration were changed. Bus and metro timetable verification was excluded by request.

## Evidence baseline

Device: connected Redmi 13 5G (`1431df87`), Android 16, app package `app.nimbule.debug`, version `0.9.24-debug` (code 56), target SDK 36.

Before installing this build, four idle background samples taken five seconds apart reported PSS of 67,502, 65,318, 65,315, and 65,315 KiB; RSS was 119,732, 116,856, 116,856, and 116,860 KiB. This short stable sample does not establish leak freedom and is not a workload benchmark.

The bounded process-exit history contained two `LOW_MEMORY` exits dated before this milestone's installation (07:44 and 08:02 in device-local diagnostic output). Android defines this reason as the system low-memory killer terminating a process while the system was under memory pressure. It is not evidence by itself of an application leak. The available records do not establish the specific pressure source.

After installation and launch, the process reported about 122–125 MiB PSS, with a different active state and bitmap allocation than the earlier idle sample. These conditions are not matched, so this is not a before/after memory comparison.

## Changes

- `NimbuleApp.onTrimMemory()` drops rebuildable photo, music-art, bus-line and scallop-clock cache entries at `TRIM_MEMORY_BACKGROUND` and higher. The callback uses a threshold comparison as Android recommends; it does not force garbage collection.
- Cache owners report the bytes associated with dropped cache references. This is an accounting estimate, not a guarantee that the memory was immediately returned to the OS; callers or active rendering may still hold references.
- Photo and music-art bitmap caches are invalidated under their cache synchronization. Music-art decodes that began before invalidation are prevented from repopulating the cache after completion. Bitmap references are dropped rather than recycled when another consumer may still own them.
- The clock renderer safely recycles only its internally owned cached face. The bus-line cache evicts its bounded parsed-data cache.
- New debug-only diagnostics record the trim level and estimated cache bytes dropped. Selected photo, widget publication and push failures log only a stable event name and exception class; exception messages, paths, URIs, notification text and other content are omitted.
- Two focused diagnostics tests cover trim threshold handling and ensure synthetic private URI text is excluded from failure output. Existing `MusicArtCacheEpochTest` continues to cover stale decode rejection after cache invalidation.
- Smart Glance lint fixes remove a useless parent layout, correct RTL padding symmetry, use resource strings for labels/content descriptions, and improve the minimum text size. Confirmed unused resources and strings were removed.

## Cache bounds and lifecycle notes

Existing bounds observed in source include a 2 MiB photo thumbnail cache, an 8 MiB bus-line cache, a single music-art bitmap cache with bounded upstream image dimensions, and a single scallop-clock face cache capped at 640 px. M5.6 adds a memory-pressure eviction path; it does not claim to reduce steady-state memory in normal operation.

Android's `ComponentCallbacks2` guidance recommends releasing quickly rebuildable resources at or above `TRIM_MEMORY_BACKGROUND` and comparing against thresholds rather than matching exact values. Android also notes that the runtime may perform GC in response to process-state changes; the app does not call GC explicitly.

## Validation

- `:app:testDebugUnitTest`: **222 passed**, 0 failures/errors/skips.
- `:app:lintDebug`: passed with **75 warnings, 0 errors**, down from 99. The 24 resolved warnings were 16 hardcoded-text, 5 unused-resource, 1 RTL-symmetry, 1 small-text-size and 1 useless-parent finding. Remaining warnings are mostly `UseKtx` style notices; two newer-version notices and dependency/target/API-related findings were left unchanged to avoid unrelated dependency or platform changes.
- `:app:assembleDebug`: passed.
- Debug APK SHA-256: `D60B704B7E18D39558927809C644B6EFF9CC10BFD25153C3D841C5F9861C5C51` (APK size 54,087,086 bytes).
- Installed in place with `adb install -r`; install succeeded. Existing notification-listener authorization remained enabled. Widget provider records remained present in `dumpsys appwidget` (12 matching provider/instance lines; this count is not asserted to equal widget instance count).
- The app was launched; no new Nimbule crash or ANR was observed in the post-install inspection. The device was returned to asleep/screen-off state.
- A synthetic `am send-trim-memory` callback could not be delivered: Android rejected it because the process was considered foreground, including while the launcher was visible. No trim callback log was produced. Physical invocation of the callback and visual Smart Glance verification therefore remain unverified.

## Remaining warnings and limitations

The warning count is not zero. The remaining 75 warnings were not mass-suppressed or fixed speculatively. No matched workload profile, leak trace, long-duration soak or memory-pressure callback was obtained in this milestone. The short idle sample and historical exit records cannot prove or disprove a leak. Full widget visual checks were not possible while the phone was locked/asleep.

## References

- Android `ComponentCallbacks2` memory-trim guidance: <https://developer.android.com/reference/android/content/ComponentCallbacks2>
- Android `ApplicationExitInfo` low-memory reason: <https://developer.android.com/reference/android/app/ApplicationExitInfo>
- Android memory diagnostics: <https://developer.android.com/topic/performance/issues/memory-usage>
