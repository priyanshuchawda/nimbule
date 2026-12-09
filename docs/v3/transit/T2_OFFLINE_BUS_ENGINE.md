# V3 Transit T2 — Prepared offline bus engine

## Scope

T2 optimizes offline estimates for the existing 165 and 133A timetable maps. It does not change timetable contents, route rendering, live tracking, ETA matching, polling cadence, or widgets.

## Changes

- Build the selected route lookup, route-number lookup, cached geometry tracks, and prepared trip index once when the resumed offline screen starts. Rebuild only when the screen resumes or the selected route/data changes.
- Use a start-time-sorted interval index with prefix maximum journey end times. A binary search finds the latest possible start; backward scanning stops once no earlier journey can still be active. This avoids examining every daily trip on each refresh.
- Use binary search for the active stop-time segment and cumulative track-distance segment.
- Keep the previous `resolve()` implementation as a reference path for parity tests.
- Cache geometry by route ID while checking that its source path is the same object; this prevents route reloads with changed geometry from reusing stale track distances.
- Preserve after-midnight service by querying both the current local service date and the prior one.

The additional preparation work is proportional to the selected timetable size and happens at screen setup. Per-refresh work is proportional to active journeys plus logarithmic lookups. This is an algorithmic expectation, not a measured CPU or battery result.

## Files

- `app/src/main/java/app/nimbule/data/PmpmlBusScheduleResolver.kt`
- `app/src/main/java/app/nimbule/data/PmpmlOfflineBusEstimator.kt`
- `app/src/main/java/app/nimbule/ui/PmpmlBusMapActivity.kt`
- `app/src/test/java/app/nimbule/data/PmpmlBusScheduleResolverTest.kt`

## Verification

- `:app:testDebugUnitTest` passed with strict dependency verification.
- Added parity coverage for exact stop boundaries, a trip outside its active interval, overlapping journeys, a prior-day overnight journey, and route geometry replacement.
- No benchmark, APK install, or physical-device validation was performed. The user will check the running application.

## Limits

- The source schedules are validated when loaded. The prepared-index builder also skips malformed trip arrays rather than allowing them into the hot path.
- The geometry cache is small in practice because supported offline bus route IDs are fixed to four variants. If dynamic offline route coverage is added, give this cache an explicit capacity.
- The reference resolver remains in production source for test parity; callers in the map loop use the prepared path.
