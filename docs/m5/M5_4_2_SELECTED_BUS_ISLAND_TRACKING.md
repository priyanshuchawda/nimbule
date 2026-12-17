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
- Map selection gives the bus marker priority when it overlaps a stop. Stop hit areas are 56 dp, and after a bus is selected, nearby stop taps outside the drawn pill select the destination. Before a bus is selected, the enlarged bus hit area wins crowded overlaps; outside that area, the nearer map target is used. For a selected bus, the matching route's stop is preferred so the chosen direction remains coherent.
- A destination inherited from the scheduled-departure screen is cleared if a different live bus is selected and a high-confidence schedule match proves that inherited destination is not downstream. A destination tapped on the map is retained; the details panel then reports if that explicitly selected stop is behind the bus.
- Switching between live GPS and offline estimates immediately clears the prior source snapshot and vehicle selection. Old offline estimates therefore cannot appear under the live label while GPS loads, and old GPS points cannot be mistaken for offline estimates.
- The selected, in-service timetable state no longer repeats an explanatory paragraph; the tracking-source and stop details remain visible. Upcoming, expired and unmatched departures still retain actionable status text.
- Live tracking persists route ID, route number and feed vehicle ID. Refresh requests are scoped to that route and subsequent snapshots are matched to the exact vehicle, so the service does not silently switch to another bus on the same route.
- Offline tracking persists route ID, route number, trip ID and the estimator's exact `entityKey` (including service date). The service reuses the current bundled route and schedule data through `PmpmlOfflineBusEstimator`; it does not select another trip by route number alone.
- The foreground service publishes an ongoing, updatable notification. When the device reports Xiaomi Focus protocol support and grants Focus access, the notification includes the documented local Focus payload. The same notification remains the fallback surface on other Android builds.
- Service configuration is saved for process recreation and cleared when tracking stops. Offline restoration retains its exact trip identity.
- The notification labels data as live GPS, stale/last-seen GPS, or an offline timetable estimate. A schedule-derived ETA is not presented as a measured live arrival.
- Route colors are mint for 165, amber for 133A, and blue for other routes.
- The compact Super Island uses its short right-side text for the selected bus's immediate next stop plus its compact ETA (for example, `Ruby Hall 6m` or `Vadgaon S… ~8m`), even when the expanded view is following a farther user-selected destination. With stale GPS it retains the next-stop name and shows only the age (for example, `Ruby Hall 3m`), without adding a GPS label or suggesting a current arrival estimate. The expanded Island and notification continue to show the full destination and source context.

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
- Bus/stop overlap follows the bus-first policy; stop hit slop, selected-direction stop preference, inherited destination clearing and explicit destination retention each have focused regression tests.
- Compact Island text uses the selected vehicle's immediate next stop independently from a farther target stop; it includes a short ETA or unlabeled age as appropriate.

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

## Map selection and compact Island follow-up — 2026-12-17

To make the small bus and stop markers easier to use, selection now resolves taps by intent: the visible bus pill wins on overlap; stops have a 56 dp target; once a bus is selected, a nearby stop outside the visible pill selects its destination; and before a bus is selected, the nearer target wins. The selected bus's route is preferred when resolving a stop. If a different live bus makes the schedule screen's inherited destination clearly upstream, that inherited destination is cleared. A stop explicitly selected on the map is retained so the user can see that it is behind the bus.

The compact Island's right-side field combines a shortened immediate next-stop label and its ETA (for example, `Vadgaon S… ~27m`), independently of a farther destination selected in the map. Stale positions keep the next-stop name but replace the ETA with unlabeled age (for example, `Vadgaon S… 3m`). Full stop and tracking context remain available in the expanded notification/Island.

Validation of this follow-up:

- Debug unit suite: 243 tests passed; debug lint and APK assembly passed.
- Final debug APK installed in place as `app.nimbule.debug` (version code 56); the existing home screen, wallpaper and widgets remained present.
- A device screenshot during this follow-up showed the native HyperOS Island with the transit icon and `Vadgaon Sheri`; that active notification was an offline schedule estimate. The pre-correction payload had compact text `Vadgaon S… ~27m`, while the captured frame showed the expanded presentation.
- The APK update stopped the prior tracking session. The final change that separates the tapped bus's immediate next stop from the expanded destination is unit-tested and installed, but its updated Island text has not yet been visually verified on an active tracking session. The compact visual rendering itself remains a manual acceptance check.
- Automated policy tests cover bus priority on overlap, enlarged stop hit areas, explicit/inherited destination behavior, compact stop+ETA text and stale-GPS text. Manual taps in both map-selection orders remain to be checked by the user during acceptance.
- No schedule assets or timing values were changed or validated.

## Bus marker tap-priority follow-up

The user reported that selecting a bus on the map was still difficult. The drawn route-number pills are now larger (56 dp for Route 165 and 64 dp for Route 133A; both 32 dp high), with a 20 dp hit slop and a 56 dp fallback radius. Before a bus is selected, this enlarged bus target takes priority over nearby stop hit areas. After selection, a stop tap outside the visible bus pill can set the destination, while tapping the visible pill still selects the bus.

This changes map interaction only. Transit schedules and time values remain untouched. Device validation should confirm the visible marker selects a vehicle and that the selected vehicle can then be paired with a stop.

## Bus selection and compact map details — 2026-12-17

The map tap resolver now evaluates every vehicle marker against the touch point before choosing one. A marker visibly under the finger wins over a different, marginally closer bus; expanded touch targets are the next priority. A unit test covers this crowded-marker case. Taps on the visible marker continue to select the bus, while a nearby stop remains selectable after a bus is selected.

The selected-bus sheet is shorter by default: the selected destination is one line, the follow action is simply **Follow in Super Island**, and only next-stop/ETA details are initially shown. The full remaining journey is available under a collapsed **Journey · N stops** row. Redundant route/source prose and the always-visible full stop table were removed. Selecting Follow seeds the Island with the map's immediate next stop. Service refreshes then recompute that same selected scheduled trip and update the Island; the farther target stop remains separate from its compact next-stop field.

Physical check on the Redmi 13 5G (1080×2460 screenshot, 440 dpi, system font scale 1.45): tapping a clustered Route 165 marker changed the selected marker halo and next-stop detail; tapping another marker changed selection again. The compact sheet now shows one next-stop/ETA row and a short follow action. Starting offline follow and returning Home displayed the native HyperOS Island with the Route 165 icon and a stop name; tapping the Island opened its expanded state with the route and arrival estimate. The selected map sheet showed `Yerawada` before follow, while the service refresh showed `Gunjan Corner` on the Island. Those are successive estimates for the selected trip; schedule accuracy was not audited. The Island payload now uses its immediate next-stop field for both compact and expanded titles rather than substituting the farther target stop.

Validation after this follow-up:

- `:app:testDebugUnitTest`, `:app:lintDebug`, and `:app:assembleDebug` passed; 245 unit tests, 0 failures, 0 errors.
- Debug APK updated in place as `app.nimbule.debug`; existing home widgets and wallpaper remained visible.
- Bus tap-priority policy and existing selected-next-stop-versus-target behavior remain covered by focused tests.
- No timetable files or schedule times were changed or audited.
