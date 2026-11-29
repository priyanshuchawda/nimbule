# Functional requirements baseline (M0 draft)

These requirements preserve observed product behavior; freshness tolerances need owner confirmation before M1 tuning.

| Feature | Required behavior | Boundaries / open acceptance |
|---|---|---|
| Polaroid | Manual shuffle and event-driven screen wake/unlock refresh; keep previous valid content if a transient query/decode failure occurs | No polling, foreground service, wake lock or periodic alarm. Dynamic screen receiver cannot ensure wake delivery after process death/force-stop. |
| Clock | Show correct local time and update while interactive; stop unnecessary interactive ticks while screen is off | Verify visible update latency and exact alarm permission behavior. |
| Music | Reflect media-session/notification changes and expose working controls | Offline/no session shows idle state. Fallback staleness and wake cost require measurement. |
| Weather | Display last successful weather and refresh when permitted/network available | Offline state must retain usable cached data; freshness SLA undecided. |
| Calendar | Display permitted events and handle revoked permission/empty calendar | User event contents must not appear in diagnostics. Refresh freshness SLA undecided. |
| Wallpaper | Honor enabled day-part schedule and manual controls | Do not schedule when disabled; reboot and idle delivery need device verification. |
| Bus | Cycle configured route/place via widget interaction | No location permission means a safe configured/default state. |
| Notification preview | Process only user-authorized listener data | Sensitive text remains local and excluded from reports/backups according to source rules. |
| All widgets | Work should be conditional on actual demand where possible; restore after supported lifecycle events | Preserve placement/data during app update; force-stop behavior follows Android restrictions. |

Target baseline in source: min API36, target36, compile37.1. Installed binary differs; see `OPEN_QUESTIONS.md`.
