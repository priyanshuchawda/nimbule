# M2.5 — Music and artwork efficiency

Status: **in progress**  
Branch: `m2/music-efficiency`  
Base: `7ffce04` (accepted M2.4 background-efficiency implementation)

This phase targets music artwork processing and publication correctness. It preserves the current widget designs, package identities, controls, and existing music scheduling policy.

## Changes in this pass

### Bound decoded artwork dimensions

Metadata artwork loaded from `content:`, `file:`, and `android.resource:` URIs now uses Android `ImageDecoder` with an aspect-preserving target size no larger than 512 pixels on either axis. The decoder is asked for a software bitmap because the result is subsequently sampled, persisted, and drawn by widget code. This avoids first materializing the original-size URI bitmap when the platform decoder supports target sizing.

Embedded `MediaMetadata` bitmaps, notification artwork, queue-neighbor artwork, and HTTP artwork are also bounded to 512 pixels before passing through the rest of Nimbule's artwork pipeline. These paths may already have allocated the original bitmap upstream; this change bounds the bitmap Nimbule retains or forwards, but does not claim to avoid that upstream allocation. HTTP artwork remains a single stream decode followed by scaling to avoid an additional download or temporary-file write. Its peak decode allocation is therefore not bounded by this change.

The current persisted store already scales art to 512 pixels. This change moves that bound earlier for URI decoding and makes the other ingress paths consistent with that existing output limit. It does not add a new cache or increase the existing retained-art budget.

### Serialize music publication paths

Normal MediaSession refreshes, optimistic control updates, and per-widget initialization now use the same publication mutex. Normal and optimistic requests receive monotonically increasing generations. If a newer event arrives while an older request waits for the lock or is preparing data, the stale request exits before starting or continuing publication to further widget providers. Checks are repeated between provider updates because Glance widgets publish independently rather than as one atomic group.

Music snapshot fingerprints now include the media package, so same-title/same-artist tracks from different players are not treated as identical state. Explicit forced refreshes still publish to preserve appearance and recovery behavior.

## Verification

Pure unit tests cover aspect-preserving 512-pixel bounds for landscape, portrait, square, and already-small artwork, plus stale-generation rejection. These tests verify the sizing policy and generation gate; they do not execute Android's native decoder or exercise live MediaSession/Glance behavior.

## Limits and next measurements

- No physical-device decode or artwork fixture run has yet validated the new `ImageDecoder` path.
- No before/after CPU, latency, bitmap allocation, disk I/O, or battery result is claimed.
- Notification/MediaSession sources may allocate embedded bitmaps before Nimbule receives them.
- HTTP artwork still uses `BitmapFactory.decodeStream` then scales; a safe sampled network decode needs a matched measurement and a design that avoids duplicate downloads or unnecessary disk writes.
- The metadata URI cache remains a single-entry process cache. Cache identity and invalidation when a provider mutates bytes at the same URI need focused tests.
- `MusicArtThumb` still creates small transformed widget bitmaps per Glance composition. Any shared transformed-bitmap cache should follow allocation/hit-rate measurements.
- Pointer-file read/write reduction, no-op revision changes, and broader art identity (including media ID/album/version) remain open M2.5 work.
- Daily app and M0Bench APKs were not installed or modified in this pass. Battery and screen-wake comparisons remain for M3 integrated validation.

## Android reference

- [Android `ImageDecoder` API](https://developer.android.com/reference/android/graphics/ImageDecoder): `createSource(ContentResolver, Uri)`, `decodeBitmap(Source, OnHeaderDecodedListener)`, `setTargetSize`, and software allocator behavior. Retrieved 2026-12-01. The API documentation states that bitmap decoding may take several seconds and belongs on a worker thread; existing callers invoke this loading path from background music processing.
