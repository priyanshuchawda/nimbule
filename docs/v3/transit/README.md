# Nimbule V3 transit optimization

## Current phase

T1–T8 implementation is complete in this branch. The work targets existing Pune Bus and Metro functionality and keeps the current Kotlin/Compose architecture. Music and clock widget code was left untouched.

| Milestone | Result |
|---|---|
| T1 Lifecycle and refresh | Lifecycle-bound work, 5/15 s offline cadence, 30/60 s live cadence, idle waits, retry backoff, cancellation and stale-response protection |
| T2 Offline bus engine | Prepared route/trip indexes, active-trip interval search, binary searches, route-path cache validation |
| T3 Offline Metro engine | Prepared calendar/journey indexes, active scheduled-trip search, bounded arithmetic expansion for frequency services, resolver work off the main thread |
| T4 Live route data | Bounded weighted LRU for route details and same-route request coalescing |
| T5 Schedule matching | One-pass best/second-best matching with stable tie behavior |
| T6/T7 Map interaction | Pointer gesture detectors survive vehicle and camera state updates |
| T8 Bus widgets | Shared model computation and unchanged RemoteViews publication suppression |
| T9 Verification | Unit tests, lint, debug APK assembly, diff check; physical-device measurements remain for user verification |

## Final verification

Executed from the repository root with strict dependency verification:

```powershell
.\gradlew.bat --no-daemon --dependency-verification=strict :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

- **183 unit tests passed.**
- **Lint passed:** 0 errors and 58 warnings.
- **Debug APK assembled successfully.**
- `git diff --check` passed before the final documentation-only addition.

No physical-device performance benchmark was run. Algorithmic work reductions and cache ceilings documented by each milestone are not measured CPU, battery, frame-time, or heap improvements. The user will perform the app/device check.

## Milestone notes

- [T1 — lifecycle and adaptive refresh](T1_LIFECYCLE_ADAPTIVE_REFRESH.md)
- [T2 — offline bus engine](T2_OFFLINE_BUS_ENGINE.md)
- [T3 — offline Metro engine](T3_OFFLINE_METRO_ENGINE.md)
- [T4 — live route data cache](T4_LIVE_BUS_DATA_CACHE.md)
- [T5 — schedule match selection](T5_SCHEDULE_MATCH_SELECTION.md)
- [T6/T7 — map interaction invalidation](T6_T7_MAP_INTERACTION_INVALIDATION.md)
- [T8 — bus widget publication](T8_BUS_WIDGET_PUBLICATION.md)
