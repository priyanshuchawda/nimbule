# M2.3 Photo Efficiency — Cache and Restore Validation

## Status

Initial cache implementation and a correctness follow-up are complete on `m2/photo-efficiency`, based on M2.2 closure `8070cec701f21dfe4fd46322a50e8d938a7d299a`. M2.3 remains open: no real personal-gallery workload, partial-access revocation race, or screen-wake test was performed. No real-gallery latency or battery effect is claimed.

## Implementation

- MediaStore rows now carry `GENERATION_MODIFIED` and `DATE_MODIFIED` metadata into `LatestPhoto`.
- `LatestPhotoReader` uses a process-local access-ordered LRU, capped at 2 MiB. Keys include the content URI, media ID, generation, modified time, and requested thumbnail size.
- Only versioned thumbnails up to 640 px are cacheable. The 1080 px activity image remains uncached. Entries are not written to disk.
- The cache stores a separate bitmap copy and returns caller-owned bitmaps, preserving the existing renderer and recycle ownership.
- Entries are cleared when photo access is absent or revoked, a MediaStore security failure occurs, or the permission request returns. An invalidation generation prevents an in-flight decode from repopulating the cache after it was cleared.
- Hit/miss/eviction counters are enabled only by the isolated M0Bench diagnostic path.
- Manual shuffle selection, decode-failure behavior, empty-gallery placeholder behavior, and widget publication logic were not changed.

## Correctness follow-up

- Cache keys now also include MediaStore volume name and database version. A volume/version/generation snapshot is captured before and after a recent-pool query; the saved pool token is reusable only when those snapshots match.
- Access is classified conservatively. Partial/selected-photo access always performs a fresh recent-pool query; a cached bitmap is used only after querying that exact MediaStore URI and matching its volume, version, generation, and modified time. This accommodates selected-photo changes even while selected-photo permission remains granted.
- A decoded MediaStore bitmap is revalidated before it can be returned and again before Polaroid widget publication. If access, item metadata, or cache generation changes while decoding, the caller-owned decoded bitmap is recycled and the result is rejected. Invalid entries are evicted; cache entries remain process-only.
- On a fresh stable pool query, cache entries outside the eligible 80-item pool, or with changed item metadata, are evicted. Running-low/critical and background memory-trim callbacks clear the cache; the UI-hidden callback alone does not.
- Non-shuffle restoration first attempts a single-item lookup only when the previously selected item was in a saved recent-pool snapshot and the current access is full and the MediaStore volume/version/generation snapshot is unchanged. Any mismatch or missing item falls back to a fresh recent-pool query, preserving screenshot exclusion and top-80 eligibility. A provider/security failure is reported separately from an empty gallery, so transient failures preserve the last displayed widget image.
- If restoring the selected item fails thumbnail decoding, the implementation makes one fresh pool query and tries up to two alternate eligible items. No photo content is persisted outside the existing widget/launcher RemoteViews state; the thumbnail cache is memory-only.
- Synthetic M0Bench fixtures carry explicit synthetic volume/database-version metadata so cache-key behavior remains deterministic. No gallery permission is requested or granted by this work.

Android documents that MediaStore generation numbers can reset when its database version changes, and that partial photo access can change independently of the permission grant. The implementation follows those contracts: [MediaStore API](https://developer.android.com/reference/android/provider/MediaStore) and [selected photo access](https://developer.android.com/about/versions/14/changes/partial-photo-video-access). These contracts do not establish the behavior of this code on every HyperOS photo provider; real MediaStore validation remains open.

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

- The follow-up verification run of `:app:testDebugUnitTest`, `:app:assembleM0Bench`, and `:app:lintM0Bench` passed: 122 unit tests, 0 failures/errors; optimized M0Bench APK assembled; lint reported 0 errors. The lint warning count includes pre-existing project suggestions and target-SDK/dependency notices.
- The rebuilt M0Bench APK was installed in place only after its signer matched the installed benchmark package. The isolated 48 MP PNG cache diagnostic then reported 9 hits, 1 miss, 0 evictions, and 852,800 retained bytes (under the 2 MiB cap). Its result explicitly states `personalMediaAccessed=false` and `widgetPublicationPerformed=false`.
- On-device synthetic smoke before the final copied-allocation guard (2026-12-01): APK SHA-256 `502983113611BC9B818AAE3B65F66F46DF449D176E6676CDB59F3CE3A7CBF179`; synthetic 48 MP PNG first request 1,452.6 ms, nine warm requests median 1.10 ms (maximum 2.14 ms), 9 hits/1 miss, 852,800 retained bytes. This is a single smoke run with synthetic content, not a matched performance comparison.
- The final source after adding the retained-copy allocation check built as APK SHA-256 `37F7455CB8A9509E2211B2F27FD8EEFBC0909732605F6345B977D3F0C52BD067`, with the same signing certificate. The phone disconnected from ADB before that final APK could be installed; therefore, this final small guard has build/test/lint verification but not an on-device run. The previously installed M0Bench APK and its 11 widget instances were not changed by the failed install attempt.
- After installation, `dumpsys appwidget` still reported 11 hosted `app.nimbule.m0bench` widget instances. `app.nimbule.debug` remained version `0.9.20-debug`, version code 52, minSdk 31, with its prior last-update time unchanged; no daily-app install, uninstall, data clear, or permission grant was performed.
- The isolated test exercises the synthetic content provider, not the MediaStore cache-validation path. No actual-gallery query, partial-photo revocation, widget visual state, or battery behavior was tested.
- `git diff --check`: rerun before commit.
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
