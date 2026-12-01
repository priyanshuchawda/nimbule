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
- `MainActivity.onResume()` clears process thumbnail entries and revalidates the saved photo's exact MediaStore URI. A confirmed inaccessible/deleted saved item requests a Polaroid-only refresh; transient provider errors do not masquerade as revocation. This follows Android's recommendation to refresh selected-photo access on resume. It does not guarantee the launcher clears an old RemoteViews image when the app never resumes or the process cannot run.
- On a fresh stable pool query, cache entries outside the eligible 80-item pool, or with changed item metadata, are evicted. On Android 14+ the process uses the supported `TRIM_MEMORY_BACKGROUND` callback to clear the cache; it does not rely on legacy running-low/critical callbacks, and UI-hidden alone does not clear the cache. See [ComponentCallbacks2](https://developer.android.com/reference/android/content/ComponentCallbacks2).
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

- `:app:testDebugUnitTest`, `:app:assembleM0Bench`, and `:app:lintM0Bench` passed: 122 unit tests, 0 failures/errors; optimized M0Bench APK assembled; lint reported 0 errors and 54 warnings.
- Final APK after the retained-copy allocation check was installed in place only after certificate verification. APK SHA-256: `37F7455CB8A9509E2211B2F27FD8EEFBC0909732605F6345B977D3F0C52BD067`; signing certificate SHA-256: `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`.
- The final synthetic 48 MP PNG smoke recorded a 2,034.3 ms cold request, nine warm requests with 0.65 ms median (1.93 ms maximum), 9 hits/1 miss, 0 evictions, and 852,800 retained bytes. It explicitly reports `personalMediaAccessed=false` and `widgetPublicationPerformed=false`. This is one smoke run, not a matched performance comparison.
- After the final install, `dumpsys appwidget` reported 11 hosted `app.nimbule.m0bench` instances. `app.nimbule.debug` remained version `0.9.20-debug`, version code 52, minSdk 31, last update `2026-09-13 00:19:42`; no daily-app install, uninstall, data clear, or permission grant was performed.
- The synthetic-cache smoke uses the app-private content provider, not MediaStore. No partial-photo revocation, widget visual state, or battery behavior was tested in that earlier run.
- `git diff --check` passed before the final evidence update.

## Remaining M2.3 work

1. Measure whether the real MediaStore path receives repeat requests for an unchanged photo; this requires a supervised test with photo access and is intentionally not inferred from fixtures.
2. Consider avoiding the recent-gallery query on a non-shuffle restore when the saved photo can be revalidated safely. Preserve fallback behavior for deletion, modification, transient query errors, and partial-photo permission changes.
3. Keep photo-wake semantics unchanged; one resident and one naturally absent-process cycle are measured, but cached-process coverage and a larger 30-cycle reliability sample remain open.
4. App-side publication after fixture modification/deletion and partial-access shuffle is verified. Visible provider attribution, permission-loss visual state, and multiple-widget size behavior remain open.
5. Reassess the 2 MiB tradeoff with real MediaStore bitmap sizes and app PSS before changing the cap.

No battery savings, real-gallery latency improvement, or screen-wake reliability improvement is claimed.

## Current-device follow-up, 2026-12-01

- Added a separate `mediafixture` debug app with no media permission. It creates, modifies, and deletes only three deterministic images under `Pictures/NimbuleM23Fixtures/`; its exported shell-invoked activity is protected by `android.permission.DUMP`.
- Added an M0Bench diagnostic that selects only the generated filename prefix in that dedicated relative path, calls the production `LatestPhotoReader.thumbnail()` with each actual MediaStore URI, and reports cold/warm time, metadata-validation query count, cache hits/misses and retained bytes. A separate diagnostic action can shuffle from the OS-selected synthetic set and records terminal outcomes plus saved fixture IDs. It never enumerates or reports unrelated gallery content.
- Added benchmark-gated MediaStore query counting, a volume-plus-ID photo identity helper and a test for equal numeric IDs on different volumes. `MainActivity.onResume()` handles confirmed access loss without treating a provider error as revocation. Updated cache trimming to use Android's `TRIM_MEMORY_BACKGROUND` callback, while preserving the cache on `TRIM_MEMORY_UI_HIDDEN`.
- Build verification passed: `:mediafixture:assembleDebug`, `:app:assembleM0Bench`, `:app:testDebugUnitTest`, and `:app:lintM0Bench`; 123 unit tests passed, and M0Bench lint reported 0 errors / 55 warnings. `git diff --check` passed.
- At the time of this initial snapshot, physical MediaStore testing had not run: ADB returned `INSTALL_FAILED_USER_RESTRICTED` for the fixture APK and no photo permission was changed. See the follow-up below for the later owner-approved install and test.
- Local candidate artifact SHA-256: M0Bench `370992E0571F9230716C9573637FFB7D6C64510E49987476AAA578D08BEB469D`; fixture helper `1450F179D17DD8D330BCBB43D3A7BECDF0142B6663CC31F5744B16A91A9CE55A`. Neither APK is committed to Git.
- Device snapshot: Android 16/API 36; M0Bench `READ_MEDIA_IMAGES` and `READ_MEDIA_VISUAL_USER_SELECTED` AppOps were `ignore`; screen asleep, USB-powered, battery 63%, temperature 30.0°C. These conditions are unsuitable for discharge measurement. No battery result or wake-reliability result is claimed.
- The daily app was not installed, removed, or cleared. No permission was changed and no widget placement was modified.

This was the initial device state; later follow-up is recorded below.

## Owner-approved MediaStore validation, 2026-12-01

- The owner approved the installer and photo access for the isolated M0Bench package. `READ_MEDIA_IMAGES` and `READ_MEDIA_VISUAL_USER_SELECTED` were granted to `app.nimbule.m0bench`; the daily `app.nimbule.debug` package was not changed. The installed M0Bench signer remained the previously verified certificate. Candidate artifact SHA-256 after the fixture-only guard: `141B5DE47F04F7204977F7BA7AD5D65F3FBCC723C03FDA72D6A931F4DF128241`.
- Installed a benchmark-only query guard before exercising shuffle. While enabled, production `LatestPhotoReader.queryRecent()` restricts `app.nimbule.m0bench` to `DISPLAY_NAME LIKE 'NimbuleM23Synthetic_%'`, `RELATIVE_PATH = 'Pictures/NimbuleM23Fixtures/'`, and `IS_PENDING = 0`. Its active state is volatile and can only be changed by the isolated M0Bench package; the opt-in is stored in M0Bench preferences so process restart preserves the fixture restriction. Production behavior is unchanged. Thus the granted broad permission did not result in a broad gallery query in these runs.
- The real MediaStore selection found 3 fixture rows in 341.8 ms and performed 12 counted item-validation queries across the three calls. For 384 px thumbnails, the measured cold/warm request pairs were: image IDs 40443: 106.6/36.0 ms; 40444: 38.8/15.4 ms; 40445: 32.4/19.2 ms. Results include production metadata revalidation and `ContentResolver.loadThumbnail`; the warm path still costs 15–36 ms on this run, so the synthetic-provider sub-millisecond hit results do not represent the full MediaStore path. Each returned caller bitmap was 600×450 / 1,080,000 allocation bytes. Three cache misses and three hits retained 1,080,000 bytes; no evictions. One device run, not a latency distribution.
- A fixture-only MediaStore shuffle then completed 3/3 requests with `PUBLISHED_SUCCESSFULLY`, selecting distinct fixture IDs 40445 → 40443 → 40444. The benchmark query filter was enabled for the entire operation; no personal media was queried or published. This verifies the application-side publication outcome and saved synthetic identity changes, not visible launcher presentation. The captured home screen showed the daily-widget page, not the M0Bench Polaroid, so visual correctness remains unverified.
- The newly built M0Bench APK installed in place (`adb install -r` succeeded); daily package version remains `0.9.20-debug` / version code 52 and was not installed, uninstalled, or cleared. Benchmark provider registrations were visible after the update; the exact instance count was not re-sampled. The M0Bench package had the owner-approved photo permission grant during the test; no permission was changed for the daily app.
- Re-ran `:app:testDebugUnitTest :app:assembleM0Bench :app:lintM0Bench --no-daemon`: build succeeded, 123 unit tests passed with 0 failures/errors, and M0Bench lint reported 0 errors / 55 warnings. `git diff --check` passed. ADB disconnected after the tests, so exact widget-instance counts and current permission state were not re-sampled afterward.
- This does not test selected-photo-only access, permission revocation, media modification/deletion, wake behavior, battery use, or real-gallery performance. Do not interpret the three fixture measurements as typical gallery latency.

## Extended current-device validation, 2026-12-01

- The isolated M0Bench query guard is persistent across process restarts. While enabled, `LatestPhotoReader.queryRecent()` applies the generated-name prefix, dedicated fixture path, and `IS_PENDING = 0` predicate. The saved-photo restore and foreground access revalidation paths also avoid looking up a saved non-fixture ID while the guard is enabled. Benchmark logs record only `fixtureOnly=true/false`; they do not log media names, URIs, or message content. After testing, the guard was returned to its original off setting; Android photo access remains at **Always allow all**.
- Installed M0Bench artifact SHA-256: `F631EAE4096E7C8A8823678A7CA837E0DF3BD7E6291628D26CBACD4E7156B8E1`. In-place update succeeded. M0Bench retained 11 hosted widget instances. The daily `app.nimbule.debug` remains version `0.9.20-debug`, version code 52, last update `2026-09-13 00:19:42`; it was not installed, uninstalled, or cleared.
- Resident-process wake test: PID 27916 received `SCREEN_OFF`, `SCREEN_ON`, and, after normal owner unlock, `USER_PRESENT`; Polaroid logged `shuffle_requested` followed by `PUBLISHED_SUCCESSFULLY`. M0Bench's saved fixture identity changed from 40443 to 40445. This verifies receiver delivery and application publication with a resident process. Home-screen screenshots did not provide reliable provider attribution, so launcher-visible correctness is not claimed.
- Naturally absent-process test: M0Bench had no PID before the screen cycle, remained absent after waking, and produced no M0Bench screen-receiver event. It was not force-stopped. A subsequent direct manual shuffle cold-started the app and succeeded with fixture ID 40461. The cold-start trace logged `fixtureOnly=true`; no personal-gallery query was observed. This confirms the documented limitation that a dynamic receiver cannot refresh when its process is absent.
- Fixture modification test: the fixture helper modified the generated first image (MediaStore generation 237346). Non-shuffle restore published successfully and retained identity 40443; the operation counted 4 MediaStore item queries, 1 thumbnail cache miss, and retained 1,080,000 bytes. This confirms successful restoration after a modification; the one run is not a cache-hit-rate or latency distribution.
- Fixture deletion test: the helper deleted exactly its 3 tracked synthetic rows. The production restore path published `PUBLISHED_EMPTY_PLACEHOLDER`, cleared the saved identity, and counted one fixture-scoped query. Three new synthetic images were then created and fixture-only shuffle succeeded.
- Partial-photo permission test: Settings changed only M0Bench from full access to limited access; Android reported `READ_MEDIA_IMAGES` denied and `READ_MEDIA_VISUAL_USER_SELECTED` granted. The fixture query returned exactly 3 selected synthetic images and no unrelated media. At 384 px, cold/warm request pairs were 33.1/14.1 ms, 20.8/10.5 ms, and 18.8/9.4 ms; query time was 22.0 ms, 12 item-validation queries were counted, and the cache retained 1,080,000 bytes. Three of three fixture shuffles published successfully with distinct IDs 40460, 40462, and 40461.
- As requested, M0Bench was restored to **Always allow all** after the partial-access test. Final checks showed `READ_MEDIA_IMAGES` granted and AppOps `allow`; the daily app permission was not changed. The fixture-only guard was returned to its original off setting.
- Cleanup then removed the three generated test images (`FIXTURE_DELETED count=3`) and the fixture-scoped restore published `PUBLISHED_EMPTY_PLACEHOLDER`, clearing the saved synthetic identity. The fixture-only guard was disabled again afterward. The final host inventory still showed all 11 M0Bench widget instances.
- On the final source state, `:app:testDebugUnitTest :app:assembleM0Bench :app:lintM0Bench --no-daemon` succeeded; 123 unit tests passed with no failures/errors, M0Bench lint had 0 errors / 55 warnings, and `git diff --check` passed. Battery, personal-gallery behavior, full 30-cycle wake reliability, and launcher-visible provider attribution remain unmeasured.
