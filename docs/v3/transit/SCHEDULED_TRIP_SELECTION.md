# Scheduled departure to trip tracking

## User flow

Tapping a scheduled departure now opens the existing bus or Metro map with the selected origin, destination, departure time, and Asia/Kolkata service date. The maps open with the selected origin highlighted and the details panel expanded. The transit list and its timetable data remain unchanged.

## Bus identity and position policy

The bus map resolves a departure to a bundled offline trip only when route number, normalized boarding stop, and stop time identify exactly one trip. Route 165 and 133A are the only routes with the current stop-by-stop offline estimator and bundled geometry. If the lookup is absent or ambiguous, the map reports that it is showing a timetable departure only. It does not create a vehicle marker.

For a resolved trip, the existing offline estimator supplies a moving marker only while that exact trip is in its scheduled operating window and on the selected service date. The boarding stop is highlighted before departure. An active selected estimated marker is shown as a timetable estimate; details avoid GPS age, physical vehicle ID, and traffic-based ETA claims.

## Metro selection

The Metro map opens focused on and highlights the selected station. When a currently active scheduled or frequency-derived service has the same station departure time, its existing deterministic position key is selected. Frequency-derived train instances remain estimates; no physical train identity is asserted. For a future service, the station and selected timetable departure are shown without fabricating a train marker.

## Boundaries

- No new service, worker, permission, network request, or timetable parser was added.
- Departures from routes without bundled stop-by-stop bus schedules remain timetable-only.
- Metro's current departure list is derived from the local Aqua Line timetable; the selected screen does not claim live data.
- Day selection treats a departure less than two hours in the past as potentially still active; older daily timetable entries point to the next service day. Bus trip IDs and exact stop times remain the deciding evidence for whether a position is drawn.

## Verification

`ScheduledBusTripMatcherTest` covers exact trip lookup, unknown stop/time, and route mismatch. The full debug unit-test suite, Android lint, and debug APK assembly are run for this milestone. Physical visual verification of tapping a departure is limited by the device shell's inability to start the app's non-exported timetable activity directly; use the in-app departure screen for the final touch-flow check.
