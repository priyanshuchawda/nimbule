# Event and execution matrix

Source-level behavior at repository anchor; not a measured energy profile.

| Trigger | Work / execution | Scheduling and limit |
|---|---|---|
| App process start | Work registration, ticker attachment, music/wallpaper initialization | Application startup; weather/calendar periodic registration occurs regardless of widget placement |
| Wallpaper day-part apply | Wallpaper bitmap decode/apply, then broad refresh | Engine calls `WidgetRefresh.all`; WallpaperManager color listener independently calls the same broad refresh. Potential cascade/duplicate work, not measured |
| Wallpaper colors changed | Broad widget refresh | Listener registered in `NimbuleApp` with main Handler; may overlap the engine-triggered refresh |
| Manual wallpaper selection/intent | BitmapFactory decode, WallpaperManager apply, widget refresh | Activity launches IO work; successful apply can also overlap color-listener refresh |
| Location permission result | Weather one-shot and periodic enqueue | User-driven settings result; resolver reads last-known location only, no active location request |
| Calendar permission result | Calendar one-shot and periodic enqueue | User-driven; reader checks permission before Instances provider query |
| Bluetooth/wired headset events | Parse/cache device battery and request music publication | ACL connect/disconnect, headset state, battery/HF/vendor events and wired plug; can be requested without a placed music widget |
| Polaroid restore/shuffle | MediaStore query, thumbnail decode, RemoteViews update | Single-thread executor/coalesced pending request; receiver uses `goAsync` completion guard |
| Screen off/on / unlock | Dynamic receivers coordinate clock/music and photo requests | No polling; dynamic receiver cannot guarantee delivery after process death |
| Clock minute | Lightweight time/layout work and widget publication | Handler while interactive plus RTC alarm/window; cancelled when screen turns off |
| Music metadata/session | Read state/art, render and publish | Serialized publisher; active-track fallback alarm every 5 min only while interactive |
| Wallpaper day-part | Generate/apply wallpaper | `RTC_WAKEUP` `setAndAllowWhileIdle` when automatic option enabled |
| Weather periodic/user action | Network refresh/cache publish | WorkManager periodic 30 min with CONNECTED constraint; unique one-shot path |
| Calendar periodic/user action | Calendar provider read/cache publish | WorkManager periodic 30 min; no network constraint |
| Calendar/content/permission state | Provider reads and preference updates | Permissions and provider availability can change; exact event-trigger coverage not established |
| Notification events | Music state and selected notification preview processing | NotificationListenerService; sensitive payload intentionally excluded from evidence |
| Bus interaction | Cycle route/location and update widget | Private receiver target verified in source |
| Settings permission grant/manual refresh | Broad `WidgetRefresh.all` | Can refresh unrelated widget providers; frequency and cancellation/coalescing remain measurement questions |
| Boot | Restore/schedule relevant behavior | Manifest boot receiver path; device behavior not exhaustively tested |

### Source-recognized wake-capable mechanisms

Wallpaper day-part uses RTC_WAKEUP. Music fallback uses ELAPSED_REALTIME_WAKEUP under its active/interactivity conditions. Clock minute alarm is RTC (non-wakeup in current source). Weather/calendar use WorkManager and are inexact. A live alarm snapshot showed a clock alarm and zero counted wakeups; this snapshot does not prove behavior across all states.

### Concurrency and time policy

`MusicPublisher.pushNow()` uses a mutex; `pushOptimistic()` runs a separate state/publish path without that mutex. A wallpaper apply can request broad refresh directly and may also invoke the separate WallpaperManager color listener; actual duplicate callback count is unknown. Clock/day-part use fixed IST. Calendar decodes all-day civil dates in UTC and compares them against IST date boundaries; timed events use absolute-time deltas. Reviewed calendar sources do not explicitly call `TimeZone.getDefault()`.
