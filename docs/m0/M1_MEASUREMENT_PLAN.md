# M1 measurement plan — executable preparation

**Status:** initial startup sampling completed; full performance/battery benchmarks not run. See [M1.0 startup benchmark results](M1_0_BENCHMARK_RESULTS.md). M0 closure built an unsigned release artifact, collected device identity/status, and verified the official Android CLI can save/pull a short Perfetto trace. That trace did not include Nimbule process slices/GPU counters and is not an app performance baseline.

## M1 work packages

| Phase | Scope | Exit evidence |
|---|---|---|
| M1.0 | APK identity, signing compatibility, safe isolated install, widget test instance | APK hashes/metadata/certificates; no existing data or placement changed; test package uniquely identified |
| M1.1 | Controlled test setup | Device/app/launcher/build/thermal/battery/network/display settings and widget layout recorded per run |
| M1.2 | Build size, startup, compilation | Clean/incremental build timing, APK/DEX sizes, cold/warm startup distributions; 20-iteration warm/None, warm/DEFAULT, hot/None and shader-retained cold/None samples captured |
| M1.3 | CPU, GPU, widget rendering | Per-workload timings, CPU/frequency/scheduler traces, GPU/SurfaceFlinger/frame data if available |
| M1.4 | Memory/bitmap retention | App PSS/heaps, launcher PSS, widget payload sizes, repeated-update retention |
| M1.5 | Background execution/battery | Alarms/jobs/network/wakeups; controlled total-device discharge/counters, no unsupported app energy attribution |
| M1.6 | Consolidated baseline | B0/B1/B2 separation, reproducible results and limitations, independent review |

## M1.0 identity and safe-install procedure

### Evidence already collected

| Baseline | Identity |
|---|---|
| B0 — installed daily app | Package `app.nimbule.debug`, version `0.9.20-debug`/versionCode 52; installed APK SHA-256 `8EE5335FABBB9A53FE64E1040E75802EB48DFAA9C89D2DA9A64CBD06EEFCFCFD`; minSdk 31, targetSdk 36, compileSdk 36; APK declares backup allowed. Public signer cert SHA-256 `b7421676be799b23b4825638f1766c20f4a77d5440abb10d1a15f2b7050d8470`. |
| Source anchor | Production application source and release configuration remain anchored to `23055e09cabd7144a6c3c4949ef580533006bee3`; M0 docs HEAD before this M1.0 work was `af3224246cb1905a504c3f6efffe0dcfc5ef922c`. A separate local `m0Bench` build type and profileable manifest overlay were added for isolated measurement; production `release` and `debug` identities are unchanged. |
| B2 candidate — current optimized release | Built with `:app:assembleRelease --no-configuration-cache` under Temurin 25.0.5+8; build succeeded in 41s (50 actionable tasks, 6 executed/44 up-to-date; incremental/warm build, not a clean-build timing baseline). Artifact `app/build/outputs/apk/release/app-release-unsigned.apk`, 12,250,327 bytes; SHA-256 `1F4BFC3D78A88DFD81345DFCE714545DF6ED3DB0E8A1AD6F71B94BB18FD631F1`; aapt metadata: `app.nimbule`, v0.9.20/code52, min/target36, compile API37. `apksigner verify` returns `DOES NOT VERIFY` because it has no signature; not installable as built and not installed. |
| B3 — isolated profileable M1.0 candidate | Added `m0Bench` build type derived from optimized release, application ID `app.nimbule.m0bench`, distinct label `Nimbule M0 Bench`, non-debuggable, `profileable android:shell=true`, signed with this Windows account's debug key. Initial `:app:assembleM0Bench --no-configuration-cache` succeeded in 3m13s; label-only rebuild succeeded in 1m15s; final diagnostics build succeeded in 52s (51 actionable tasks, 12 executed/39 up-to-date). Final APK `app/build/outputs/apk/m0Bench/app-m0Bench.apk`, 12,262,747 bytes; SHA-256 `DD66144764258384BF05AAEED5439F95514BE84D6196DF540EC77D286DB1045F`. `aapt dump badging` confirms package, label, v0.9.20-m0bench/code52, min/target36, compile API37 minor1; manifest inspection confirms shell profileability. `apksigner verify` succeeds; signer cert SHA-256 `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`, distinct from B0. HyperOS initially returned `INSTALL_FAILED_USER_RESTRICTED`; after on-device confirmation, install/update succeeded. The final installed APK was pulled back and its SHA-256 matches the built artifact. A cold activity launch returned `Status: ok`, `TotalTime: 862 ms` before label/diagnostic-only refinements; this single uncontrolled launch is not a startup benchmark. The latest host evidence records 11 B3 instances across 10 widget types (Music Rich duplicated) and five original B0 instances. The user reports pages 4–6; shell dumps do not expose page placement. B3 RemoteViews bitmap payload was 10,857,252 bytes (~10.35 MiB) in the latest snapshot; this is not application or launcher PSS and can vary with artwork/content. A benchmark-only options screen queried each instance's `AppWidgetManager.getAppWidgetOptions()`; sizes are recorded below. B0 remains installed with its five recorded widgets and unchanged APK hash. |

The public signer digest of B0 does not match this Windows account's default debug certificate (SHA-256 `B181E608963C94483EFDE5CFBE2F88ABB749E905C7FCBA1097B363E7B49E1D41`). No Nimbule signing configuration or keystore was found in the repository. No matching release key has been identified; other local key material was not assumed to belong to Nimbule. Do not overwrite B0 or alter signing credentials. Keep its data and widget placements intact.

### B3 host-reported widget sizes

`OPTION_APPWIDGET_SIZES` returned one `SizeF` per instance. Values are dp collected from the owning `app.nimbule.m0bench` process on the Redmi 13 5G.

| Widget provider | Host-reported size (dp) |
|---|---:|
| Bus Line | 153.52695 × 166.98149 |
| Glance Capsule | 338.2542 × 73.52694 |
| Music Card | 338.2542 × 166.98149 |
| Music Hero | 338.2542 × 166.98149 |
| Music Poster | 338.2542 × 260.43604 |
| Music Rich | 338.2542 × 166.98149 |
| Now | 338.2542 × 73.52694 |
| Polaroid | 153.52695 × 166.98149 |
| Scallop Clock | 153.52695 × 166.98149 |
| Weather Bubble | 61.16331 × 73.52694 |

### M1.1 initial device snapshot — not a benchmark baseline

Captured 2026-11-29 16:00:37 +0530 after installing and opening the isolated variant. The phone was USB-powered, screen-on, and charging; do not use these values as an unplugged battery or idle baseline.

| Item | Snapshot |
|---|---|
| Device / OS | Redmi 13 5G (`breeze_in`), Android 16/API 36, security patch 2026-10-01, HyperOS `OS3.0.304.0.WNUINXM` |
| Launcher | `com.miui.home`, version `RELEASE-6.01.05.2343-04281643` / code 601052343 |
| ART APEX | `com.google.android.art`, version code 374200420 |
| Power / display | Battery 59%, USB powered, status charging, 3,938 mV, 32.0°C, charge counter 2,499,037 (system-reported units); low-power mode off; display awake; brightness setting 58; peak-refresh setting 60 Hz; minimum-refresh setting absent |
| App standby | Raw bucket value `5`; interpretation intentionally omitted pending device-version mapping verification |
| Process / memory | `app.nimbule.m0bench` had no process at snapshot; no app PSS sample. `com.miui.home` PSS 235,158 KiB, RSS 172,116 KiB, swap PSS 140,406 KiB; one uncontrolled system snapshot only |
| Scheduled work | Three WorkManager scheduler jobs registered for `app.nimbule.m0bench`; job dump reported zero running background jobs at capture. Alarm dump reported two app alarms and zero wakeups, including `app.nimbule.action.CLOCK_TICK`; this reflects post-install/widget setup and is not a steady-state energy result. |

The complete device fingerprint and unrelated app records are intentionally not copied into this repository. Re-capture all settings at the start of each controlled M1 workload; these values may change independently of Nimbule.

### Safe isolated variant

The isolated `m0Bench` variant is built and artifact-verified as described above. It retains release optimization and resource shrinking, is non-debuggable, sets `profileable android:shell=true`, and uses only the local debug key. A separate `:macrobenchmark` test module uses AndroidX Macrobenchmark 1.5.0; no UI Automator dependency has been added. Android's Macrobenchmark guidance supports a non-debuggable release-like target. Current startup evidence and the HyperOS cold-run limitation are documented in `M1_0_BENCHMARK_RESULTS.md`.

The isolated `app.nimbule.m0bench` package and `app.nimbule.benchmark` test package were manually installed. The initial startup sample ran before test widgets were restored. The owner has placed all 10 distinct M0Bench widget types on launcher pages 4–6; current host evidence records 11 instances because Music Rich is duplicated. The five original B0 widgets remain. Host dumps do not expose page numbers. Provider-reported options were refreshed after placement through the benchmark-only options activity. Keep B0 untouched. A distinct package has separate storage and provider IDs; its placements are a controlled test layout, not proof of B0's exact layout.

Widget provider size options are queryable by the owning provider context using `AppWidgetManager.getAppWidgetOptions(widgetId)` (`OPTION_APPWIDGET_SIZES`, min/max width/height). B3 sizes are recorded above; the shell dump still provides B0's five provider instances and serialized payload counts, not B0 per-instance options. The isolated package cannot query B0 options. Exact B0 size equivalence is not required for M1.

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

> **Authoritative current status:** see [M1 consolidated baseline and M2 plan](M1_BASELINE_AND_M2_PLAN.md), evidence cut 2026-11-30. Older phase notes below are historical snapshots and are superseded where they report previous tap, memory, or photo-decode status.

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
- B3 profileable isolated release-like APK is signed, verified, installed, and cold-launched; HyperOS required on-device confirmation. Eleven B3 instances across ten provider types are recorded on MIUI Home. Per-instance B3 `AppWidgetManager` size options were queried from the benchmark app context and are recorded above.
- B0 per-instance widget options remain unavailable from the shell dump; B0 placements were left untouched.
- Perfetto source inventory advertises relevant producers. Direct output to `/data/local/tmp` was denied, while official Android CLI traces succeeded. A foreground B3 trace contained `app.nimbule.m0bench` plus three scheduler slices totaling 0.879 ms across 8.568s; the cold-start trace did not contain the target process. The foreground trace had 40,405 system scheduler rows and 82 CPU-frequency rows, but zero GPU counter tracks and an empty power-rail packet. These are trace-path/source checks, not a workload baseline. Exact command, hash and limits are in `EVIDENCE_INDEX.md`; validate each source during controlled workloads.
- The committed `:macrobenchmark` test-only module uses AndroidX Macrobenchmark 1.5.0. The initial 10-iteration warm startup samples were run manually through `am instrument`; the expanded harness now defines 20 iterations for warm, hot and cold startup modes. See the result report. Gradle's connected test installation path was canceled by HyperOS and removed the isolated target package/widget placements, so use the documented manual install/instrument route for now.
- AndroidX Macrobenchmark cold startup did not complete: HyperOS UiAutomation shell output omitted the broadcast result line expected by the AndroidX parser. Twenty host-driven `am force-stop` + `am start -W` cold-process launches succeeded, but must be reported separately from Macrobenchmark startup metrics.
- The first startup sample ran with zero M0Bench widget instances; a second warm sample ran with 11 instances across 10 unique types. Neither startup run is a widget interaction workload. The five B0 widgets remain in place.
- The current battery snapshot was USB charging and is discovery evidence only, never a battery baseline.


## Expanded startup harness (M1.2)

Current progress (2026-11-30): M1.0 accepted; M1.1 setup remains partially controlled; M1.2 is **partial** (20 iterations each for warm/None, warm/DEFAULT, hot/None, and cold/None with shader cache retained; standard cold startup still fails before measurement); M1.3 is **partial** (10/10 widget types have direct provider-request timing; corrected synthetic Polaroid launcher taps changed the widget crop in 30/30 pairs; Bus launcher interaction changed its crop in 10 pairs, then its native control disappeared from the accessibility tree; five per fixture synthetic `ContentResolver.loadThumbnail` and Polaroid renderer samples now cover JPEG/PNG 1080p, 12 MP and 48 MP; screen-wake/process-state, music-event, real MediaStore and end-to-end publication latency remain outstanding); M1.4 is **partial** (one 100-request run each for Bus, synthetic Polaroid and two-instance Music Rich, with host app/launcher memory snapshots at 10/25/50/100 and a 5-second cooldown; no repeated widget-retention or long idle trial); M1.5 battery testing is pending and requires unplugged controlled sessions; M1.6 is pending. See [M1.3 widget results and limitations](M1_3_WIDGET_RESULTS.md).

`NimbuleStartupBenchmark` now exposes separate 20-iteration cases for warm startup with `CompilationMode.None`, warm startup with `CompilationMode.DEFAULT`, hot startup with `CompilationMode.None`, and cold startup with `CompilationMode.None`. AndroidX `StartupTimingMetric` emits TTID and emits TTFD when the app/platform reports fully drawn. The application currently has no explicit Compose `ReportDrawn` signal, so TTFD may be absent; absence is reported as unavailable rather than synthesized.

For the HyperOS cold-start investigation, run the cold test separately with instrumentation argument `androidx.benchmark.dropShaders.enable=false`. AndroidX release notes state this disables shader-cache dropping, including cold-start shader dropping. This intentionally changes cache conditions and is not equivalent to the standard cold-start procedure. Keep the unmodified cold test failure and its raw exception; the argument is a diagnostic workaround, not an error suppressor.

Use `scripts/m1-capture-manifest.ps1` before each run. It records the installed and local target/test APK hashes, reports whether their payloads match aside from the VCS metadata entry, and writes a privacy-redacted JSON manifest beneath ignored `captures/m1/`. It does not install, clear or modify either app. Raw traces, logs and device dumps must stay in that ignored local directory; only redacted summaries and artifact hashes may be committed.


### Expanded startup matrix (2026-11-29)

Four 20-iteration startup runs completed on the Redmi 13 5G with all 11 M0Bench and five daily debug widget instances present immediately before each run. TTID results are summarized in [`M1_0_BENCHMARK_RESULTS.md`](M1_0_BENCHMARK_RESULTS.md#expanded-20-iteration-startup-matrix-2026-11-29): warm/None median 293.25 ms, warm/DEFAULT 287.27 ms, hot/None 130.50 ms, and cold/None with shader cache retained 845.58 ms. Nearest-rank p90/p95 and ranges are included there. Standard cold/None without the AndroidX argument failed before iterations because the test runner did not receive the `DROP_SHADER_CACHE` broadcast result. The receiver is present in the target APK; exact cause remains undetermined. The supported `androidx.benchmark.dropShaders.enable=false` argument skips shader-cache dropping, so that run is not a standard cold-cache measurement. `timeToFullDisplayMs` was absent from all runs, so no fully-usable-UI timing is claimed. Macrobenchmark context differed: warm/None recorded `cpuLocked=true`, while warm/DEFAULT, hot and cold retained recorded `false`; do not treat cross-run differences as causal. Battery was USB-powered/charging and is excluded from battery analysis. Launcher was `com.miui.home` version code 601052343; ART APEX version code 374200420.

Perfetto v59.1 analysis of all 20 per-iteration traces found Nimbule process scheduling data. Summed app process on-CPU time for each entire captured iteration trace had median 208.31 ms, min 146.24 ms, p90 360.25 ms, p95 434.62 ms, max 496.13 ms (nearest-rank p90/p95). This is process CPU runtime over each full captured iteration trace, not a CPU-only startup cost or energy measure. The median TTID iteration trace included 216 Nimbule scheduler slices and 200.92 ms process CPU runtime. Across the 20 traces, no GPU busy/utilization counter name was present; GPU frequency and memory tracks and graphics/frame tracks were present, but these do not establish GPU utilization. The median trace reported one `power_rail_empty_packet` health issue, so it provides no usable rail-energy result.

The Macrobenchmark test APK was updated directly with `adb install -r` after package and signer verification. The target app was not reinstalled. Installed target SHA-256 was `B91200E3D29585A9D192ACF1E9C2707D20EF625130D79767E4D72F17C185F40D`; local rebuild SHA-256 was `ADC337AE5A8EE07244A2C1B1A9FD543B68BA49FE1FD2A8C5B7D4F51996398456`. A comparison of all 978 APK ZIP entries found only `META-INF/version-control-info.textproto` differed: the installed artifact embeds revision `53f5671a6ca471e5613a1e6c28c32fd6252161e2`, and the local build embeds `5b908bdacc0d4f5b1f23fed04b7e3d3e34ff7237`. Thus app code/resources in these two artifacts matched, but the artifact hashes are not identical; both identities are retained in each local run manifest. The benchmark test APK hash for these runs is `87E4909D2C98EBC8F8C6507339100A1D455B5EF5486363F2323A3F75A06EEE07`.

Raw instrumentation output, benchmark JSON, 20 Perfetto traces per successful workload, target APK pulled for comparison, and per-trace CPU/health CSV are in ignored local `captures/m1/` run directories listed in the results report; none are committed. A manifest records package identities, hashes, widget counts, compilation/startup mode, launcher and ART versions, battery snapshot, and instrumentation arguments. The standard cold failure is retained separately. Widget interactions and memory remain pending; do not infer them from startup traces.
