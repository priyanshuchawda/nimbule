# M2.3 Photo Efficiency — First Slice

## Status

Initial implementation and synthetic-device verification complete on `m2/photo-efficiency`, based on M2.2 closure `8070cec701f21dfe4fd46322a50e8d938a7d299a`. M2.3 remains open: this change covers bounded in-process thumbnail reuse only. It does not yet avoid MediaStore queries, alter screen-wake behavior, or establish real-gallery latency or battery effects.

## Implementation

- MediaStore rows now carry `GENERATION_MODIFIED` and `DATE_MODIFIED` metadata into `LatestPhoto`.
- `LatestPhotoReader` uses a process-local access-ordered LRU, capped at 2 MiB. Keys include the content URI, media ID, generation, modified time, and requested thumbnail size.
- Only versioned thumbnails up to 640 px are cacheable. The 1080 px activity image remains uncached. Entries are not written to disk.
- The cache stores a separate bitmap copy and returns caller-owned bitmaps, preserving the existing renderer and recycle ownership.
- Entries are cleared when photo access is absent or revoked, a MediaStore security failure occurs, or the permission request returns. An invalidation generation prevents an in-flight decode from repopulating the cache after it was cleared.
- Hit/miss/eviction counters are enabled only by the isolated M0Bench diagnostic path.
- Manual shuffle selection, decode-failure behavior, empty-gallery placeholder behavior, and widget publication logic were not changed.

## Synthetic fixture results

Device: Redmi 13 5G, Android 16/API 36, HyperOS. The fixture provider is app-private and serves retained synthetic JPEG/PNG files. No personal gallery content or photo permission was used. Each fixture had one cold cache miss followed by nine warm requests for the same media key. These measurements time `ContentResolver.loadThumbnail` through the synthetic provider; they are not MediaStore, widget-publication, launcher-visible, or battery measurements.

| Fixture | First call | Warm median (n=9) | Warm p95 | Hits / misses |
| --- | ---: | ---: | ---: | ---: |
| JPEG 1920×1080 | 104.26 ms | 1.09 ms | 1.65 ms | 9 / 1 |
| JPEG 4000×3000 | 98.85 ms | 0.45 ms | 0.97 ms | 9 / 1 |
| JPEG 8000×6000 | 177.96 ms | 0.40 ms | 0.44 ms | 9 / 1 |
| PNG 1920×1080 | 42.69 ms | 0.47 ms | 0.48 ms | 9 / 1 |
| PNG 4000×3000 | 211.73 ms | 0.52 ms | 0.93 ms | 9 / 1 |
| PNG 8000×6000 | 717.75 ms | 0.40 ms | 0.45 ms | 9 / 1 |

A separate no-cache run decoded the same 48 MP PNG ten times: median 717.36 ms, p95 844.82 ms (minimum 714.92 ms, maximum 844.82 ms). The cache run's first call was 717.75 ms and its nine warm calls had 0.40 ms median. This single-run synthetic comparison shows the expected benefit when the exact same versioned image is requested again; it does not predict shuffle hit rate or real MediaStore behavior.

Across the six-fixture cache run, the LRU recorded 54 hits, 6 misses, and 4 evictions. It ended with 1,830,352 of 2,097,152 bytes retained across two entries. The harness asserted the byte ceiling after every sample. This is cache allocation accounting, not total app PSS or peak memory.

Fixture hashes are documented in [the M1 baseline](../m0/M1_BASELINE_AND_M2_PLAN.md#image-decoding). Raw device results and pulled APKs remain local under ignored `captures/m2/photo-efficiency/`.

## Verification and device preservation

- `:app:testDebugUnitTest`: 119 tests passed, 0 failures/errors.
- `:app:assembleDebug`, `:app:assembleM0Bench`, and `:app:lintM0Bench`: passed; lint reported 54 warnings and 0 errors.
- `git diff --check`: passed before report addition; rerun before commit.
- The candidate M0Bench APK was installed in place only after the signer matched the existing benchmark app. Built and pulled installed APK SHA-256: `4580B0BF60B5F32FC49D86762C14730F0CF23A39272FB3672622397FF283AF37`. Signing certificate SHA-256: `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`.
- The daily `app.nimbule.debug` package remains version `0.9.20-debug`, version code 52, minSdk 31. No install, uninstall, data clear, or permission grant was performed for it.
- The launcher still reports 11 `app.nimbule.m0bench` widget instances and 5 `app.nimbule.debug` instances (16 hosted instances total).

## Remaining M2.3 work

1. Measure whether the real MediaStore path receives repeat requests for an unchanged photo; this requires a supervised test with photo access and is intentionally not inferred from fixtures.
2. Consider avoiding the recent-gallery query on a non-shuffle restore when the saved photo can be revalidated safely. Preserve fallback behavior for deletion, modification, transient query errors, and partial-photo permission changes.
3. Keep photo-wake semantics unchanged until the resident/cached/absent process baseline is complete.
4. Verify real widget publication and image correctness after permission loss, media modification/deletion, and size changes.
5. Reassess the 2 MiB tradeoff with real MediaStore bitmap sizes and app PSS before changing the cap.

No battery savings, real-gallery latency improvement, or screen-wake reliability improvement is claimed.
