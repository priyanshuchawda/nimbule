# M2.5 — Music and artwork efficiency

Status: **source implementation complete; integrated device validation remains for M3**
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

Artwork preparation (full-pixel fingerprinting and atomic image encoding) now occurs before taking the generation gate lock. A staged file is made current only in a short generation-checked manifest commit; superseded stages are discarded when they are not already referenced. Empty-session art clearing also uses the current-generation gate.

Notification artwork reserves a generation at notification arrival, then validates the still-active package/title/artist before staging and committing the fallback image. A newer notification or MediaSession request invalidates the old token. When exact track-bound artwork exists, it always takes precedence over a weaker notification identity. The exact track identity is also checked by each widget when loading the shared artwork file.

Metadata cache invalidation increments a cache epoch. A URI decode that started before invalidation cannot repopulate the shared URI cache after that epoch change. Debounce generation assignment, job cancellation, and replacement are performed under one request lock. Forced-refresh intent is retained across a superseding request until a complete current-generation reconciliation succeeds.

Provider-ID enumeration errors are no longer converted to empty lists. An exception aborts the pass before the publication gate can mark it complete, leaving reconciliation dirty for a later request. A genuinely empty list from a successfully enumerated provider remains a valid no-instance result.

## Verification added

- Publication-gate unit tests cover A→B partial→A reconciliation, stale side-effect rejection, superseded completion, forced-refresh preservation, and cache-epoch invalidation.
- Identity tests cover player, media ID, artist, artwork URI, notification scope, and exact-track precedence over notification fallback identity.
- Existing image-dimension policy tests remain applicable.
- Final `:app:testDebugUnitTest :app:assembleM0Bench :app:lintM0Bench` completed on 2026-12-02: 143 unit tests, zero failures/errors; APK assembly succeeded; lint reported zero errors and 54 warnings.
- Built artifact from source commit `e3dc3dc8321211b14fb021f473967b40842cf004`: `app/build/outputs/apk/m0Bench/app-m0Bench.apk`, 12,296,907 bytes, SHA-256 `1A01ADC462B7708BE21C842527B7F4630750CE37D90C07301EDF90419B3DF429`. Its package is `app.nimbule.m0bench`, version `0.9.20-m0bench`/52, and its certificate SHA-256 matches the frozen baseline (`b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`). Artifact remains local/ignored and was not installed.

These tests exercise pure policy and source-level coordination. They do not run a live MediaSession, concurrent Glance renderer, or Android native image decoder.

## Limits and M3 validation

- No phone installation or M0Bench widget changes were made for this pass.
- No decoder latency, Java/native/graphics memory, disk I/O, battery, or end-to-end widget improvement is claimed.
- Partial Glance updates can briefly leave instances on different snapshots; dirty-state recovery requires a later valid request to reconcile them.
- The five-second prepared-snapshot reuse interval is a freshness/performance tradeoff and needs live callback validation.
- Notification fallback identity is weaker than a media ID and is used only as a fallback when the exact identity is unavailable; same package/title/artist can still describe different editions.
- Embedded artwork may already have been allocated at original size by the player or Android before Nimbule receives it.
- HTTP images over 16 MiB encoded are intentionally rejected. This is an encoded-input ceiling, not a total peak-allocation ceiling: stream-buffer growth, backing storage, decoder internals, and decoded output can coexist. The bounded stream avoids a second full `toByteArray()` copy, but peak allocation and network behavior remain unmeasured on-device.
- The app-icon fallback is track-bound when stored, but can incur one bounded decode per new track.
- Actual transformed-bitmap allocations and duplicate preparation across multiple Rich instances remain M3 measurement items.

## Android reference

- [Android `ImageDecoder` API](https://developer.android.com/reference/android/graphics/ImageDecoder): URI and byte-buffer sources, target sizing, and allocator behavior. Retrieved 2026-12-01. The API documentation notes decoding can take several seconds and should run off the main thread; the music loading path runs in background processing.
