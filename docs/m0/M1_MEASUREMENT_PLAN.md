# M1 measurement plan — executable preparation

**Status:** procedure prepared; full performance/battery benchmarks not run. M0 closure built an unsigned release artifact, collected device identity/status, and verified the official Android CLI can save/pull a short Perfetto trace. That trace did not include Nimbule process slices/GPU counters and is not an app performance baseline.

## M1 work packages

| Phase | Scope | Exit evidence |
|---|---|---|
| M1.0 | APK identity, signing compatibility, safe isolated install, widget test instance | APK hashes/metadata/certificates; no existing data or placement changed; test package uniquely identified |
| M1.1 | Controlled test setup | Device/app/launcher/build/thermal/battery/network/display settings and widget layout recorded per run |
| M1.2 | Build size, startup, compilation | Clean/incremental build timing, APK/DEX sizes, cold/warm startup distributions |
| M1.3 | CPU, GPU, widget rendering | Per-workload timings, CPU/frequency/scheduler traces, GPU/SurfaceFlinger/frame data if available |
| M1.4 | Memory/bitmap retention | App PSS/heaps, launcher PSS, widget payload sizes, repeated-update retention |
| M1.5 | Background execution/battery | Alarms/jobs/network/wakeups; controlled total-device discharge/counters, no unsupported app energy attribution |
| M1.6 | Consolidated baseline | B0/B1/B2 separation, reproducible results and limitations, independent review |

## M1.0 identity and safe-install procedure

### Evidence already collected

| Baseline | Identity |
|---|---|
| B0 — installed daily app | Package `app.nimbule.debug`, version `0.9.20-debug`/versionCode 52; installed APK SHA-256 `8EE5335FABBB9A53FE64E1040E75802EB48DFAA9C89D2DA9A64CBD06EEFCFCFD`; minSdk 31, targetSdk 36, compileSdk 36; APK declares backup allowed. Public signer cert SHA-256 `b7421676be799b23b4825638f1766c20f4a77d5440abb10d1a15f2b7050d8470`. |
| Source anchor | Application source/config is unchanged from `23055e09cabd7144a6c3c4949ef580533006bee3`; current docs HEAD at build time `e81e5ea66a20e47a1e89daaba359ce516cb8c1b4`. Current config: app ID `app.nimbule`, version 0.9.20/code52, min/target API36, compile API37 minor1, release R8 optimization enabled. |
| B2 candidate — current optimized release | Built with `:app:assembleRelease --no-configuration-cache` under Temurin 25.0.5+8; build succeeded in 41s (50 actionable tasks, 6 executed/44 up-to-date; incremental/warm build, not a clean-build timing baseline). Artifact `app/build/outputs/apk/release/app-release-unsigned.apk`, 12,250,327 bytes; SHA-256 `1F4BFC3D78A88DFD81345DFCE714545DF6ED3DB0E8A1AD6F71B94BB18FD631F1`; aapt metadata: `app.nimbule`, v0.9.20/code52, min/target36, compile API37. `apksigner verify` returns `DOES NOT VERIFY` because it has no signature; not installable as built and not installed. |

The public signer digest of B0 does not match this Windows account's default debug certificate (SHA-256 `B181E608963C94483EFDE5CFBE2F88ABB749E905C7FCBA1097B363E7B49E1D41`). No Nimbule signing configuration or keystore was found in the repository. No matching release key has been identified; other local key material was not assumed to belong to Nimbule. Do not overwrite B0 or alter signing credentials. Keep its data and widget placements intact.

### Safe isolated variant proposal

Use a dedicated, non-production application ID such as `app.nimbule.m0bench`. Build it from release configuration (minification/R8 and resource shrinking on), non-debuggable, `profileable` for shell profiling, and sign it with the existing local debug key only. Android's Macrobenchmark guidance explicitly supports a non-debuggable, release-like variant signed with local debug keys. Add a separate `com.android.test` Macrobenchmark module (not a production runtime dependency) and UI Automator support only in that test module. Verify APK ID, signer, profileable flag and optimized behavior before install. This is a design, not yet a Gradle change or installation.

Install only if M1.0 is started: verify `app.nimbule.m0bench` is absent, install the uniquely suffixed package, then add its test widget manually on a spare launcher page. Keep B0 untouched. A distinct package has separate storage and provider IDs; its placements are a controlled test layout, not proof of B0's exact layout.

Widget provider size options are only queryable by the owning provider context using `AppWidgetManager.getAppWidgetOptions(widgetId)` (`OPTION_APPWIDGET_SIZES`, min/max width/height). The current shell dump yielded five provider instances and serialized payload counts, not per-instance size options. A new isolated package can report sizes for its own manually placed test widgets; it cannot query B0 provider options. If exact B0 sizes are essential, an in-place diagnostic update needs the matching B0 signing key, which is not currently identified. Exact page coordinates are not required.

## Repeatable run protocol

For each recorded benchmark: capture date/time, source commit and APK hash, variant/compiler configuration, app/launcher/ART versions, permissions, widget IDs/count and each provider's size options, standby bucket (raw and decoded only with verified mapping), charging/low-power/idle state, battery level/charge counter/voltage/temp, screen refresh/brightness, network, ambient conditions, trace config and run order. Redact device serial and all private content from committed evidence.

Use the same device and test package/layout for the baseline and each later change. Run one workload per capture; do not overlap compilation, tracing and battery trials. Stabilize screen and network settings; record any intentional changes and restore them afterward. For short benchmark trials use similar unplugged starting state, temperature and battery range. Long idle tests should be unplugged, with tracing off except brief before/after snapshots. Separate total-device discharge from app-attributed CPU/network/wake evidence. Report median, p90/p95, spread and failure counts; repeat long battery comparisons because background variability may exceed app effects.

### Workloads and repetitions (proposed)

| Workload | Repetitions / duration | Capture |
|---|---:|---|
| Cold start | 20 | Macrobenchmark `StartupTimingMetric`; force-stop before each run; separate compilation mode/state |
| Warm start | 20 | Same entry path; preserve process as defined; record warm-state definition |
| Manual photo shuffle | 30 | UI Automator action; tap-to-receiver/update-request and visible host update separately; record failures |
| Screen wake/unlock | 30 eligible cycles | One per cycle; keep screen-event cases separate from manual trigger |
| Bus cycling | 20 | Action receipt to widget update; preserve exact test widget size |
| Music metadata changes | 20 | Controlled local media source; event receipt to publication; separate optimistic and mutex paths |
| Each widget update | 20 per provider/size class | Provider action, update duration, serialized payload; don't conflate providers |
| Repeated bitmap render | 100 | Same dimensions/content; CPU, allocation/GC, native heap and output dimensions |
| Interactive idle | 30 min | Screen on, fixed brightness/refresh/network, widgets placed; short trace samples, no continuous tracing unless overhead measured |
| Screen-off idle | 2 h | Same app/widget/config; before/after job/alarm/counter snapshots; no forced idle unless separately labeled |
| Overnight idle | 8 h | Repeat at least twice if initial delta is small/noisy; record total-device counters and relevant app events |

These repetitions are an initial protocol, not evidence that a workload has run. If UI automation cannot reliably address launcher widgets, use scripted manual interactions and mark timing precision accordingly.

## M1.1–M1.6 capture method

1. **Identity/build:**
   ```powershell
   git rev-parse HEAD
   .\gradlew.bat :app:assembleRelease --no-configuration-cache
   Get-FileHash app\build\outputs\apk\release\app-release-unsigned.apk -Algorithm SHA256
   & "$env:ANDROID_HOME\build-tools\<version>\aapt.exe" dump badging <apk>
   & "$env:JAVA_HOME\bin\java.exe" -jar "$env:ANDROID_HOME\build-tools\36.0.0\lib\apksigner.jar" verify --print-certs <apk>
   ```
   Record unsigned release artifacts as non-installable until signed. For the isolated benchmark variant, verify `applicationId` and signer before any `adb install`.
2. **Device snapshot:** collect fingerprint/API/patch, `pm list packages --apex-only --show-versioncode`, launcher package/version, `dumpsys battery`, `dumpsys thermalservice`, `dumpsys deviceidle`, `settings get global low_power`, app standby bucket, app PSS, `dumpsys appwidget`, `dumpsys jobscheduler` and relevant `dumpsys alarm` lines. Redact unrelated packages/identifiers. Do not change global battery/idle state to simulate normal behavior; forced-idle experiments, if later approved, are separately labeled.
3. **Startup/build:** AndroidX Macrobenchmark `StartupTimingMetric`; run cold/warm groups separately and report compilation mode. Record build wall time/task outcomes with clean vs incremental state and APK/DEX size. No debug-vs-release attribution: use B2 release-like configuration consistently.
4. **CPU/GPU/render:** Perfetto short traces combining sched/frequency/idle, process stats, GPU memory, SurfaceFlinger FrameTimeline/layers and app markers only when that source successfully records on this HyperOS build. Track `WidgetSurfaceFactory` software Canvas CPU duration/bitmap dimensions. Separate UI/launcher composition from app rasterization.
5. **Memory:** before/after `dumpsys meminfo` for test package and launcher; app Java/native/graphics PSS, peak decode allocation (heapprofd/heap tools only if permitted), widget payload and cache behavior after 100 updates. No app PSS figure is a substitute for launcher memory.
6. **Background/power:** collect before/after relevant alarm/job records, process exits, network byte counters, receiver/update counts, battery charge/current/voltage/temp and Perfetto battery counters. Battery counter API units must be recorded from the specific property (charge counter µAh; current properties µA); if only a system dump field is returned, retain its raw label/value. USB charging snapshots are excluded from discharge comparisons. No per-app energy claim without actual supported attribution.
7. **Report:** preserve trace/config and raw output locally; commit only redacted summaries, reproducible commands, hashes, device state and uncertainty. Compare medians/spread and functionality before/after; no causal claim from a single run.

## Current M1 gates and limits

- B0 install/source equivalence is **unresolved** and replacement is prohibited without a known compatible key and deliberate user approval. B0's signer does not match local default debug cert.
- B2 release artifact built successfully but is unsigned; no installation or runtime verification has occurred.
- B0 per-instance widget options are unavailable from the shell dump; a benchmark package can only report its own test widget sizes.
- Perfetto source inventory advertises relevant producers. Direct output to `/data/local/tmp` was denied, while `android profiler systemtrace` succeeded and managed storage/pull; trace contained scheduler/frequency records but no target-app slices, GPU counters, or rail data. Exact command, trace hash and query results are in `EVIDENCE_INDEX.md`. Use the official Android CLI or `/data/misc/perfetto-traces/` workflow for M1; validate each desired source against an actual capture.
- Macrobenchmark/UiAutomator test module has not been created; there is no androidTest source directory at the anchor. Add test-only dependencies/modules only when M1.0 implementation is explicitly begun.
- The current battery snapshot was USB charging and is discovery evidence only, never a battery baseline.
