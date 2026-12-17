# M5.4 — Transit Software Reliability and Application Efficiency

## Scope

This milestone addressed transit software behavior only. Per the user's explicit scope, it did not audit schedule accuracy, compare estimated departures or arrivals with reality, or change timetable assets or offsets. Existing transit data is unchanged.

## Findings and changes

### Stable bus marker identity

`PmpmlLiveDataSource` previously fell back to a key containing the fix timestamp and entity index when the realtime feed's entity ID was absent. That made a vehicle appear to be a new marker on subsequent snapshots even when its vehicle or trip identifier was stable. `PmpmlVehicleIdentity` now prefers feed entity ID, then vehicle ID, then trip ID, and uses an explicitly snapshot-scoped key only when the feed provides none. Duplicate candidates are collapsed by the resolved key.

This stabilizes selection across refreshes whenever the source exposes a stable identifier. If it exposes no usable identity, continuity cannot be guaranteed; the fallback deliberately does not claim stability.

### Metro departure direction selection

The departure deep link matched station, service date and departure seconds but did not use the requested destination. When journeys in opposite directions shared the first three fields, it could pick whichever position appeared first. `MetroDepartureSelectionMatcher` now additionally matches the destination terminal and only selects a unique candidate. If destination is absent or candidates remain ambiguous, it declines to guess.

### Map state and user interaction

Bus selection, metro selection/filter, details expansion and zoom now use saveable Compose state. Departure auto-selection is applied once; manual route/filter or marker interaction prevents a later data refresh from reapplying the deep link over the user's choice. Pan offsets remain transient and are not restored.

The code review found that map data loading and visible-screen refreshes already use background dispatchers/lifecycle-aware collection, with cached/prepared data paths. No profiling evidence showed a bottleneck that justified changing refresh rates, caches or drawing. No speculative performance changes or dependencies were added.

## Tests and build

New focused tests cover stable/fallback vehicle keys and metro direction disambiguation/ambiguous selection. They are kept in `MetroDepartureSelectionMatcherTest`, separate from the existing schedule resolver tests.

- Focused M5.4 tests: passed.
- Full existing debug unit suite: **220 passed, 0 failures, 0 errors**.
- `:app:lintDebug`: passed; existing warnings remain, no errors.
- `:app:assembleDebug`: passed.
- `git diff --check`: passed.

The full project suite contains pre-existing schedule-related unit tests. The milestone added no timetable accuracy tests and did not compare schedules with real arrivals. During the initial focused-test run, the two new metro-selection tests were temporarily colocated with the resolver tests, so that invocation also executed that existing test class; the new tests were moved to a dedicated class before final validation. No timetable data was modified.

## Physical device

Tested the existing `app.nimbule.debug` installation on the connected Redmi (`1431df87`, model 2406ERN9CI). Updated in place with the debug APK; no uninstall, data clear, permission change or settings change was made.

Observed on-device:

- Transit departures screen opened.
- Metro map opened from a Metro row; the map rendered and the Purple filter changed the visible route set. The All filter restored the full view.
- Bus map opened from a Bus row with the selected-trip details panel visible.
- Existing home widgets remained present.
- Recent retained application-exit records showed package-update and older system low-memory exits; no Java-crash or ANR reason appeared in the records inspected. This is limited to Android's retained exit history, not proof that no crash occurred.

These were UI/navigation checks only. Departure times visible on screen were not evaluated. A full rotation/process-death restoration test, continuous gesture profiling and real live-feed identity check were not performed.

## Performance, lifecycle and limitations

No benchmark or profiler run was justified by the source review. Therefore no quantitative CPU, frame-time, memory, request-count or battery improvement is claimed. Live network identity behavior depends on what identifiers the upstream feed actually supplies. A stable marker key cannot be derived reliably when entity, vehicle and trip IDs are all missing. Map pan is currently transient across activity recreation.

## Validation explicitly excluded

- No bus or metro timetable accuracy audit.
- No real-world departure/arrival timing comparison.
- No schedule-offset or timetable asset edits.
- No replacement schedule research.
- No evaluation of estimated arrivals against vehicles.

## Delivery

Debug APK SHA-256: `E462F9D5EBA6776970C465003C6E322DBF37B552A9DE692117285B753F4E7B1D`.

The code and report were committed and pushed to `main`; see the final delivery commit in the handoff.
