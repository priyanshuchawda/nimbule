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

## Implementation

- The map hit radius is 44 dp. The nearest visible bus marker within that radius becomes selected, and its panel exposes the tracking action.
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

Local validation on 2026-12-17:

- `:app:testDebugUnitTest`: 233 tests passed, 0 failures, 0 errors.
- `:app:lintDebug`: passed.
- `:app:assembleDebug`: passed.
- `adb install -r app/build/outputs/apk/debug/app-debug.apk`: succeeded for `app.nimbule.debug` (version `0.9.24-debug`, version code 56); this was an in-place update.
- The post-install home-screen capture still showed “6 widgets placed”. No `FATAL EXCEPTION` or `ANR in app.nimbule.debug` match was found in the sampled recent logcat buffer. This is a short smoke check, not proof of crash-free operation.
- Debug APK SHA-256: `41BD4C7876CBCA14E92D56F3007601B0294B9897975E96B59180F09EB50B9958`.

The earlier connected-device check on the Redmi confirmed that an ongoing live-tracking notification could render as a native HyperOS Island after returning Home. That check preceded the current selected-trip/offline follow changes. The present debug build still requires a fresh install and a two-path physical check (one live bus and one offline trip); those results must not be inferred from the earlier live-only check.

## Limitations

- The offline estimator currently exposes only its existing supported route/trip dataset. Unsupported routes cannot be followed offline, and the app should not fabricate an offline trip for them.
- Live tracking requires a stable feed vehicle ID. A vehicle without one is deliberately not eligible, because the service could not prove it was continuing to follow the selected bus.
- Live schedule matching remains optional. If no confident match exists, the Island shows GPS freshness rather than inventing an arrival estimate.
- HyperOS may suppress, compact, time out or render Focus payload fields differently by OS build and user settings. A successful Android notification update does not itself prove that the visible Island refreshed.
- Current physical confirmation for the new offline service lifecycle and marker hit-target change is pending the fresh device validation described above.

## Data boundary

No transit schedule JSON, departure/arrival values, service offsets or route timetable assets were modified or audited for timing accuracy in this work. Existing offline data is reused as-is.
