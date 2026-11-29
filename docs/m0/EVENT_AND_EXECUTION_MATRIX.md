# Event and execution matrix

Source-level behavior at repository anchor; not a measured energy profile.

| Trigger | Work / execution | Scheduling and limit |
|---|---|---|
| App process start | Work registration, ticker attachment, music/wallpaper initialization | Application startup; weather/calendar periodic registration occurs regardless of widget placement |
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
| Boot | Restore/schedule relevant behavior | Manifest boot receiver path; device behavior not exhaustively tested |

### Source-recognized wake-capable mechanisms

Wallpaper day-part uses RTC_WAKEUP. Music fallback uses ELAPSED_REALTIME_WAKEUP under its active/interactivity conditions. Clock minute alarm is RTC (non-wakeup in current source). Weather/calendar use WorkManager and are inexact. A live alarm snapshot showed a clock alarm and zero counted wakeups; this snapshot does not prove behavior across all states.
