# Open questions and limitations

## Blocking for an unambiguous runtime baseline

1. Device has `app.nimbule.debug` v0.9.20-debug with minSdk31/compileSdk36/backup enabled; current source is minSdk36/compileSdk37.1/backup disabled. Is the installed app from a prior source revision/build? This pass did not replace it.
2. Exact widget grid sizes, options, coordinates and page placement are not exposed in the inspected public AppWidget dump. Only provider instances and bitmap payload counts were visible.
3. Device process exit records and memory measurements apply to the older debug APK; they cannot validate current source behavior.

## Important but non-blocking for M0 planning

- User-defined freshness/latency tolerances for weather, calendar, music fallback, wallpaper and widget updates are not specified.
- Perfetto sources advertise capability, but each event/permission and per-app energy attribution requires a focused capture.
- No per-app power rail attribution was established; battery current/charge are total-device readings.
- The app's enabled listener and appops were checked, but process importance varies with state; current observation is only a snapshot.
- HyperOS behavior under hours-long idle, battery saver, background restrictions, app update and reboot has not been exercised systematically.
- Source inventory indexes 84 Kotlin files, but is not a line-by-line semantic audit of all leaf renderers/data formatters.
- Exact sensor support for API 36 thermal headroom listener is not established; a `dumpsys thermalservice` empty current temperature list is not proof of API absence.

No access restrictions were bypassed. Items that returned no data or are not available through the public interface remain unavailable/untested.
