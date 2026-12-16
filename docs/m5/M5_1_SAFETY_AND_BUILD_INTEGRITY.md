# M5.1 — Safety and Build Integrity

Date: 2026-12-16
Branch: `main`
Starting commit: `1728394`
Implementation commits: `c46ddea`, `8278a4f`

## Summary

M5.1 blocks unintended wallpaper writes from first-run initialization and from benchmark/preview variants, limits benchmark permissions, updates the Gradle wrapper to 9.9.4 with both wrapper and distribution checksums, and verifies that the normal debug APK remains compatible with the installed daily debug app.

The phone was not modified. No APK was installed or launched; no wallpaper, app data, permissions, widget placement, or system setting was changed. No release signing key was created or used. Future development and device tests will use the existing debug app and its existing debug signing identity.

## Wallpaper safety

The previous startup path pinned a default sunset wallpaper and applied it during fresh-install initialization. The schedule store could also record a successful application before the wallpaper write had succeeded. This coupled app initialization to a global system side effect.

The fix removes the first-run wallpaper application and centralizes write authorization in `WallpaperMutationPolicy`. A write is allowed only for the daily variants and only for an explicit user selection or an enabled automatic day-part update without a manual override. Benchmark and preview variants have a build-time mutation flag set to false. The benchmark and preview manifests also omit `SET_WALLPAPER`. Automatic updates still require the user's existing opt-in. The wallpaper probe records success only after `WallpaperManager.setBitmap` returns successfully. Explicit selection remains available in the daily app, and its manual-override state is saved only after a successful write.

All system wallpaper writes are routed through the authorized wallpaper API; the asset-writing helper is private. Policy tests cover fresh-install behavior, user selection, the automatic-update opt-in, manual override, and benchmark/preview denial.

## Benchmark isolation

The M0Bench application ID is `app.nimbule.m0bench`, distinct from the daily `app.nimbule.debug`. Its merged manifest omits wallpaper write, calendar, media, location, Bluetooth-connect, notification-posting, exact-alarm, and notification-listener access. The preview variant also omits wallpaper write access. Merged release manifest inspection found no M0Bench-only activity, provider, or package references.

The macrobenchmark APK targets the separate M0Bench package. The existing benchmark sources do not clear daily app data. Benchmark APKs were assembled but not installed or run, so no claim is made about on-device benchmark behavior. Synthetic benchmark inputs remain isolated to the benchmark fixture paths.

## Gradle wrapper and verification

The wrapper now uses Gradle 9.9.4 from the official Gradle distribution service, with `validateDistributionUrl=true` and the official SHA-256 pinned in `gradle-wrapper.properties`:

`b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b`

The wrapper JAR SHA-256 is:

`621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8`

Strict Gradle dependency verification remains enabled; verification metadata was not regenerated or weakened. `gradlew.bat --version` confirmed Gradle 9.9.4 running on the installed JDK 25.0.5.1.

The existing Android Gradle Plugin and Kotlin plugins were not upgraded. The project builds successfully with the wrapper, but Kotlin's published compatibility table does not list Gradle 9.9.4 in its fully supported range. This is a documented compatibility caveat; the current toolchain was validated by the tasks below. Gradle's release notes describe security fixes addressed by this wrapper update. The repo does not contain the relevant precompiled convention-plugin build or `includeModule` filter pattern cited by the corresponding advisories, but staying on a patched wrapper is still appropriate.

Primary references:

- [Gradle 9.9.4 release notes](https://docs.gradle.org/9.9.4/release-notes.html)
- [Gradle wrapper checksums](https://gradle.org/release-checksums/)
- [Gradle wrapper documentation](https://docs.gradle.org/current/userguide/gradle_wrapper.html)
- [Kotlin Gradle compatibility](https://kotlinlang.org/docs/gradle-configure-project.html)
- [Android Gradle Plugin 9.5.0 release notes](https://developer.android.com/build/releases/agp-9-5-0-release-notes)

## Validation results

| Validation | Result |
| --- | --- |
| Debug unit tests | 191 passed, 0 failed |
| Metro compiler tests | 11 passed |
| `lintDebug`, `lintRelease` | Passed |
| `lintBusPreview`, `lintM0Bench` | Passed |
| Debug, release, busPreview APK assembly | Passed |
| Fresh M0Bench APK assembly | Passed |
| Macrobenchmark and mediafixture APK assembly | Passed |
| Release merged manifest check | No benchmark-only components |
| M0Bench merged manifest check | No excluded personal-content/system capabilities listed above |
| `git diff --check` | Passed for source/document changes; wrapper batch file has expected CRLF line endings |

The prior M0Bench build interruption was not reproduced as a code or R8 failure. Several old Gradle daemons were concurrently using substantial memory. After stopping daemons and building with one worker, M0Bench R8 completed successfully in approximately six minutes. This supports memory contention as the cause of the earlier interruption; it does not prove the exact historical cause.

The build emitted existing unnecessary-`!!` Kotlin warnings in `PmpmlBusMapActivity.kt` and native-library strip notices for packaged dependencies. No related changes were made.

## Debug APK identity and device status

The connected daily app remains `app.nimbule.debug`, version `0.9.24-debug`, version code 56. Its installed update timestamp remained 2026-12-13 12:35:28 during this audit. The freshly assembled debug APK has the same package, version, code, and debug certificate SHA-256:

`b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`

Therefore the debug APK is eligible for a normal in-place debug update. No signing migration or private-key handling is needed; keep using the existing debug build path. This check confirms the signing identity, not that an install was performed.

Fresh artifact hashes:

| Artifact | Package | SHA-256 |
| --- | --- | --- |
| `app-debug.apk` | `app.nimbule.debug` | `1A1CDFC43DFFFD8D9D94BEEDB1F357A0B88368CAB45C9293E44F3C730448C22E` |
| `app-m0Bench.apk` | `app.nimbule.m0bench` | `CF8307D2B64913E569B936B5AB73F6C2C248D7ED6642A2E3B88DBC9104DF99A2` |
| `app-release-unsigned.apk` | `app.nimbule` | `0E3F03586FE49CCCD016892FE0C0A352058533565839B6591454E5AD506FF906` |
| `macrobenchmark-m0Bench.apk` | `app.nimbule.benchmark` | `87E4909D2C98EBC8F8C6507339100A1D455B5EF5486363F2323A3F75A06EEE07` |

Release APK assembly was a build validation only. The release artifact is unsigned and is not part of the daily testing workflow.

## Device validation commands (not executed)

Read-only preflight:

```powershell
adb devices -l
adb shell dumpsys package app.nimbule.debug | Select-String 'versionCode=|versionName=|lastUpdateTime'
apksigner verify --print-certs .\app\build\outputs\apk\debug\app-debug.apk
```

When device smoke testing is requested, update only the existing debug app in place:

```powershell
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

Then verify the package version, existing widgets/configuration, notification-listener authorization, wallpaper, and relevant app behavior. Do not install the benchmark package until a separate benchmark run is requested. These commands are preparation only; installation and app launch were not performed during M5.1.

## Rollback

The wallpaper and wrapper changes are separated into local commits. To roll back one, use `git revert <commit>` for the relevant commit after reviewing the working tree. The debug app currently installed on the phone was not changed, so no device rollback is needed. Keep the existing debug signer and package ID for future updates.

## Remaining limitations

- Device smoke testing of first-run wallpaper safety and explicit wallpaper selection remains pending because installation and launch were outside this milestone's authorized actions.
- Macrobenchmark installation and execution remain pending.
- The exact cause of the earlier M0Bench interruption is inferred from current memory contention evidence, not historical logs.
- HyperOS-specific behavior still requires a later, approved on-device debug smoke test.
