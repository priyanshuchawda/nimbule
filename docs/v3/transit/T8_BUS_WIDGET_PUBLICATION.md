# V3 Transit T8 — Bus widget publication

## Scope

T8 optimizes the existing native RemoteViews PMPML bus widget publisher. Clock and music widget code and designs were not changed.

## Changes

- Compute the bus summary once per publication call and reuse it across all widget-size groups.
- Track the last successfully published display fingerprint per widget instance and skip redundant updates on system time/date refreshes or repeated cycle actions when visible content is unchanged.
- Force updates for explicit AppWidgetProvider update/options callbacks so Android can always receive the requested fresh RemoteViews.
- Forget fingerprints for removed widget IDs on a full refresh.
- Keep all publisher/cache state under the existing publication lock; record a fingerprint only after `updateAppWidget` returns.

Fingerprints include the stop and next stop, dimensions, compact layout state, countdown, primary and secondary route text, destinations, and departure times. The cache is process-local, so a process restart naturally causes a fresh publish.

## Verification

- Pure unit tests cover unchanged-content skipping, changed-content invalidation, and removed widget IDs.
- No widget host, physical launcher, or battery benchmark was exercised.
