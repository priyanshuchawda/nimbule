# M5.4.2 — Selected Bus Tracking in HyperOS Super Island

## Purpose

This addendum documents the user-facing flow for following a bus selected directly from the bus map. It supports both the live GPS layer and the existing offline timetable estimate layer. It does not change, audit, or verify timetable times or assets.

## How to use it

1. Open the bus map and choose **Live GPS** or **Offline**.
2. Tap the bus marker you want to follow. The selected marker is highlighted and its detail panel opens.
3. In that selected-bus panel, tap **Follow this live bus in Super Island** or **Follow this offline trip in Super Island**.
4. Keep the ongoing notification enabled. If HyperOS supports Focus Notifications and Nimbule is allowed to show them, the system can render the compact/expanded Island presentation.
5. Return to the home screen or another app. Tracking continues in the foreground service. Use the notification's **Stop tracking** action to end it.

The selected bus is the one represented by the highlighted marker; opening the map alone does not start tracking. In offline mode the selected identity is a scheduled trip instance, not a physical vehicle. In live mode it is a specific feed vehicle with a stable vehicle ID.

### Choose a bus and destination stop

The map supports the requested stop-first workflow:

1. Tap a route stop on the map. The chosen stop is highlighted and the sheet shows the target.
2. Tap the moving bus marker. Its detail panel identifies the selected vehicle.
3. Tap **Follow Route [number] to [stop]**.

You can also select the bus first and then tap a stop. If no destination is selected, the action follows the bus toward its next stop. Bus markers receive a hit area slightly larger than their drawn pill; stops use a 44 dp radius. A tap inside a bus marker takes priority over a nearby stop. Direction-specific route variants are checked against the selected route's actual stop list (and a matched trip), rather than requiring identical route IDs. For a high-confidence live trip match, a stop already passed is rejected rather than given a misleading ETA.

### Arrival estimate for the selected stop

- **Live:** the selected bus is matched to a plausible local schedule. The observed position and its fix time determine a schedule offset, which is applied to the later stop arrivals. The Island shows an arrival estimate only for a fresh fix and a high-confidence trip match. Otherwise it says it is following toward the selected stop and shows GPS freshness without inventing a time.
- **Offline:** the existing exact trip identity and timetable interpolation provide the selected stop's scheduled estimate. The notification labels it as an offline schedule estimate; road traffic delays are not represented.
- **Unsupported or ambiguous match:** the selected vehicle can still be followed live when its stable feed ID is available, but a time is withheld. Offline tracking requires the selected exact trip already present in the existing estimator.

Target stop name is persisted with the service session so updates continue to describe the same destination after the map closes or the process is recreated.

## Implementation

- Stops use a 44 dp hit radius; bus markers use an expanded hit area around the visible pill. Selecting a marker opens that vehicle's details and follow action.
- Switching between live GPS and offline estimates immediately clears the prior source snapshot and vehicle selection. Old offline estimates therefore cannot appear under the live label while GPS loads, and old GPS points cannot be mistaken for offline estimates.
- The selected, in-service timetable state no longer repeats an explanatory paragraph; the tracking-source and stop details remain visible. Upcoming, expired and unmatched departures still retain actionable status text.
- Live tracking persists route ID, route number and feed vehicle ID. Refresh requests are scoped to that route and subsequent snapshots are matched to the exact vehicle, so the service does not silently switch to another bus on the same route.
- Offline tracking persists route ID, route number, trip ID and the estimator's exact `entityKey` (including service date). The service reuses the current bundled route and schedule data through `PmpmlOfflineBusEstimator`; it does not select another trip by route number alone.
- The foreground service publishes an ongoing, updatable notification. When the device reports Xiaomi Focus protocol support and grants Focus access, the notification includes the documented local Focus payload. The same notification remains the fallback surface on other Android builds.
- Service configuration is saved for process recreation and cleared when tracking stops. Offline restoration retains its exact trip identity.
- The notification labels data as live GPS, stale/last-seen GPS, or an offline timetable estimate. A schedule-derived ETA is not presented as a measured live arrival.
- Route colors are mint for 165, amber for 133A, and blue for other routes.

## Live direction marker

The sampled PMPML live response supplied `orientation = 0` for vehicles without a usable heading. Treating this value as a real northward bearing made markers point upward. The parser now treats zero as missing for this feed, and the map infers a heading from the nearest segment of the matched route geometry when the bus is within 500 m of it. A valid nonzero feed heading remains authoritative. When neither source is available, the arrow is omitted instead of showing a misleading fixed direction.

The direction is still a best-effort display: a route geometry may contain loops, overlapping segments or a direction different from the vehicle's actual movement. No bus timing or schedule accuracy claim is made here.

## HyperOS and notification behavior

Super Island is rendered by HyperOS SystemUI from a notification; Nimbule does not draw over the camera cutout. On builds without the Xiaomi Focus protocol, with Focus access disabled, or with Android notifications disabled, the app can only provide its ordinary ongoing notification (or report that notifications are unavailable). The UI reports this distinction after the tracking action starts.

The debug build uses `app.nimbule.debug`; normal in-place debug APK updates are the development path. No release signing or key migration is part of this work.

## Validation and evidence

Automated coverage added/updated:

- Exact live vehicle route/identity matching.
- Exact offline trip and entity-key matching.
- Offline payload labels the position as a timetable estimate and remains updatable.
- A zero orientation from the feed is parsed as missing.
- A missing heading on an eastbound route is inferred from route geometry.
- Target stop matching finds only downstream stops and preserves the schedule-offset arrival time for live predictions.
- Unmatched/ambiguous trip state does not produce a target-stop prediction.

Local validation on 2026-12-17:

- `:app:testDebugUnitTest`: 234 tests passed, 0 failures, 0 errors.
- `:app:lintDebug`: passed.
- `:app:assembleDebug`: passed.
- The debug APK installed in place on the connected Redmi as `app.nimbule.debug` (version `0.9.24-debug`, version code 56). The home screen retained its existing widgets and wallpaper.
- The compact offline details layout was visually checked on the device after removing the redundant explanatory text; the trip source and stop information remain.
- Live path verified on-device: the live map selected feed vehicle `MH12RN6150`; the selected detail sheet showed its GPS age and current next stop. A target behind the vehicle was correctly rejected. After clearing that inherited target, **Follow this live bus in Super Island** started the foreground service. The notification's Xiaomi payload showed Route 165, Shastrinagar, a 3-minute schedule-derived arrival estimate, and `Live GPS · 1m ago`. Returning Home displayed the native HyperOS Island with the bus icon and Shastrinagar. Selecting a different route stop also updated the target; a downstream target notification payload showed its own estimate (16 minutes) and GPS freshness.
- Mode-switch behavior was exercised on-device: switching back to Offline cleared the live selection and populated the offline schedule layer. The selected departure had not yet entered its scheduled service window, so no active offline trip was selected. A fresh complete offline-trip-to-Island run on this exact APK remains unverified; an earlier build's offline path was verified before this iteration.
- The temporary live tracking service was stopped after the check. No `FATAL EXCEPTION` or `ANR in app.nimbule.debug` match was found in the sampled recent logcat buffer. This is a short smoke check, not proof of crash-free operation.
- Debug APK SHA-256: `1F37B34B6035E8A5FA6A25DE8D80E3AD1CD506D6FAC818EC2C36AC499D44A925`.

## Limitations

- The offline estimator currently exposes only its existing supported route/trip dataset. Unsupported routes cannot be followed offline, and the app should not fabricate an offline trip for them.
- Live tracking requires a stable feed vehicle ID. A vehicle without one is deliberately not eligible, because the service could not prove it was continuing to follow the selected bus.
- Live schedule matching remains optional. If no confident match exists, the Island shows GPS freshness rather than inventing an arrival estimate.
- HyperOS may suppress, compact, time out or render Focus payload fields differently by OS build and user settings. A successful Android notification update does not itself prove that the visible Island refreshed.
- A fresh end-to-end offline trip Island run on the final APK remains pending. Offline markers and mode switching were observed, and the earlier build's offline Island path was verified.

## Data boundary

No transit schedule JSON, departure/arrival values, service offsets or route timetable assets were modified or audited for timing accuracy in this work. Existing offline data is reused as-is.
