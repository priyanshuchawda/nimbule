# Application architecture (source verified at anchor)

The app is a single Android application with Compose activities, AppWidget providers using both Glance and native RemoteViews depending on feature, data/repository classes, receivers, notification listener, and two WorkManager workers. It does not use Flutter, NDK, KSP or KAPT in the observed build.

## Process initialization

`NimbuleApp.onCreate` registers recurring weather/calendar work, attaches clock/music ticker logic, requests Polaroid restoration only when its widget is placed, and initializes music publisher/wallpaper behavior. Thus startup has work independent of some widget-presence checks; M1 should observe actual jobs and event cost before changing policy.

## Subsystems

- **Photo:** native provider; private shuffle receiver; `goAsync`; single-thread executor with one coalesced pending request; MediaStore candidate query and bounded thumbnail attempts; publish full widget update then persist selected ID. Screen on/off hooks are dynamically attached through clock/ticker path.
- **Clock:** Glance and native rendering paths coexist. While interactive and placed, a Handler tick and next-minute AlarmManager tick are used; screen-off cancels the interactive tick. Alarm mode exact only with permission, otherwise windowed.
- **Music:** media/notification and Bluetooth accessory events plus a five-minute wake-capable fallback while active and interactive. `MusicPublisher.pushNow` is guarded by a mutex; separate `pushOptimistic` publication does not acquire it, so not all writes are globally serialized. Updates target registered widget instances, but session/state work can still be requested with no visible music widget.
- **Wallpaper:** day-part `RTC_WAKEUP` alarm when automatic changes are enabled; receiver extends lifetime and delegates engine work.
- **Weather/calendar:** WorkManager periodic refresh at 30-minute interval; weather has connected-network constraint, calendar does not; unique user-triggered one-shot work also exists.
- **Privacy-sensitive data:** notification listener persists selected WhatsApp preview data using AndroidX **DataStore Preferences**, file `datastore/nimbule_whatsapp.preferences_pb`; contents were not read. Source sets `allowBackup=false`; both XML extraction and legacy backup rules also explicitly exclude that file from cloud backup/device transfer.
- **Network:** Open-Meteo uses blocking HttpURLConnection in worker context, 12-second connect/read timeouts and 64 KiB response cap.

This is a source inventory, not runtime proof every conditional path executes. See `SOURCE_CODE_COVERAGE.md` and `EVENT_AND_EXECUTION_MATRIX.md`.

## M0 closure-path details

- Wallpaper application decodes an asset/file with `BitmapFactory` without explicit sampling options, so pixel allocation follows source dimensions, then calls `WallpaperManager.setBitmap`. The day-part engine calls `WidgetRefresh.all()` after successful apply. `NimbuleApp` also registers a wallpaper color listener that independently calls `WidgetRefresh.all()`. A color callback can amplify a wallpaper change into repeated broad updates; ordering/count/cost are unmeasured. `WidgetRefresh.all` refreshes clock, bus and Polaroid immediately, then capsule, music, poster/rich, contextual and weather providers after a delay.
- `BluetoothContextReceiver` reacts to ACL connect/disconnect, battery/HF indicator, vendor headset, headset-state and wired-headset plug events; it remembers battery values where present and requests immediate music publication. Requests can occur without a visible music widget; whether the path exits cheaply enough is deferred to M9.
- `BusLineCache` has a process-local map keyed by finite `BusPlace`; each entry holds one ARGB bitmap plus minute/dimension validity. `prefetchAll` renders all places on `ClockTicker.scope`; entries replace on minute/dimension changes, without explicit recycle/pooling. Cardinality is bounded by enum entries, but transient allocations/reclamation need measurement.
- `WidgetSurfaceFactory` allocates software ARGB_8888 bitmaps and Canvas surfaces for widget renderers; those bitmaps are passed into Glance/RemoteViews publication. There is no direct GPU renderer. Allocation size/frequency/lifetime vary by widget size and refresh trigger.
- `LocationResolver` checks coarse/fine permission, reads last-known fused/network/GPS/passive locations, then saved coordinates or Pune; it does not request active location updates. Provider/permission exceptions fall through. Actual coordinates were not captured.
- `GlanceCapsuleWidget` and `NowWidget` independently load the contextual model and render bitmap surfaces; updating both may repeat data and rendering work. Measure before consolidating.
- `PolaroidActivity` decodes a max-width-1080 thumbnail on IO, serializes initial/manual activity loads with a mutex, remembers only a successful displayed photo and requests a widget restoration. This is separate from the widget executor.
- `MusicTransport` sends `MediaController` transport commands; bounded 1.2-second and 2.4-second polling loops are awaited in user interaction flows, not permanent background polling.
- `MainActivity` permission results and manual actions call broad `WidgetRefresh.all`; wallpaper intents use an activity-owned IO `SupervisorJob` scope and broadly refresh after handling. The scope is not visibly cancelled in `onDestroy`, so an in-flight wallpaper intent may outlive its Activity. `WidgetPlacements` queries Glance IDs for dedicated music widgets, but does not gate every startup/request path.
- Time policy: `NimbuleTime` and `DayPartResolver` explicitly use `Asia/Kolkata`/IST. Calendar query bounds are epoch instants; all-day civil dates are interpreted UTC and compared with IST “today/tomorrow”; timed event labels use epoch deltas. The reviewed calendar path does not explicitly use the device default timezone. Confirm this behavior as a product requirement.
