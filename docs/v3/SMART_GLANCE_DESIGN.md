# Smart Glance design and data plan

## Purpose

Replace the current single-card Now widget behavior with one manually controlled Smart Glance surface: contextual information on the left, an overflow control, and a persistent weather badge on the right. The widget must not rotate cards on a timer.

## Widget behavior

- Left content is the highest-priority eligible card, unless the user selects or pins another card.
- Tapping left content opens its source: Calendar, WhatsApp, or the relevant Nimbule transit screen.
- The overflow control opens card selection and actions: next card, pin/unpin, dismiss, commute mode, pause notification cards, refresh, and customize.
- The weather badge opens a dedicated weather detail view.
- Dismissal applies to the current event/message card only; it does not dismiss the originating Android notification or calendar event.
- A paused-notification setting hides WhatsApp cards in this widget. It does not disable Android notifications.

## Existing sources confirmed in code

| Content | Existing source | Refresh behavior |
| --- | --- | --- |
| Calendar events and birthdays | Android `CalendarContract.Instances` through `CalendarReader` | Cached by the existing Calendar WorkManager worker; Android/Google account sync remains the source of calendar data |
| WhatsApp previews | Existing `NotificationListenerService`, active shade snapshot, and `WhatsAppRepository` | Event-driven notification callbacks |
| Current weather | Existing Open-Meteo current conditions and `WeatherRepository` | Existing network-constrained periodic worker, nominally every 30 minutes |
| Bus/Metro timetable departures | Existing local route timetables and `BusPlaces` | Computed locally; no API is needed for scheduled estimates |

Google Calendar's API, OAuth credentials, permanent GPS, and a second notification polling loop are not needed for the current integrated sources.

## Commute profile

A commute card is eligible only inside a user-configured day/time window. Keep the profile disabled until the owner supplies or enters their preferred times. Reuse the saved departure stop, bus/metro schedules, and any already-available live snapshot. Never infer a commute window or invent a bus/metro ETA.

Initial controls: enabled state, days, start/end time, departure stop, bus/Metro visibility, scheduled-vs-available-live preference. The exact schedule values can be finalized later.

## Efficiency rules

- No widget timer that recalculates each second and no automatic carousel rotation.
- Reuse existing WorkManager refreshers and notification callbacks.
- Read stored snapshots when rendering; fetch hourly forecast only when the user opens weather details.
- Use timetable arithmetic locally and only publish a widget update when displayed content changes.
- Do not add exact alarms, foreground services, or continuous location polling for Smart Glance.

## Implementation order

1. Preserve bus-before-Metro ordering and add a third row for tall transit widgets.
2. Implement a stable card state model (selected, pinned, dismissed, notifications paused).
3. Add the three-area widget interaction and overflow controls.
4. Add configurable commute windows without choosing personal times on the owner's behalf.
5. Add an on-demand weather details/forecast screen.
6. Build and visually review the widget at compact and expanded launcher sizes.

## Scope limits for the first build

- Calendar and birthdays are supported from the Android calendar provider; the app does not query Google Calendar's cloud API directly.
- WhatsApp message previews are supported only while Notification Access is enabled. Pausing the Smart Glance card does not disable notification delivery.
- Current weather is shared from the existing cache. The hourly forecast is requested only after opening the weather detail screen.
- Email, missed calls, delivery/banking alerts, and third-party forecast warnings are not currently integrated and will not be presented as if they were.
- A commute window remains unset by default. The settings allow the owner to add days and times without guessing them.

## Verification note

The design uses supported local data only. Exact commute windows and any additional desired sources (for example calls or email) remain configurable/product inputs, rather than assumed integrations.
