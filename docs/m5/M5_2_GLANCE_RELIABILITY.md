# M5.2 — Smart Glance reliability

Date: 2026-12-17  
Starting commit: `5217c6a`  
Scope: notification/calendar source truth, dismissal persistence, snapshot ordering, and collection publication.

## Summary

M5.2 makes the Smart Glance empty state conditional on fresh source snapshots, prevents filtered cards from erasing their dismissal records, waits for a successful notification snapshot after listener connection, rejects stale notification reads, and makes carousel selection and collection IDs stable across updates. It also routes WhatsApp card taps to the package that produced the notification when that package can be launched.

The existing visual design and event-driven architecture are retained. No polling service, network request, permission, dependency, or release-signing setup was added.

## Root causes and changes

### Source availability and empty state

Previously, the greeting could say “You're all caught up” without proving that notification and calendar data had been read successfully. Calendar cache contents had no successful-sync timestamp, and a process-local listener connection was not represented separately from persisted notification data.

`GlanceSourceState` now distinguishes disabled, access required, connecting, disconnected, fresh empty, fresh items, stale, and failed. Calendar snapshots record their successful sync time and are considered fresh for 90 minutes. Notification text is published only after the current listener process has synchronized a valid active-notification snapshot. The caught-up wording is allowed only when both calendar and notification sources are fresh and empty. Other cards replace that wording with a neutral summary.

### Dismissals and card identity

Dismissal records are now expiring entries rather than a set intersected with the currently visible cards. Filtering a card out of one snapshot therefore does not erase its dismissal. The expiry policy is category-specific: WhatsApp 6 hours, missed calls 12 hours, calendar cards 7 days, weather 6 hours, commute 90 minutes, and greeting/fallback 12 hours. Legacy raw dismissal IDs are migrated with a bounded 6-hour retention.

WhatsApp card identities are opaque hashes. When a notification includes a shortcut ID, it is used with the source package as a conversation key; otherwise the unique `StatusBarNotification` key is used as the best available record identity. The message timestamp forms the content revision, so an updated message can become a new card without exposing notification keys in widget state. Display names are never treated as unique identifiers. Android does not guarantee a conversation shortcut ID on every WhatsApp notification, so fallback record identity cannot always merge separate notifications from one conversation. Package visibility queries for WhatsApp and WhatsApp Business allow source-specific launch when supported without requesting a new permission.

### Listener synchronization and recovery

One conflated channel and one IO consumer serialize active-notification snapshots. Each read captures a connection epoch and event revision; reads from an obsolete connection or superseded event revision are discarded before publication. The process-local readiness flag remains false during initial synchronization and after relevant notification events, so old cached message text is not presented as current while a new snapshot is pending. A successful snapshot sets readiness and triggers widget publication. Unexpected listener disconnection records unavailable state; the service requests the documented listener rebind.

The listener accesses `activeNotifications` only after `onListenerConnected`. Notification content is not written to diagnostics. Android documents listener callback lifecycle and the safe rebind operation in the [NotificationListenerService API](https://developer.android.com/reference/android/service/notification/NotificationListenerService). `StatusBarNotification` exposes a unique notification key, and `Notification.getShortcutId()` is available when publishers provide one ([StatusBarNotification](https://developer.android.com/reference/android/service/notification/StatusBarNotification), [Notification](https://developer.android.com/reference/android/app/Notification)).

### Ranking and widget publication

The carousel selector preserves a pinned or manually selected card even when it falls outside the first five ranked candidates. High-priority held cards use the same 95-point threshold as the current state policy. Widget updates are serialized through one mutex; collection rows use stable IDs derived from page IDs; per-widget click templates carry the widget instance ID. Navigation rerenders the selected card rather than applying an index to a potentially changed collection. WhatsApp card taps prefer their originating package and otherwise return to Nimbule.

## Privacy and performance

- Notification bodies and sender names are not logged or included in documentation fixtures.
- The widget reads local notification and calendar data only; no new network access is used.
- Updates remain callback- and worker-driven; no continuous polling was introduced.
- Unchanged source content does not cause a calendar publication unless content changed or its freshness window had expired.
- Existing music session handling remains in the same notification listener; no music UI or playback behavior was intentionally changed.

## Validation

| Check | Result |
|---|---|
| Debug unit suite | 205 passed, 0 failed |
| Debug lint | Passed, 0 errors; 99 warnings remain |
| Debug APK assembly | Passed |
| `git diff --check` | Passed |
| Debug APK update | Installed in place as `app.nimbule.debug`; app data was retained |
| Installed version | `0.9.24-debug` / code 56 |
| Debug APK SHA-256 | `08F5E27841744973ADDA2D1B0AFEE9C3B03361D05F6F2A6C2EB82888E34298EA` |
| Notification-listener authorization | Present before and after update |
| Existing widget instances | Smart Glance, music, transit, photo, clock, and weather providers remained registered |
| App launch/crash check | Main activity launched and process remained alive; no package-specific Nimbule fatal exception was found in the captured crash buffer; retained exit history predates this update |

The device check verifies installation, app launch, authorization, and provider preservation. It does not simulate delivery of a new personal WhatsApp message or prove HyperOS's visible widget refresh latency. Automated tests use synthetic data and cover source-state decisions, stale snapshot guards, dismissal retention/expiry, notification identity, ranking, and carousel selection.

## Limitations

- A notification shortcut ID is publisher-controlled and may be absent; the fallback is notification-record identity, not a guaranteed conversation identity.
- A real WhatsApp notification delivery/removal flow was not generated on the user's phone during this validation, to avoid sending or exposing private messages.
- Android/HyperOS may delay applying a widget update after `AppWidgetManager` accepts it.
- Calendar freshness depends on the existing calendar refresh worker completing successfully and receiving the relevant permission.

## Rollback

Review the M5.2 commit and use `git revert <commit>` if rollback is needed. To return the phone to the prior debug build, install the previous debug APK in place with `adb install -r`; do not uninstall the package or clear its data.
