# Bus timetable route filters

The timetable activity now offers route filters that are derived from the bus routes available at the selected stop. Filters are local to the activity and do not change the selected stop, request network work, or trigger widget updates.

At Ramwadi the tabs are All, 165, 133A, and Others. Others groups routes 149, 200, 376A, and MS20A. Home derives All and 165; Ma.Na.Pa derives All, 165, and 133A. Metro remains a separate transit mode.

Departures are filtered before rendering and sorted by scheduled minute. The existing next-departure emphasis and automatic scroll use the filtered route set. Each stop stores its selected filter under a separate key in the `nimbule_bus_route_filters` preferences, defaulting to All.

Stop buttons, route filters, and Bus/Metro selectors use a contrast-safe palette independent of wallpaper-derived text colors. Their labels remain on one line and their touch targets are at least 44 dp high.

## Verification

- `:app:testDebugUnitTest`: 99 tests passed, 0 failures, 0 errors.
- `:app:assembleDebug`, `:app:assembleM0Bench`, and `:app:lintM0Bench`: passed; lint reported 0 errors.
- The optimized `app.nimbule.m0bench` variant was updated in place with its existing signing certificate; the daily `app.nimbule.debug` package was not installed or modified.
- On Redmi 13 5G / Android 16, verified the Ramwadi Others list, Home route options, Ma.Na.Pa route options, and independent Home/Ramwadi filter selections. The stored selections also survived an in-place M0Bench package update.
- Device screenshots and hierarchy captures remain local under the ignored `captures/m2/device/` directory.

This feature has not been merged into `main` or installed into the daily application.
