# Bus timetable route filters

The timetable activity now offers route filters that are derived from the bus routes available at the selected stop. Filters are local to the activity and do not change the selected stop, request network work, or trigger widget updates.

At Ramwadi the tabs are All, 165, 133A, and Others. Others groups routes 149, 200, 376A, and MS20A. Home derives All and 165; Ma.Na.Pa derives All, 165, and 133A. Metro remains a separate transit mode.

Departures are filtered before rendering and sorted by scheduled minute. Each stop stores its selected filter under a separate key in the `nimbule_bus_route_filters` preferences, defaulting to All. The redundant filter row is hidden for stops with only one distinct bus line.

The activity updates its IST time at minute boundaries only while resumed and refreshes it on resume. The filtered list scrolls near the next departure, including when it is the first row; no upcoming service returns the list to its start. A summary card and per-row countdown distinguish scheduled timetable times from live tracking. The next scheduled departure is emphasized.

Stop buttons, route filters, and Bus/Metro selectors use a contrast-safe palette independent of wallpaper-derived text colors. Their labels remain on one line, groups expose radio selection semantics, and touch targets are 48 dp high. Opening the activity does not republish the Bus widget when the selected stop is unchanged; changing stops still persists and publishes the new selection.

## Verification

- `:app:testDebugUnitTest`: 102 tests passed, 0 failures, 0 errors (including 3 added focused tests).
- `:app:assembleDebug`, `:app:assembleM0Bench`, and `:app:lintM0Bench`: passed; lint reported 0 errors.
- The optimized `app.nimbule.m0bench` variant was updated in place with its existing signing certificate; the daily `app.nimbule.debug` package was not installed or modified.
- On Redmi 13 5G / Android 16, verified the Ramwadi Others list, Home route options, Ma.Na.Pa route options, and independent Home/Ramwadi filter selections. The stored selections also survived an in-place M0Bench package update.
- The follow-up M0Bench UI hierarchy confirmed the Home filter row is hidden, Ramwadi retains all four filters, the selected choice is exposed in accessibility state, and the next scheduled countdown is rendered. A final screenshot confirmed the countdown layout and scheduled-not-live label. Tapping the M0Bench Bus widget whose accessibility label reported `Current stop: Ma.Na.Pa` opened the timetable at `Ma.Na.Pa Dengle Pul`.
- Device screenshots and hierarchy captures remain local under the ignored `captures/m2/device/` directory.

This feature has not been merged into `main` or installed into the daily application.
