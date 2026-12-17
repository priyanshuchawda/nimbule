# Live PMPML bus tracking investigation and fix

Date: 2026-12-17
Repository baseline: `098f0cc791d5155e1b5ee7955daab182b05e7f3b`

## Findings

The map previously requested Reclaim's legacy raw endpoints under `maps.reclaim.city/pmpml/rt/`. On 2026-12-17, direct read-only checks returned HTTP 404 for `status.json`, `vehicle_positions.json`, `trip_updates.json`, and `live/now.json`. The documented Reclaim transit API still listed Pune with live buses, but its response said `feed_age_s=235392`; all six returned Route 165 fixes were about 235,456–235,588 seconds old. The API's city-level `live_buses=true` flag therefore did not mean the specific positions were currently fresh.

The Chartr PMPML fleet endpoint returned HTTP 200 and records containing route ID, latitude, longitude, vehicle ID, orientation, `near_depot`, route description, and a numeric Unix-seconds `timestamp`. One snapshot checked at 2026-12-17 08:27 UTC contained 10 assigned vehicles on Routes 165/133A. Their per-route fix ages were:

| Route | Snapshot count | Newest fix age | Oldest fix age |
| --- | ---: | ---: | ---: |
| 165 | 5 | 53 s | 369 s |
| 133A | 5 | 47 s | 151 s |

These are point-in-time observations, not an availability or freshness guarantee. The endpoint is the live feed exposed by Chartr's PMPML tracking site; its JSON schema may change. The app maps route IDs through the existing Chartr route catalogue and retains the fix timestamp per vehicle.

## Confirmed UI bug

`PmpmlBusMapActivity` previously set the displayed `updatedAt` to the time Nimbule completed its HTTP request. If a later refresh failed, it kept the previous bus list and successful-fetch timestamp, then described the data as “Live positions · updated 0s ago.” That described the app's fetch time, not the buses' GPS-fix time. The data model distinguishes actual GPS (`isEstimated=false`) from offline timetable estimates (`isEstimated=true`), but the summary label hid that freshness distinction.

## Changes

- Switched live position loading to the current Chartr PMPML fleet snapshot endpoint after verifying its live response shape.
- Parse only route IDs selected by the existing route filter; reject invalid coordinates, absent/invalid fix times, fixes over five minutes in the future, and vehicles marked near a depot.
- Keep each bus's source GPS timestamp. The summary status now uses the newest vehicle fix age, not the response-fetch time.
- Distinguish fresh GPS, stale fixes, refresh failure with last-known positions, no positions in a successful response, and unavailable data. Existing per-marker and selected-bus stale indicators continue using their GPS fix times.
- Added a tappable refresh control; it is disabled while a refresh is active.
- Preserve the last successful positions after a refresh failure, while showing an explicit failure message so they cannot be mistaken for newly received positions.
- Preserve the scheduled trip ID on offline estimates and show the remaining stops for that exact matched offline journey, with a clear timetable-estimate label.
- No timetable assets, service times, timing offsets, or bus/metro schedule accuracy were inspected or changed.

## Regression coverage and validation

Added tests for selected-route mapping, stable vehicle identity inputs, depot filtering, malformed coordinates/timestamps, future timestamps, GPS-age classification, failed refresh with cached locations, and offline trip identity preservation.

The local debug unit suite passed **226 tests** on 2026-12-17. `:app:lintDebug` passed with 75 warnings and no errors; `:app:assembleDebug` passed. The physical Redmi was not attached to ADB during final validation, so the new Chartr hostname, rendered refresh control, live map update, and HyperOS behavior still need on-device verification. No APK was installed during this run.

## Reproduction and source checks

Use Node.js 22+ to make a one-shot read-only snapshot check without repeatedly polling the fleet:

```js
const response = await fetch("https://pmpml-live-web.chartr.in/api/buses");
console.log(response.status);
const { data } = await response.json();
// Filter route_id locally to IDs from the route catalogue, then compare each
// numeric timestamp with Date.now() / 1000. Do not treat fetch time as fix time.
```

Sources:

- [Chartr PMPML live tracking page](https://pmpml-live-web.chartr.in/)
- [Chartr Apli PMPML app listing](https://play.google.com/store/apps/details?id=in.chartr.pmpml)
- [Reclaim City transit API documentation](https://api.reclaim.city/docs/)
- [Reclaim India GTFS feed catalogue and live-feed documentation](https://github.com/reclaimchennai/India_GTFS)

## Remaining validation

The app must be installed and exercised on the Redmi when it is available over ADB. Confirm live tracking returns markers, fix ages advance from each record's timestamp, the refresh button starts a request, and a failure shows a stale/last-known label rather than “updated 0s ago.” No bus or metro timetable timing checks are part of this work.
