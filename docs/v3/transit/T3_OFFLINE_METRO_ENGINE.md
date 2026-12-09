# V3 Transit T3 — Prepared offline Metro engine

## Scope

T3 optimizes the schedule-based Metro position calculation while preserving the existing lines, schedule data, calendar exceptions, frequency estimates, and map UI behavior.

## Changes

- Prepare calendar, service exception, and journey-by-service indexes once when the resumed Metro map starts. The previous refresh path rebuilt these maps and grouped the 1,584 journey records every time.
- Build a sorted interval index for scheduled journeys, using start times and prefix maximum end times. Each update searches for journeys that can be active at the current service-day time rather than scanning every fixed-trip journey.
- Keep frequency services in a separate small collection and compute the active departure index range arithmetically. The resolver expands only departures whose journey duration overlaps the current time, instead of iterating the full frequency block.
- Run index preparation, position resolution, and idle next-departure lookup on `Dispatchers.Default`.
- Preserve service calendars, date exceptions, previous-day GTFS times, exact/frequency flags, and deterministic output sorting.

For an illustrative twelve-hour frequency block with one-minute headways and a six-minute journey, the prior path considers up to 720 departures for that block per refresh; the new path considers at most seven departures whose journeys can overlap the current time. This is a count derived from the algorithm and fixture, not a device benchmark.

## Files

- `app/src/main/java/app/nimbule/metro/engine/MetroScheduleResolver.kt`
- `app/src/main/java/app/nimbule/ui/MetroMapActivity.kt`
- `app/src/test/java/app/nimbule/metro/MetroScheduleResolverTest.kt`

## Verification

- The complete JVM unit test suite passed after the engine changes.
- Added coverage for prepared calendar/exception behavior and a long frequency interval with a bounded active departure set.
- Existing tests continue covering dwell positions, terminal positions, overnight trips, service-day exclusions, exceptions, and next frequency departures.
- No physical-device benchmark or manual UI test was performed.

## Limits

- The dynamic position index is constructed once per resumed screen session. Returning from the background rebuilds it from the already loaded dataset; this is bounded to the map lifecycle.
- The remaining `positionAt` interpolation checks stops within an already-active journey. Station stop sequences are short, and this was left simple to retain boundary behavior.
- No measured CPU, frame-time, battery, or memory improvement is claimed.
