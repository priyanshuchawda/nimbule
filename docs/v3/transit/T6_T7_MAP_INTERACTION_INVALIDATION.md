# V3 Transit T6/T7 — Map gesture lifetime

## Scope

The bus and metro map canvases used changing vehicle positions, zoom, and pan values as tap-detector `pointerInput` keys. Their tap handlers already read current callbacks through `rememberUpdatedState`.

## Change

- Keep the tap-detection coroutine keyed only to the stable map projection.
- Continue reading the latest tap and zoom callbacks via the existing `rememberUpdatedState` holders.
- This prevents gesture detectors from being cancelled and relaunched when a GPS snapshot arrives or the camera moves. Pointer transforms remain responsive and use the current callback.

No route drawing, gesture math, rendering style, or map geometry was changed. This is a lifecycle/invalidation reduction; no frame-time measurement is claimed.

## Files

- `app/src/main/java/app/nimbule/ui/PmpmlBusMapActivity.kt`
- `app/src/main/java/app/nimbule/ui/MetroMapActivity.kt`

## Limits

- The map canvases still rebuild screen-space route paths and collision placements when drawn. The supported bus route set is only 165 and 133A, and the metro visual network is limited to 46 stations; a larger renderer refactor should be measurement-led.
- Marker animation and route drawing behavior were left unchanged.
