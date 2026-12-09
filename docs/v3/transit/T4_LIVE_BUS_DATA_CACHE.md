# V3 Transit T4 — Live route data cache

## Scope

T4 hardens the existing dynamic-route geometry cache. It does not change the Reclaim live vehicle feed, update interval, route filtering, or offline behavior.

## Changes

- Replace the unbounded route-detail map with an access-ordered LRU cache capped at 32 route variants and 50,000 combined path-point/stop units. A single oversized route is returned to its caller but not retained.
- Coalesce concurrent loads for the same route ID with a `FutureTask`; separate route IDs no longer serialize their network requests behind one global lock.
- Cache reads and writes hold only the short LRU monitor. Network access runs outside that monitor.
- Remove completed in-flight entries and propagate cancellation/interruption to waiting callers.
- Preserve the existing encoded-polyline fallback and route-detail response validation.

The cache weight is a geometry-size proxy, not a precise heap-byte measurement. The configured bound limits retained route records and their point/stop collections while allowing the two variants of a selected route to remain cached.

## Files

- `app/src/main/java/app/nimbule/data/PmpmlLiveDataSource.kt`
- `app/src/test/java/app/nimbule/data/PmpmlRouteDetailsCacheTest.kt`

## Verification

- Unit coverage verifies least-recently-used entry eviction and geometry-weight eviction.
- Existing tests and lint/build checks are included in the milestone verification command.
- No external API load test or physical-device benchmark was performed.

## Limits

- The underlying `HttpURLConnection` request remains bounded by its existing connection/read timeouts; cancellation cannot guarantee immediate socket interruption.
- Request coalescing applies only to route-detail calls in this process. It does not change live vehicle polling or the server's refresh cadence.
