# M4 Production Audit

**Audit branch:** `m4/release-audit`  
**Audited source:** `f9659c0` plus the manifest hardening in this branch  
**Audit date:** 2026-12-03  
**Status:** Source/build audit in progress; no release installation or daily-app migration performed.

## Executive summary

The production source and release variants build successfully, and the focused export-surface changes in this branch passed the same build/lint verification. No confirmed critical runtime, privacy or security defect was found in this pass. The primary release blocker is identity/signing: the installed daily package is `app.nimbule.debug`, its signer differs from the locally rebuilt debug APK, and the production release variant is `app.nimbule` and unsigned. Updating the daily app safely is therefore not currently possible from the available artifacts.

This audit is a code and build review, not final device acceptance. It does not claim battery savings, full widget correctness, absence of memory leaks, or successful migration. Unplugged testing remains explicitly deferred.

## Scope and evidence

- Enumerated 91 production Kotlin files and scanned the source tree for lifecycle scopes, exported components, pending intents, network, storage, logging and background-work APIs. Manually reviewed the high-risk manifests and MediaSession/artwork, notification-listener and background scheduling call paths.
- Traced activity and receiver call sites for the manifest changes; reviewed MediaSession artwork network input and widget-placement lookup behavior.
- Ran the strict dependency-verification build and fresh unit-test/lint/APK checks recorded below.
- The installed daily APK was copied locally under ignored `captures/m4/audit/` for signer inspection. It was not installed, replaced, cleared, or included in this commit.

## Findings

### BLOCKER — Safe daily-app upgrade cannot be established with available signing material

The installed daily app is `app.nimbule.debug`. Its signer SHA-256 is `b7421676be799b23b4825638f1766c20f4a77d5440abb10d1a15f2b7050d8470`. The current locally built debug APK has signer SHA-256 `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`. Android will reject an in-place update signed by the latter. The production release is configured as `app.nimbule` and the generated release artifact is unsigned (`app/build.gradle.kts:14-40`).

**Required before daily migration:** recover the private signing key that matches the installed app and define the intended package/version migration. If the matching key is unavailable, prepare an explicit side-by-side migration and widget/data recreation plan. Do not attempt an in-place install, uninstall, or package replacement until the owner accepts that plan. The audit build was not installed.

### HIGH — Exported launcher accepted wallpaper-changing extras (fixed)

`MainActivity` must remain exported for the launcher, but it previously honored `apply_wallpaper_file`, `apply_wallpaper` and `demo_hour` extras in `onCreate()`/`onNewIntent()`. There were no in-repository callers. Any app able to explicitly start the launcher could request a system wallpaper change, including asking Nimbule to decode an attacker-chosen path using Nimbule's own file/media permissions. The file-path helper was only reachable through that intent path.

**Fix:** removed the unused extra handler, its constants, `NimbuleWallpaper.applyFile()` and the now-unused demo-hour override. The normal wallpaper picker and scheduled day-part wallpaper application remain available through their in-app code paths. No wallpaper was changed during this audit. The merged launcher remains exported only for its normal launcher entry point. This source fix is included in the follow-up audit commit and is covered by the final build/test verification below.

### MEDIUM — MediaSession artwork URIs are network-controlled input

`MusicSessionReader` reads artwork URIs supplied by active media sessions, and `MusicArtLoader` downloads `http`/`https` URLs with redirects enabled (`MusicSessionReader.kt:111-136`; `MusicArtLoader.kt:135-164`). The loader applies 4-second connect/read timeouts and a 16 MiB encoded-input limit, but accepts arbitrary HTTPS hosts and follows redirects. This is a review concern because a separate media app can supply the metadata URI. No credential headers are attached, and target API 36 uses Android's default cleartext-deny policy; this review did not reproduce an exploit or prove a privacy leak.

**Recommendation:** preserve HTTPS artwork support, but define an explicit redirect/destination policy and test it before a public release. Keep the existing encoded-size limit; it is not a peak-memory limit because stream-buffer growth, byte copies and decoder allocations add temporary memory.

### LOW — Unused widget-placement helper suppresses lookup failures

`WidgetPlacements.hasDedicatedMusicWidget()` catches every `Exception` and returns `false` (`WidgetPlacements.kt:8-17`). A search found no production call sites, so there is no current behavior impact. If reused, a Glance enumeration failure would be indistinguishable from a confirmed empty placement and could choose the wrong music-context behavior.

**Recommendation:** remove the unused helper or represent lookup failure separately before introducing a caller. No change was made because there is no active call path to fix.

### LOW — No repository CI workflow is configured

The repository has no `.github/workflows` directory. The project has local unit tests, Android lint and variant builds, but this audit found no automated GitHub check enforcing them on pushes or pull requests.

**Recommendation:** add a small CI workflow when release workflow ownership is decided; run unit tests, lint and release/M0Bench assembly without storing signing secrets in CI unless a signed artifact is explicitly required.

### ANR/static responsiveness review — no ANR defect established

Android invokes ordinary manifest `BroadcastReceiver.onReceive()` on the process main thread unless a different scheduler is supplied. `BusLineReceiver.onUpdate()` and `BusLineCycleReceiver.onReceive()` call `BusLineFastPush.show()` synchronously (`BusLineWidget.kt:19-22, 56-80`). That method holds `publicationLock` while it obtains widget options, renders a bounded Canvas bitmap, and calls `AppWidgetManager.updateAppWidget()` (`BusLineFastPush.kt:38-125`). The dynamically registered clock screen receiver also uses the default main-thread scheduler and calls the same Bus publisher during screen-on (`ScallopClockWidget.kt:163-186`).

This is a real main-thread responsiveness candidate, but not a demonstrated ANR: recorded Bus update-call measurements are on the order of tens of milliseconds (historical median 25.6 ms, p95 82.7 ms); no receiver timeout or ANR was observed. Treat it as a possible frame/input delay and retain it for focused responsiveness validation. Do not move this publication to a new async architecture without evidence; route ordering, process lifetime and completion semantics would need to remain correct.

Other main-thread candidates were dismissed where their call path uses an IO/Default scope or where the work is a short bounded platform call. Photo queries/decodes run on the Polaroid executor; artwork/session work is scheduled through MusicPublisher or listener IO scope; weather and calendar network work runs in workers/IO; wallpaper decode/apply work uses `Dispatchers.IO`. No off-main attached-View mutation or explicit blocking wait was found in the reviewed paths.

### INFORMATIONAL — Current lint and packaging warnings

The successful lint SARIF contained 55 findings: 50 `UseKtx` suggestions, two dependency-version notices, two newer-version notices and one target-API notice for target SDK 36. There were no lint errors. The warnings do not by themselves justify cosmetic churn or a target-SDK change; review target behavior changes before raising it.

R8 reported that `libandroidx.graphics.path.so` and `libdatastore_shared_counter.so` could not be stripped and were packaged as-is. Release assembly still succeeded. Track APK composition and native-library contents in release preparation; no native code was added in this audit.

## Change made in this audit branch

Three components without external integration or intent-filter entry points were made non-exported in `app/src/main/AndroidManifest.xml`:

- `Bus165Activity` and `PolaroidActivity` are launched through explicit in-app intents.
- `WallpaperDayPartReceiver` handles `BOOT_COMPLETED`; Android documents `android:exported` as controlling reception from non-system external sources, so a non-exported receiver remains appropriate for this system broadcast.

The launcher activity, app-widget providers, Bluetooth context receiver and notification-listener service remain exported where platform/launcher integration requires it. The M0Bench diagnostics activity is in the benchmark-only manifest and protected by `android.permission.DUMP`; the synthetic photo provider is not exported.

The notification-listener service now unregisters MediaSession callbacks and cancels its IO coroutine scope in `onDestroy()` (`WhatsAppNotificationListener.kt`). This closes its owned asynchronous work when Android destroys the service; ordinary listener disconnection still unregisters callbacks and retains the existing alarm-cancellation behavior.

The launcher wallpaper-extra removal described above also removes the only `applyFile()` call site; the remaining wallpaper changes originate in the app's curated picker or the explicit day-part scheduler.

Additional source checks found that widget click `PendingIntent`s use `FLAG_IMMUTABLE`, internal receivers are explicitly targeted, backup is disabled, and production `M1Trace` collection is gated to the isolated `app.nimbule.m0bench` package plus an active system trace. The release DEX package listing contains no M0Bench diagnostics package. No explicit wake locks, foreground service, WebView, or JavaScript bridge were found.

WhatsApp preview sender/body are stored in the app's private DataStore and cleared when the active preview disappears (`WhatsAppRepository.kt`). The notification-listener access is user-enabled and protected by `BIND_NOTIFICATION_LISTENER_SERVICE`; release review should keep the notification preview disclosure consistent with that behavior.

References: [Android activity manifest element](https://developer.android.com/guide/topics/manifest/activity-element), [Android receiver manifest element](https://developer.android.com/guide/topics/manifest/receiver-element), [BroadcastReceiver thread and execution behavior](https://developer.android.com/reference/android/content/BroadcastReceiver), [Android cleartext traffic defaults](https://developer.android.com/privacy-and-security/security-config).

## Verification recorded

Command (run after the notification-listener lifecycle cleanup):

```powershell
.\gradlew.bat --dependency-verification=strict :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:lintM0Bench :app:assembleDebug :app:assembleRelease :app:assembleM0Bench
```

Result: `BUILD SUCCESSFUL` in 6m 43s; 154 actionable tasks (46 executed, 108 up-to-date). `testDebugUnitTest` executed 143 tests with zero failures/errors. Debug, Release and M0Bench lint and APK assembly completed; strict dependency verification passed. A source search confirmed the removed external wallpaper/demo extras and `applyFile()` have no remaining references. `git diff --check` is clean.

Artifacts: release APK assembled unsigned at 12,251,631 bytes, SHA-256 `3183103E99198CAEB0178055398F7F7E7EB33B33E7DBC15DC99DE1054D853274`; debug and M0Bench APKs assembled. The production release package ID is `app.nimbule`, daily debug package ID is `app.nimbule.debug`, and M0Bench is `app.nimbule.m0bench`. The merged release manifest confirms `Bus165Activity`, `PolaroidActivity` and `WallpaperDayPartReceiver` are not exported. The release DEX package listing contains no M0Bench diagnostics package. No artifact from this audit was installed on the phone.

Dependency locking is enabled and lockfiles are present (`app/gradle.lockfile`, `settings-gradle.lockfile`); Gradle dependency verification has checksums, while signature verification is disabled in `gradle/verification-metadata.xml`. This provides artifact-integrity checking against the checked-in checksums, not publisher-signature verification.

## Open release gates

1. Resolve the signing/package migration plan before touching the installed daily app.
2. Finish focused launcher-visible checks for the remaining widget behaviors and real media controls; synthetic session checks do not establish launcher-visible completion.
3. Keep screen-wake reliability and unplugged battery comparison open. No battery improvement is claimed.
4. Perform a final permission/data-retention review and verify backup/export behavior against the intended product policy before release.
5. Keep `main` and the daily application unchanged until the owner accepts the release/migration plan.
