# Evidence index

Evidence cutoff 2026-11-29. Research root: `C:\Users\Admin\Desktop\redmi13\android-device-intelligence\reports\redmi-13-5g` (local, not copied wholesale into this repository).

| Evidence | Local path / identity | Classification |
|---|---|---|
| Master device corpus | `MASTER_DEVICE_KNOWLEDGE.md`; SHA-256 `6d107aa9133b67fc2bea16f9d25e63b21e19bad4fc8737c5e53b2d75d0fef3dd`; 100,609 lines | Imported historical evidence corpus; not fully reread line by line in this pass |
| Hardware profile | `HARDWARE_PROFILE.md`; SHA-256 `a09e03709ddc067f4be44ad82d9529748293061adb748d42d4294db09fcc49c2` | Consolidated device facts |
| Gap matrix | `PHASE2_GAP_MATRIX.md`; SHA-256 `7294bf6a01ad74dd74d579826f2221e3f2e404bffb9541d2c633c5b4e4ce5` | Historical availability and gaps |
| Evidence index | `EVIDENCE_INDEX.md`; SHA-256 `174360df3ab9b84b8cd8a6c9db1d28a1f3a270165f80ab634e8744c0950e2ea8` | Historical evidence mapping |
| Sources | `SOURCES.md`; SHA-256 `ba9f90b2de060293ddb035254d9e58086723c47bcf8415604dcd0f309ee0d6e0` | Manufacturer/document references |
| Probe manifest | `raw-redacted` ADB command manifest; SHA-256 `410801431b784b9b8558bad518fbcf1a05be1423a9e0d6e99cdfa7ceffda39c1` | 839 probes: 648 complete, 152 unavailable, 39 permission denied; capture Nov 28 2026 |
| Structured profiles | `structured/` | 36 JSON profiles |
| Current device session | Read-only ADB, 2026-11-29; serial omitted | Runtime verified, app state from older installed debug APK |
| Source checkout | Git commit `23055e09cabd7144a6c3c4949ef580533006bee3` | Source verified; same as origin/main at check |

The prior Phase 2 OTA ZIP path mentioned in earlier notes was checked and is absent after the user-requested Recycle Bin action. No ROM was inspected or flashed. Raw output, broad package/activity/alarm dumps, personal notification/calendar/photo content, serial, process identifiers and timestamps are intentionally not reproduced here.

## Live M0 closure capture (2026-11-29)

Capture conditions: phone connected to ADB, screen awake, USB powered/charging; battery 56%, voltage 3,917 mV, temperature 350 tenths °C; `low_power=0`; DeviceIdle `ACTIVE`; thermal status 0 with empty current-temperature list. This was discovery while charging, not a discharge test. Raw `am get-standby-bucket` returned `5`; value is retained as raw because no decoding was independently recorded.

| Observation | Command / method | Result / interpretation |
|---|---|---|
| Firmware identity | `adb shell getprop ro.build.fingerprint`; SDK/patch getprops | `Redmi/breeze_in/breeze:16/BP2A.250605.031.A3/OS3.0.304.0.WNUINXM:user/release-keys`; API36; system patch 2026-10-01; vendor patch 2026-02-01 |
| Launcher | `adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME`; filtered `dumpsys package com.miui.home` | `com.miui.home/.launcher.Launcher`; versionCode 601052343, version `RELEASE-6.01.05.2343-04281643` |
| ART | `adb shell pm list packages --apex-only --show-versioncode` filtered to ART | `com.google.android.art` versionCode 374200420 |
| RAM/swap | `adb shell cat /proc/meminfo` filtered to MemTotal, MemAvailable, SwapTotal, SwapFree | 5,531,140 / 1,866,032 / 6,291,452 / 4,370,860 KiB. Convert KiB÷1,048,576 for GiB: total 5.275, available 1.780, swap total 6.000, free 4.168. Historical `MemAvailable` ~1.98 GiB and swap free ~3.86 GiB are separate earlier snapshots, not contradictory fixed capacities. The prior “5.53 GiB RAM” text confused the numeric `MemTotal` KiB with GiB; corrected in `DEVICE_PROFILE.md`. |
| B0 installed APK | `adb shell pm path app.nimbule.debug`; `adb pull`; local `Get-FileHash`; Build Tools 36.0.0 `aapt dump badging` | APK SHA-256 `8EE5335FABBB9A53FE64E1040E75802EB48DFAA9C89D2DA9A64CBD06EEFCFCFD`; package/version 0.9.20-debug/code52; min31, target36, compile36; backup allowed. |
| B0 signer | Java 25 `-jar C:\Android\build-tools\36.0.0\lib\apksigner.jar verify --print-certs <pulled-apk>` | Signer certificate SHA-256 `b7421676be799b23b4825638f1766c20f4a77d5440abb10d1a15f2b7050d8470`. Public certificate digest only; no private key material read. |
| Local default debug signer | `keytool -list -v` on the default user `.android\debug.keystore`, alias `androiddebugkey` | Certificate SHA-256 `B181E608963C94483EFDE5CFBE2F88ABB749E905C7FCBA1097B363E7B49E1D41`, does not match B0. No Nimbule keystore or release signing configuration found in the checkout; no matching key identified. |
| Current source release build | `git rev-parse HEAD`; Temurin 25; `.\gradlew.bat :app:assembleRelease --no-configuration-cache` | Docs HEAD `e81e5ea66a20e47a1e89daaba359ce516cb8c1b4`; app source remains anchor `23055e09cabd7144a6c3c4949ef580533006bee3`; success 41 seconds. Artifact identity/hash/unsigned status in `M1_MEASUREMENT_PLAN.md`. No installation. |
| AppWidget host snapshot | `adb shell dumpsys appwidget`, locally filtered to `app.nimbule.debug` provider instances | Five placed providers in host listing: Bus, clock, capsule, Polaroid, music rich; combined listed payload 4,529,200 bytes (~4.32 MiB). No per-instance option bundle/sizes in this dump. |
| Power/idle | `adb shell settings get global low_power`; filtered `dumpsys deviceidle`, `dumpsys battery`, `dumpsys thermalservice` | Low-power off, screen interactive, USB charging, thermal status 0. Charge counter raw `2,383,714`; no current-now value appeared in the filtered system dump. |
| Perfetto advertised sources | `adb shell perfetto --query` | Listed ftrace, process/system stats, android.power, GPU memory, heapprofd, Java heap, packages, SurfaceFlinger frames/layers. Advertisement is not successful event capture or app attribution. |
| Direct Perfetto path attempt | `adb shell perfetto -o /data/local/tmp/nimbule-m0-smoke.pftrace -t 2s sched freq idle` | Failed opening that output path with `errno 13: Permission denied`. This was a path-specific failure; no root or bypass was attempted. |
| Official Android CLI trace smoke | `android profiler systemtrace start --package=app.nimbule.debug --duration=2 --output=<host-temp-file> --wait` using Android CLI 1.1.16919734 | Succeeded; CLI handled device trace storage, pull and device restore. Host artifact: 486,382 bytes, SHA-256 `A22930AFA0F1785AA7564158C17087B4571B523B534A65B4C6DBDFCCBE5003B7`. Trace Processor read duration 2.521s, 5,425 scheduler-slice rows and 82 CPU-frequency rows; zero GPU counter/track rows and zero process/scheduler slices for `app.nimbule.debug`. Trace health noted one empty power-rail packet. This is a tooling smoke test, not app performance or energy data; trace remains local and was not committed. |

The installed APK was pulled to a temporary host path only; it was not installed, uninstalled, cleared, or modified. Device serial and ephemeral system identifiers are omitted. Exact command templates above are reproducible on a connected authorized device; values are capture-specific and should be refreshed at M1.1.
