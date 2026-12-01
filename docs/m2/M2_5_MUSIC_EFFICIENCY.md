# M2.5 — Music and artwork efficiency

Status: **implementation advanced; device validation remains for M3**
Branch: `m2/music-efficiency`  
Initial implementation: `c4f9f85`
Base: `7ffce04` (accepted M2.4 background-efficiency implementation)

This phase tightens artwork sizing, artwork identity, storage consistency, and music publication recovery. It preserves widget appearance, package identities, controls, and the existing scheduling policy.

## Changes

### Bounded artwork ingress

- Content, file, Android resource, and HTTP URI artwork is decoded to a maximum dimension of 512 pixels using `ImageDecoder`.
- HTTP retrieval is a single request with 4-second connect/read timeouts and a 16 MiB encoded-input ceiling. Oversize and failed decodes are rejected; a scaling failure no longer falls back to the original oversized bitmap.
- Embedded MediaMetadata and notification bitmaps, plus queue-neighbor artwork, are bounded before Nimbule forwards or retains them. Upstream Android/player allocation of embedded bitmaps is outside Nimbule's control.
- HTTP is byte-buffered up to the encoded-input ceiling before target-sized decoding. This bounds encoded bytes held by Nimbule, but does not establish a measured peak-memory bound for decoder internals.

### Track identity and artwork storage

Artwork bindings now use a SHA-256 identity derived from media package, media ID, title, artist, and artwork URI. Notification fallback identity uses package, title, and artist. Raw titles and artist names are not written into the artwork manifest. Track widgets accept the exact track identity and the notification fallback identity; title-only legacy pointer data is not trusted as a match.

The artwork manifest is written atomically and contains the artwork filename, primary identity, and optional notification fallback identity. Artwork bytes are also written atomically. Store operations are synchronized within the process, and a save with unchanged content and identities avoids rewriting the manifest and image. The legacy title and pointer files are removed on successful migration/save. A process crash between separate atomic image and manifest writes may leave an orphan image, which the next save prunes; readers continue to use the last valid manifest.

The artwork filename fingerprint now hashes every decoded pixel row plus dimensions using SHA-256. This avoids the earlier sparse-sample collision risk. Pixel hashing is bounded in temporary working memory to one row, though its CPU cost scales with input bitmap pixel count.

Metadata URI cache keys include player, URI, media ID, title, artist, and album. Media metadata and notification callbacks invalidate the single-entry cache so a provider changing bytes at an unchanged URI can be re-read. Callback delivery remains the invalidation signal; no independent polling is added.

### Coordinated snapshots and partial-update recovery

Normal MediaSession refresh, optimistic updates, and per-widget Glance initialization share one mutex and a monotonically increasing request generation. A request receives its generation when submitted, before debounce, so a newer event supersedes a request waiting in the debounce period as well as one waiting for publication.

Publication remains dirty until all widget provider/instance dispatches finish for the current generation. The completed fingerprint is committed only after that pass succeeds. If a request is superseded or an update throws/cancels after some widgets were updated, the dirty state remains; a later valid request cannot skip reconciliation merely because its fingerprint matches a previously complete state (including A→B-partial→A).

Artwork persistence during MediaSession capture was removed. Artwork bytes and track identity are committed only after the generation is revalidated. The shared prepared snapshot is reused across provider initialization for up to five seconds, reducing repeated MediaSession/art preparation within that window. Per-widget state writes still happen per widget instance because Glance stores state independently. Widget provider dispatches are not an atomic launcher transaction; a partial display can exist until the next reconciliation completes.

## Verification added

- Publication-gate unit tests cover A→B partial→A reconciliation, stale side-effect rejection, superseded completion, and forced refresh.
- Identity tests cover player, media ID, artist, artwork URI, and notification scope.
- Existing image-dimension policy tests remain applicable.
- `:app:testDebugUnitTest :app:assembleM0Bench :app:lintM0Bench` completed successfully on 2026-12-01: 139 tests, zero failures/errors; M0Bench APK assembled; lint reported zero errors and 54 warnings.
- Built artifact: `app/build/outputs/apk/m0Bench/app-m0Bench.apk`, SHA-256 `9A4980F52F81DE7E9BA09F9E0B0EE5F7DA8F51C2D1864D04E60B850D1030BDA5` (local build artifact; not committed).

These tests exercise pure policy and source-level coordination. They do not run a live MediaSession, concurrent Glance renderer, or Android native image decoder.

## Limits and M3 validation

- No phone installation or M0Bench widget changes were made for this pass.
- No decoder latency, Java/native/graphics memory, disk I/O, battery, or end-to-end widget improvement is claimed.
- Partial Glance updates can briefly leave instances on different snapshots; dirty-state recovery requires a later valid request to reconcile them.
- The five-second prepared-snapshot reuse interval is a freshness/performance tradeoff and needs live callback validation.
- Notification fallback identity is weaker than a media ID and is used only as a fallback when the exact identity is unavailable; same package/title/artist can still describe different editions.
- Embedded artwork may already have been allocated at original size by the player or Android before Nimbule receives it.
- HTTP images over 16 MiB encoded are intentionally rejected. Network artwork behavior and the cap have not been exercised on-device.
- The app-icon fallback is track-bound when stored, but can incur one bounded decode per new track.
- Actual transformed-bitmap allocations and duplicate preparation across multiple Rich instances remain M3 measurement items.

## Android reference

- [Android `ImageDecoder` API](https://developer.android.com/reference/android/graphics/ImageDecoder): URI and byte-buffer sources, target sizing, and allocator behavior. Retrieved 2026-12-01. The API documentation notes decoding can take several seconds and should run off the main thread; the music loading path runs in background processing.
