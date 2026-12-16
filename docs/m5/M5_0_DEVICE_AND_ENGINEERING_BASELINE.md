# M5.0 — Device and engineering baseline

**Captured:** 2026-12-16 (Asia/Kolkata)

**Repository:** `main` at `749368848c999da0927b853678310fc18e5c4c4d`

**Scope:** read-only device/repository investigation and local build/test baseline. No production source was changed, no app was installed or launched, and no device settings, wallpaper, app data, logs, or battery statistics were changed.

## Executive summary

- The only installed Nimbule package is `app.nimbule.debug`, version `0.9.24-debug` / code 56. It is debuggable and owns the active Nimbule widget instances.
- The installed APK was pulled read-only and byte-compared with the local debug APK: SHA-256 `2E24C6B3363F8B4338A17726F5914635932389D791159BB6650C32EACF0FFD90`. Both have signing certificate SHA-256 `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`. Debug builds can update this install in place; no release signing workflow is required for the ongoing debug cycle.
- Device exit history contains 14 `LOW_MEMORY` terminations among 16 retained Nimbule exits, plus one user-requested exit and one HyperOS system cleanup. This is OS-reported process exit history, not evidence of a crash or ANR. The app process was not running during the memory snapshot.
- A fresh app/benchmark launch is unsafe for this read-only milestone: `NimbuleApp.onCreate()` can reconcile wallpaper state, and the first-run `pinSunsetDefault()` path leads to `WallpaperDayPartEngine.applyPartNow()` and `WallpaperManager.setBitmap()`. No launch or benchmark was run.
- Debug unit tests passed (186 tests, freshly rerun), debug lint passed, and the Metro GTFS compiler Python suite passed (11 tests). Debug APK assembly succeeded as up-to-date. Bus preview compiled. The optional R8 `m0Bench` assembly was stopped while minification remained CPU/memory intensive. The existing unsigned release APK is stale and was not treated as a current release build.
- Before this report was added, the project tree was clean on `main` and aligned with `origin/main`. This report is the only intended tracked change.

## 1. Repository, toolchain and supplied research

The supplied research report is pinned to commit `7493688`, version `0.9.24` (56), matching the current local and remote `main`. The supplied transit CSV has 1,047 rows: 154 unique Bus intended matches, 98 Bus rows requiring boarding-point verification, 9 Bus list-only rows, and 393 Metro intended-match rows plus 393 Metro no-intended-match rows. The Metro audit is a candidate comparison, not runtime proof or a transit source of truth. No schedule data was edited.

Repository status before this report: branch `main`, no staged or unstaged changes, ahead/behind `origin/main` = 0/0. The repository includes modules `:app`, `:macrobenchmark`, and `:mediafixture`; local/remote feature branches and a separate metro-map worktree exist. They were not changed.

| Item | Verified value |
|---|---|
| App version | `0.9.24` / code 56; debug suffix `-debug` |
| Min / target SDK | 36 / 36 |
| Compile SDK | 37.1 |
| AGP / Kotlin | 9.5.3 / 2.4.21 |
| Compose BOM / Glance | 2026.12.00 / 1.2.0 |
| WorkManager / Coroutines | 2.12.0 / 1.11.0 |
| Java compile target / Kotlin JVM target | 21 / 21 |
| Kotlin toolchain / Gradle runtime | JDK 25 / Temurin 25.0.5.1 |
| Gradle wrapper distribution | 9.9.3 binary distribution |
| Android SDK / Build Tools | `C:\Android`; Build Tools 35.0.0, 36.0.0, 36.1.0; platforms 36, 36.1 and 37.1 |
| ADB | 37.0.3 |

The wrapper distribution checksum is pinned in `gradle-wrapper.properties` and matches Gradle’s published SHA-256 for the 9.9.3 binary distribution: `4f2135b741f272acc88c168a52202a0a63fceee0cd61ee753da79694cd2b1e4b`. `gradlew.bat --version` ran successfully and reported Gradle 9.9.3 on JDK 25. The committed wrapper JAR hash is `497C8C2A7E5031F6AA847F88104AA80A93532EC32EE17BDB8D1D2F67A194A9C7`; Gradle’s official checksum list recognizes it as an officially published wrapper JAR, but it is older than the 9.9.3 distribution. It is not an unknown or modified binary; aligning it to the current wrapper on a later Gradle maintenance change is reasonable.

### Wrapper security review

Gradle 9.9.4, released 2026-12-10, fixes a critical Kotlin DSL plugin-accessor issue and a high-severity `includeModule` repository-filter issue, along with other security updates. The critical issue applies to builds using precompiled Kotlin DSL script plugins in `buildSrc` or included builds where third-party JARs are on the compile classpath. This repository has no `buildSrc` or included builds and uses ordinary project Kotlin build scripts. The source search found no `includeModule` filter. Therefore those two newly announced exploit conditions are not present in the checked build structure. This is a scoped applicability finding, not a general claim that old build tools are risk-free. Gradle itself recommends upgrading to 9.9.4; no upgrade was made because this milestone forbids dependency/toolchain changes. See [Gradle 9.9.4 notes](https://docs.gradle.org/9.9.4/release-notes.html), [the Kotlin DSL advisory](https://github.com/gradle/gradle/security/advisories/GHSA-586q-8676-p43g), and [official release checksums](https://gradle.org/release-checksums/).

## 2. Physical device

ADB serial was `1431df87`; model `2406ERN9CI`, product/codename `breeze`, SoC `SM4450`, Android 16 / API 36, security patch `2026-10-01`, HyperOS `OS3.0` (additional device build property `V816`). Bootloader is locked and verified boot state is green. ABI is `arm64-v8a` (also advertises `armeabi-v7a` and `armeabi`).

| Capability | Snapshot |
|---|---|
| Display | 1080 × 2460 px, density 440 dpi |
| Display modes | 120, 90, 60, 50, 48, 45, 40 and 30 Hz modes declared; 60 Hz active in the captured state |
| CPU topology | CPUs 0–7 present and online |
| Memory | 5,531,140 kB total; 1,667,984 kB available at capture |
| Swap | 6,291,452 kB total; 4,286,332 kB free; `/proc/swaps` access denied |
| Graphics | SurfaceFlinger reports Qualcomm Adreno 613, OpenGL ES 3.2. Android declares Vulkan 1.1 / compute feature support; this verifies declaration, not app-level Vulkan execution |
| Launcher | `com.miui.home`, version `RELEASE-6.01.05.2343-04281643` |
| Power / thermal | Battery Saver off; USB-powered, 72%, 34.0°C, thermal status 0 (normal) at collection |
| Perfetto | Available data sources include ftrace, process stats, SurfaceFlinger frame timeline/layers, and GPU memory. Availability does not establish permission or useful counters for every trace |
| Xiaomi-related properties | `notification_focus_protocol=3`, `persist.sys.feature.island=1`; properties alone do not establish user-visible or app-accessible behavior |

The active power/battery readings are a single snapshot. Nimbule’s process was not running, so current process PSS/RSS and CPU utilization could not be measured. AI-related package-name matches were not used to infer runtime/API capability.

## 3. Installed Nimbule package, widgets and update path

Only `app.nimbule.debug` was found among Nimbule packages. Its `firstInstallTime` and `lastUpdateTime` are both `2026-12-13 12:35:28`; flags include `DEBUGGABLE`; version is `0.9.24-debug` / code 56. The package has six registered providers with active widget instances: bus, rich music, Smart Glance (`NowWidget`), photo, scallop clock and weather. The inspection counted provider references only and did not read widget content.

Notification listener authorization is enabled for Nimbule’s WhatsApp listener component, and `dumpsys notification` showed it connected. `POST_NOTIFICATIONS` runtime permission is denied; this is separate from notification-listener access. No notification text, conversation, contact, or media content was read or retained.

**Safe debug update path:** build the debug variant and use `adb install -r` with `app/build/outputs/apk/debug/app-debug.apk` only after reviewing a specific change. Its application ID and signer match the installed app. No install was performed in M5.0. Do not use the unsigned release output for an update. Widgets and settings currently belong to the debug package.

## 4. Signing finding (debug workflow only)

The installed base APK was pulled from the device without installation changes. Its SHA-256 exactly equals the local debug APK hash (`2E24C6…FFD90`), and the full signer certificate digest is identical in both: `b181e608…e1d41`. This confirms a compatible in-place debug update path. The daily install does not need to be migrated to a signed release for the present development cycle. No release keystore/password was opened or used; no new key, signing lineage, uninstall, or bypass was attempted.

## 5. Wallpaper / benchmark isolation (blocking for app launch)

Source inspection confirms a real global side effect. `NimbuleApp.onCreate()` launches a coroutine that calls `WallpaperScheduleStore.pinSunsetDefault()`. On an uninitialized store that method persists the one-shot pinned-Sunset flag and returns `true`; the caller then invokes `WallpaperDayPartEngine.applyPartNow()`. The wallpaper engine calls `NimbuleWallpaper.apply()`, which decodes the bundled asset and calls `WallpaperManager.setBitmap()`. The build variants have distinct package IDs but no inspected wallpaper-writer guard. A new benchmark/preview package therefore has isolated app storage but can still change the shared system wallpaper on first launch.

No benchmark APK was installed or launched, and the daily app was not opened for this baseline. **M5.1 recommendation:** introduce an injectable wallpaper side-effect boundary or variant policy; make benchmark/preview use a no-op writer; keep read-only state reconciliation separate from global wallpaper mutation; require explicit user action in variants where side effects are not the expected test target. Persist applied state only after a successful system operation. Add a deterministic test that fresh benchmark initialization never calls the writer. This is a recommendation only; no source changes were made.

## 6. Runtime health and limitations

`dumpsys activity exit-info` retained 16 exits for the debug package: 14 `LOW_MEMORY`, one `USER REQUESTED`, and one `OTHER KILLS BY SYSTEM` (HyperOS description `SwipeUpClean`). Recent low-memory exits occurred repeatedly on 2026-12-16; historical RSS values in this API are roughly 148–182 MB for the displayed process records, but they are not current memory measurements. The user-requested and swipe-clean exits are not app failures. No crash or ANR reason appeared in these 16 records. This bounded history does not establish that crashes never occurred.

WorkManager jobs for the app and alarm-manager records exist; this is expected from the periodic calendar/weather and widget scheduling architecture. The snapshot does not establish that every scheduled job ran successfully or quantify wakeups/battery use. App-specific `dumpsys meminfo` was unavailable because no app process was alive. Global batterystats and logs were not reset or cleared.

## 7. User-facing reproduction status

No UI actions were performed because the request disallows changing current app/device state and the wallpaper-on-launch path is unsafe for a fresh launch. Therefore this milestone does **not** claim fresh reproduction or correction of:

- Smart Glance notification arrival, dismissal, ranking, stale cards, or “caught up” state;
- music play/pause, next/previous, shuffle, art, session, or progress interactions;
- Bus/Metro selected departure identity, direction, station matching, or map marker selection.

The supplied Transit Audit CSV is a research candidate matrix, not runtime proof. The rows marked `verify boarding point` and Metro `no intended match` need authoritative timetable/source review and/or a user-approved device scenario. No route data was changed. For these checks, the user must initiate or authorize test input/interaction; a synthetic WhatsApp notification would need explicit test text/content approval.

## 8. Build and test baseline

Commands run after verifying the wrapper and its pinned distribution checksum:

```powershell
.\gradlew.bat --version
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest --rerun-tasks
python scripts/metro/test_compile_metro_gtfs.py
.\gradlew.bat :app:assembleRelease :app:assembleM0Bench :app:assembleBusPreview
```

| Check | Result |
|---|---|
| Gradle wrapper startup | Passed; Gradle 9.9.3 / JDK 25 |
| Debug unit tests | Passed, freshly executed: 186 tests, 0 failures/errors/skips |
| Metro GTFS compiler tests | Passed: 11 tests |
| Debug lint | Passed |
| Debug assemble | Passed as up-to-date; output byte-matches installed APK |
| Bus preview | Compiled and assembled successfully for this source state |
| Release assemble | Gradle reported `UP-TO-DATE`; existing unsigned output is dated Dec 13 and is not claimed as a fresh build of this baseline |
| M0Bench assemble | Partial only; manifest/resource/Kotlin compile progressed, but local R8 minification was CPU- and memory-intensive. The task was interrupted; no benchmark was installed or run |
| Instrumentation / macrobenchmark | Not run; fresh app process could change wallpaper |

Compiler warnings during the explicit test rerun: three unnecessary non-null assertions in `PmpmlBusMapActivity.kt` around lines 972, 978 and 989. The preview/benchmark packaging phase also reported two native libraries it could not strip and therefore packaged unchanged. These are warnings, not test failures.

APK hashes and sizes are local evidence only; binaries remain in ignored build output and were not published:

| Variant | Bytes | SHA-256 | State |
|---|---:|---|---|
| Debug | 53,545,578 | `2E24C6B3363F8B4338A17726F5914635932389D791159BB6650C32EACF0FFD90` | Matches installed base APK byte-for-byte |
| Bus preview | 51,456,177 | `C734A2997E6E8CD95D1721AEE2B1FE70C736B00D04E86AEF6A4B24B27436210C` | Built during M5.0; not installed |
| Release unsigned | 13,155,370 | `A70367C18B949C4B477ED069BBFAFDBD2676E8B8EE53688C9046A8A91C549641` | Existing Dec 13 artifact; stale for this baseline |
| M0Bench | 13,111,540 | `9989E8E9DF809DE87D4A448C1D21D1628EBE4AB496C28B4386429B162D356446` | Existing Dec 9 artifact; stale; fresh minification did not finish |

## 9. M5.1 priorities and open evidence

Recommended order for a separate implementation instruction:

1. **Wallpaper side-effect isolation** before any fresh benchmark/preview launch.
2. **Reproduce Smart Glance and music behavior** with user-approved synthetic notification/media scenarios; capture event-driven diagnostics without reading private content.
3. **Transit departure integration**: validate selected trip identity and boarding-stop matching against authoritative schedules; focus on audit rows requiring verification.
4. **Investigate recurring low-memory exits** with controlled memory/exit diagnostics after safe launch policy is fixed; do not infer a leak from exit reason alone.
5. Keep debug as the daily development artifact. Review M5.x changes before installing; do not perform signing migration or publish a release as part of this baseline.

### Missing / not established

- Live reproduction of Glance, music, or transit issues.
- Physical-device macrobenchmark or battery/CPU/GPU energy measurements.
- Current process memory/CPU (the process was not running).
- Fresh release APK build, signed release compatibility, or keystore access.
- Functional Vulkan workloads or actual GPU counter permissions.
- Full contents/meaning of every Metro audit mismatch or source authority for reverse direction.
- Long-run stability or proof that no crash/ANR exists beyond retained exit history.

## 10. Redacted commands used

```powershell
git status --porcelain=v2 --branch
git rev-parse HEAD
git ls-remote origin refs/heads/main
adb devices -l
adb shell getprop ro.product.model
adb shell getprop ro.build.version.sdk
adb shell getprop ro.mi.os.version.name
adb shell wm size
adb shell wm density
adb shell dumpsys package app.nimbule.debug
adb shell dumpsys appwidget
adb shell dumpsys activity exit-info app.nimbule.debug
adb shell dumpsys jobscheduler
adb shell dumpsys thermalservice
adb shell dumpsys battery
adb shell perfetto --query
```

Device outputs were summarized and redacted. No raw logs, traces, screenshots, private notification content, or personal data were added to Git.
