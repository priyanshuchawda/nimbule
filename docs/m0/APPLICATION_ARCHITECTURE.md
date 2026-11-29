# Application architecture (source verified at anchor)

The app is a single Android application with Compose activities, AppWidget providers using both Glance and native RemoteViews depending on feature, data/repository classes, receivers, notification listener, and two WorkManager workers. It does not use Flutter, NDK, KSP or KAPT in the observed build.

## Process initialization

`NimbuleApp.onCreate` registers recurring weather/calendar work, attaches clock/music ticker logic, requests Polaroid restoration only when its widget is placed, and initializes music publisher/wallpaper behavior. Thus startup has work independent of some widget-presence checks; M1 should observe actual jobs and event cost before changing policy.

## Subsystems

- **Photo:** native provider; private shuffle receiver; `goAsync`; single-thread executor with one coalesced pending request; MediaStore candidate query and bounded thumbnail attempts; publish full widget update then persist selected ID. Screen on/off hooks are dynamically attached through clock/ticker path.
- **Clock:** Glance and native rendering paths coexist. While interactive and placed, a Handler tick and next-minute AlarmManager tick are used; screen-off cancels the interactive tick. Alarm mode exact only with permission, otherwise windowed.
- **Music:** notification/media events plus a five-minute wake-capable fallback while active and interactive; publisher serializes work and updates placed music widgets.
- **Wallpaper:** day-part `RTC_WAKEUP` alarm when automatic changes are enabled; receiver extends lifetime and delegates engine work.
- **Weather/calendar:** WorkManager periodic refresh at 30-minute interval; weather has connected-network constraint, calendar does not; unique user-triggered one-shot work also exists.
- **Privacy-sensitive data:** notification listener persists selected WhatsApp preview data in app preferences; actual contents were not read. Backup/extraction rules in source exclude the corresponding preferences file.
- **Network:** Open-Meteo uses blocking HttpURLConnection in worker context, 12-second connect/read timeouts and 64 KiB response cap.

This is a source inventory, not runtime proof every conditional path executes. See `SOURCE_CODE_COVERAGE.md` and `EVENT_AND_EXECUTION_MATRIX.md`.
