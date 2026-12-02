# M3 — Integrated validation

Status: **wired startup comparison complete; earlier Mode A and C Bus smoke checks passed; later guarded Bus interaction checks were inconsistent in both power states; broader widget, background and unplugged comparisons pending**
Branch: `m3/integrated-validation`  
M2.5 source base: `e3dc3dc8321211b14fb021f473967b40842cf004`  
`main` remains the frozen pre-optimization source anchor `c714396b7e61bc031410d7b13b0a7206e4e2fa86`.

M3 compares the preserved M1/M2 baseline artifact with a release-equivalent M2 candidate on the same Redmi 13 5G. It is a validation phase, not another optimization phase. Do not merge the candidate into `main` or install the daily application during M3.

## Artifact gates

The frozen baseline is `captures/m2/baseline-c714396/app.nimbule.m0bench-installed.apk`, SHA-256 `148509B75B3CA44388DE4B904692D962FAC01EAC537FD0150542D4642C1DE429`. Its APK metadata embeds build revision `a177b0b7c25d5cfe0113322489e0a6ab23a205cc`; the M2 baseline manifest uses `c714396b7e61bc031410d7b13b0a7206e4e2fa86` as the source anchor. I checked the ancestry and diff: `a177b0b` is an ancestor of `c714396`, and the intervening changes are confined to M0Bench diagnostics/provider files and documentation; production app source and build files are unchanged. Therefore it is a frozen production-code baseline, but its M0Bench harness predates the final M1 additions. M3 must use only workloads supported by both artifacts for direct baseline/candidate comparisons and report this harness difference.

The candidate built from M2.5 source commit `e3dc3dc8321211b14fb021f473967b40842cf004` is `app/build/outputs/apk/m0Bench/app-m0Bench.apk`, SHA-256 `1A01ADC462B7708BE21C842527B7F4630750CE37D90C07301EDF90419B3DF429`. Both APKs use package `app.nimbule.m0bench`, version code 52, and the same previously verified signing certificate `b181e608963c94483efde5cfbe2f88abb749e905c7fcba1097b363e7b49e1d41`.

The locally assembled Macrobenchmark APK is `macrobenchmark/build/outputs/apk/m0Bench/macrobenchmark-m0Bench.apk`, SHA-256 `87E4909D2C98EBC8F8C6507339100A1D455B5EF5486363F2323A3F75A06EEE07`, package `app.nimbule.benchmark`, signed with the same local debug certificate. It is a local ignored artifact and has not been installed.

Run the artifact-only gate before device work:

```powershell
pwsh -NoProfile -File scripts/m3-verify-apk-pair.ps1
```

It validates the frozen baseline hash and source revision, candidate package/certificate/revision, and writes a redacted pair manifest under ignored `captures/m3/`. It does not use ADB or install an APK. Rebuild the candidate from the exact source commit before a comparison; record the resulting APK hash in the run manifest. The M1 `scripts/m1-capture-manifest.ps1` accepts explicit target/test APK paths and records installed artifact equality, compilation mode, launcher/ART versions, battery snapshot, widget counts and working-tree identity. Continue to use that script for per-run device manifests.

## Device preservation and controlled conditions

- Keep the five `app.nimbule.debug` widgets, its data, permissions and installed APK unchanged.
- Keep all eleven `app.nimbule.m0bench` widgets and existing benchmark placement. Do not run setup flows that remove/recreate them.
- Baseline and candidate have the same M0Bench package, version code and signing certificate. An in-place `adb install -r` is the only allowed app replacement method; verify exact package/signature and widget inventory before and after. Do not uninstall or clear data.
- Validate three distinct operating modes; use actual `dumpsys battery` power-source fields and `dumpsys power` Battery Saver state rather than inferring mode from the cable or Settings UI. Never compare baseline in one mode against candidate in another.
- **Mode A — Saver unplugged:** Battery Saver ON, USB/AC/wireless power sources all false. Run the full primary functional, interaction, memory and background suite plus matched battery trials.
- **Mode B — Normal unplugged:** Battery Saver OFF, all external power sources false. Run a targeted matched subset of startup already available without repeating the completed startup matrix, key widget interactions, CPU/memory and background activity; run battery trials only as a matched pair.
- **Mode C — Charging:** Battery Saver OFF, at least one external power source true. Run targeted interaction, responsiveness, rendering, memory and background checks. Do not treat this as a discharge trial or allow charging to trigger extra Nimbule work.
- Verify normal Saver and charging/unplugging transitions with lightweight state snapshots and selected essential widget checks. Restore the owner's preferred Battery Saver state after controlled changes. Do not alter HyperOS restrictions or keep the device awake to force background work.
- Hold display brightness, refresh rate, network connectivity, audio state, launcher layout, widget sizes and starting thermal/battery conditions steady within each matched pair; record deviations. Use wireless ADB for unplugged trials with start/end captures only, and USB for installation/large traces.
- Use only deterministic synthetic photo/media fixtures in automated workloads. The benchmark photo fixture guard must be enabled and verified before any photo workload; never capture or log personal photo content. If the frozen baseline cannot provide fixture-only MediaStore access, limit its photo comparison to the existing synthetic fixture path and report actual MediaStore validation as candidate-only.
- Do not force-stop when simulating normal process absence. Never change lock-screen security, global thermal controls, battery overrides, or the owner's wallpaper.

## Comparison matrix

Run the same workload and repetitions against baseline and candidate. Preserve raw traces/screenshots only in ignored local `captures/m3/`; commit redacted summaries and schemas only.

| Area | Workload and checks | Measurements and evidence |
| --- | --- | --- |
| Startup | Existing wired/Saver-OFF matrix is retained; do not repeat it without a concrete reason. If startup is rerun, match baseline/candidate within one of Modes A/B/C. | TTID, TTFD where instrumented, distributions, failures, APK identity and actual power state. Keep host `am start -W` separate. |
| UI and widget interaction | Primary workload in Mode A; targeted Bus, Polaroid, timetable, clock and music checks in Modes B and C; keep two Rich instances | Per-tap target and state checks from `m1-run-home-widget-taps.ps1`; device event, receiver, operation, publication and visible-state boundaries kept separate. |
| Photo | Synthetic fixture shuffle, unchanged restore, resize, empty state; candidate-only guarded MediaStore fixture validation | Query/decode/render/publish counts, durations, dimensions, cache hit/miss, actual expected widget content. Never infer gallery behavior from the synthetic ContentProvider. |
| Music | 20 deterministic local/synthetic metadata transitions; unchanged callback, artwork change, A→B→A, pause/resume, rapid switch and duplicate Rich | Capture/decode/hash/save counts, state writes, per-provider dispatch, artwork identity, stale/partial recovery and visible track/art correctness. Clearly label synthetic publisher workload versus real MediaSession callbacks. |
| CPU and rendering | Short validated Perfetto traces around Bus, Polaroid, music and refresh burst workloads | App process/thread on-CPU, scheduler delay, frequency/core residency, Binder, GC, trace loss and available launcher FrameTimeline. Use operation spans/cookies; do not use whole trace-window CPU as operation cost. GPU frequency/memory are not utilization; power rails remain unavailable unless a successful source proves otherwise. |
| Memory | Process absent, initialized, activity foreground/background, widget updates; 10/25/50/100 updates and cooldown, repeat key workloads | App and `com.miui.home` PSS/RSS/swap PSS, Java/native heap and graphics where supported; RemoteViews payload separately. Absent process means “not running,” not 0 PSS. Launcher PSS is not Nimbule-attributed RAM. |
| Background | Mode A: interactive 30 min and screen-off 2 h, overnight where practical. Modes B/C: targeted equivalent short checks; charging is not a discharge test. | Start/end app-specific alarms/jobs/process/wakeup/network counters and widget publications; whole-device discharge only for unplugged modes. No continuous ADB polling. |
| Screen wake | Exercise 30 eligible cycles in Mode A; targeted wake/refresh checks in Modes B and C, including ordinary transitions where practical | Event delivery, operation outcome, publication and visible correctness; record actual power state and process state. Dynamic receiver absence is an accepted platform limit; explicit force-stop is a separate case. |
| Integrated correctness | Resize, restore where non-destructive, process recreation, all 10 provider types, permission-denied/partial synthetic cases | Expected content, accessibility, crash/ANR counts, stale artwork, duplicate or unrelated publications, errors and incomplete operations. |

## Run order and analysis

1. Verify artifact pair, same package/certificate, candidate build revision, daily/benchmark widget counts, fixture guard and device configuration. Keep the frozen baseline file read-only.
2. For each app variant, install/update only `app.nimbule.m0bench` with `adb install -r`; confirm package version, pulled APK SHA-256, permissions and 11 widget instances. Do not use connected-test installation if it can recreate the launcher layout.
3. Warm up each workload consistently, then collect the defined samples. Use identical fixture hashes, launcher dimensions and interaction steps. Capture visible state per interaction rather than treating a successful service call as visual success.
4. Run the primary suite in Mode A, then the targeted subset in Modes B and C. Use short traces for operation cost and separate matched unplugged runs for battery/background activity. Charging runs have no discharge interpretation. Start/end whole-device charge counter and temperature do not identify per-app energy use; report per-UID counters only when the device exposes valid deltas and describe their scope.
5. Alternate baseline/candidate order across repeated sessions where practical. Report sample count, median, p90/p95, maximum, failures, spread/uncertainty, device state, trace health and artifact hashes. Compare matched conditions; do not combine older APK hashes or different workload boundaries into one “before/after” claim.
6. Restore the M2 candidate to M0Bench after baseline trials using `adb install -r`, then verify the 11 benchmark and five daily widgets and their package identities. Do not modify `main` or the daily app.

## Existing tooling and outputs

- `scripts/m3-verify-apk-pair.ps1`: local APK package, revision, hash and signing-certificate preflight.
- `scripts/m3-run-startup.ps1`: after the selected APKs are installed, validates exact hashes, requires at least 25% battery and one explicit power mode (`SaverOnUnplugged`, `NormalUnplugged`, or `Charging`) using the actual Android battery and power snapshots both before and after. A state mismatch or mode change invalidates the run. Invoke only when a startup retest has a concrete reason; existing startup results remain unchanged. Cold mode stops only M0Bench; it does not clear app data. Raw output, traces and a run manifest stay in ignored `captures/m3/runs/`.
- `scripts/m1-capture-manifest.ps1`: run identity, installed APK equality, launcher/ART, battery snapshot and widget inventory.
- `scripts/m1-run-home-widget-taps.ps1`: guarded launcher targets, per-interaction state checks and input timing; command round-trip is not visible latency.
- `app/src/m0Bench/.../M0BenchDiagnosticsActivity.kt`: isolated direct provider, synthetic photo, music, refresh-burst and widget-memory workloads. Its direct invocation timings are not genuine launcher interaction latency.
- `macrobenchmark/src/main/.../NimbuleStartupBenchmark.kt`: startup workload definitions.
- `scripts/m1-analyze-traces.ps1` and `scripts/m1_trace_report.py`: current trace analysis; retain marker health and incomplete-trace rejection in the result.
- Raw device captures and manifests stay in ignored `captures/m3/`. The committed report must contain only fixture IDs/hashes and redacted aggregate results.

## Completion gate

M3 ends when matched startup, primary widget interaction/rendering, music/photo, memory, background, and controlled unplugged comparisons are either complete or classified as a concrete accepted device limitation; all critical widget behavior passes; no unsupported GPU/power claims remain; and the final report ranks verified regressions/improvements with uncertainty. Battery savings are not established by unchanged displayed percent or total-device discharge alone.

## Device-session progress (2026-12-02)

- USB ADB identified the Redmi 13 5G. The frozen baseline and M2.5 candidate were installed in place with `adb install -r`; each installed APK hash matched its recorded artifact. Run manifests record 11 M0Bench instances and five daily debug instances after each update. No daily package was modified. The candidate is currently installed.
- Enabled the M0Bench synthetic-photo fixture guard before any photo workload. Its result was verified from the app's diagnostic log. No personal photo workload or capture was run.
- At 11% charge, AndroidX rejected the startup workloads at preflight with `LOW-BATTERY` and requested at least 25% charge because low charge may throttle performance even while plugged in. No timing iteration from that attempt was accepted. The low-battery guard was not suppressed. Although AndroidX offers an error-suppression argument, it warns this compromises accuracy; M3's primary startup runs do not use it.
- At 28–29% charge the wired startup run reported Battery Saver **off** and USB powered. This remains a valid matched Mode C startup comparison; Mode A and Mode B startup comparisons are pending. Do not rerun the completed startup matrix solely to fill those modes.
- Startup measurement intentionally launched M0Bench repeatedly under Macrobenchmark; cold-start preparation force-stopped only `app.nimbule.m0bench`, never the daily app. The later baseline Bus interaction check did **not** launch or tap anything: it aborted before input because the frozen baseline's visible widget did not expose the guarded `bus_cycle` control. Therefore a matched baseline launcher-tap comparison is unavailable; the candidate's earlier 20/20 guarded route transitions remain candidate-only evidence.
- After that safe abort, the candidate was restored with `adb install -r`; the installed SHA-256 matched `1A01ADC462B7708BE21C842527B7F4630750CE37D90C07301EDF90419B3DF429`. No data was cleared or daily package touched.
- To distinguish test widgets in HyperOS's Add widgets picker, the M0Bench-only app label/icon and provider labels were changed to `Nimbule Test Bench` and unique `M0 …` names. The picker screenshot and accessibility tree show the new names and B-mark icon. This metadata-only M0Bench artifact has SHA-256 `90A83AE54353020F854F7F49C1B16F8F301E7B718C89EA10AC3FB3BC00C41B20`; it was installed with `adb install -r`. Startup measurements above remain tied to the earlier candidate artifact and hash, not this refreshed UI-metadata artifact. Daily Nimbule labels, icon and widget placements were left unchanged.
- The first post-update inventory found 12 M0Bench instances: the expected 11 plus a second M0Bench Bus instance. The extra tall Bus was identified by its provider and visible bounds, removed from the launcher, and the inventory rechecked at 11 M0Bench plus five daily widgets. The two M0 Rich instances remain because the M3 matrix explicitly exercises multiple Rich instances; the widget picker itself lists each provider only once. Screenshots remain local and are not committed.
- Mode C charging functional smoke: immediately before guarded interaction, Android reported USB power connected, battery status charging, and Battery Saver OFF. The single visible M0Bench Bus completed 3/3 expected transitions (Home → Ramwadi → Ma.Na.Pa → Home), returning to its starting route. The guarded evidence is in ignored `captures/m3/runs/charging-mode-smoke/`; its ADB tap round-trip durations are not widget latency, and this short smoke is not a discharge or energy result. The new metadata-only APK hash above was installed; the five daily widgets remained present.
- Mode A unplugged/Saver-ON functional smoke: Android reported USB/AC/wireless power all false, battery status discharging, Battery Saver ON, 37% charge, and temperature 32°C → 31°C. The guarded M0Bench Bus completed 3/3 expected transitions (Home → Ramwadi → Ma.Na.Pa → Home), returning to its starting route. Evidence is in ignored `captures/m3/runs/mode-a-saver-on/`; ADB input round trips are not widget latency. The runner now accepts an explicit `-DeviceSerial` so a second authorized transport for this same phone cannot redirect or block input.
- Mode B unplugged/normal-power check (2026-12-02): before input, Android reported `low_power=0`, Battery Saver OFF, AC/USB/wireless power all false, discharging status and 36% charge. The launcher hierarchy showed page 6/6, exactly one M0Bench Bus cycle control, and its associated accessible stop label at Home. The guarded runner verified the target immediately before and after each input and skipped screenshots for privacy. Three taps with 400 ms settling and one isolated tap with 1,500 ms settling all left the accessible route state at Home (0/4 expected transitions); these are failed functional checks, not latency measurements. Evidence is in ignored `captures/m3/runs/mode-b-normal/` and `mode-b-normal-diagnostic/`. Battery Saver was restored to the owner's usual ON setting and verified, with all external power sources still false (36%, 32°C). Do not interpret the host ADB input round-trip values as widget latency or claim Mode B interaction passed.
- Follow-up control check in Mode A (Battery Saver ON, unplugged, 2026-12-02): one guarded tap changed the accessible stop Home → Ramwadi. On a later wireless ADB transport, two guarded taps from Ramwadi left the accessible state unchanged; at that point the stop remained Ramwadi. Evidence is in ignored `captures/m3/runs/mode-a-control-check/` and `mode-a-restore-home/`. This intermittent result means the earlier 3/3 Mode A smoke is valid for that run but does not establish repeatable tap reliability. The later diagnostic reset to Home is recorded below. No daily widget or app data was changed; no screenshots were captured.
- Receiver-versus-launcher control check (Mode A, Battery Saver ON, unplugged, 2026-12-02): after reconnecting on the current wireless ADB port, one shell-invoked M0Bench diagnostic cycle changed Ma.Na.Pa → Home, exercising the same private cycle receiver and publisher without a launcher tap. A subsequent single guarded launcher tap changed Home → Ramwadi. A two-cycle diagnostic reset was then issued, and Android CLI accessibility hierarchy confirmed the benchmark stop at Home. This confirms that both code paths can succeed; it does not explain earlier no-op inputs or establish repeatable tap reliability. No screenshot was captured, and no daily package or widget was changed.
- Benchmark-only Bus diagnostics added on the M3 branch: receiver entry, previous/new route, PID, operation ID, render start/end, target instance IDs, `updateAppWidget` call start/return and terminal outcome are emitted as `NimbuleM1` events only for the isolated M0Bench package. Existing Perfetto sections remain around receiver, rendering and update calls. A returned AppWidgetManager call is recorded as publication-call completion, not launcher-visible completion.
- Guarded launcher runner v3 now waits for route state up to a bounded timeout, records observation time and receiver/route/publication markers, classifies missing input/receiver evidence, state mutation, publication, presentation and observation failures, preserves partial CSV plus a run manifest, and exits nonzero for any failed or missing Bus transition. Twenty focused PowerShell guard/classification/correlation tests pass; script parsing and `git diff --check` pass.
- Final local validation for this diagnostic change: 143 Debug unit tests pass; `:app:assembleM0Bench` and `:app:lintM0Bench` succeed. Lint reports 54 warnings and no errors. The built `app.nimbule.m0bench` APK is SHA-256 `E4CDF16576B9C9D7EB9D161E2D14B799F4C4C30E0306D9324ABE7A5D8EA4C5BD` (version code 52, `0.9.20-m0bench`). It was not installed: the phone was asleep/locked and wireless ADB had disconnected. The last confirmed device state was Battery Saver ON, unplugged, and the M0Bench Bus at Home; the new marker path therefore still needs a live device run.

### Wired startup comparison (2026-12-02)

At 28–29% battery, USB-powered, Battery Saver OFF, with the observed thermal status 0, the frozen baseline and M2.5 candidate each completed 20 TTID samples for hot/None, warm/Default, warm/None and cold/None with shader caches retained. The baseline and candidate APKs matched their recorded hashes; 11 M0Bench and five daily widgets were preserved. These are Mode C charging results; Modes A and B remain pending. Do not repeat this startup matrix solely to fill those modes.

| Startup mode | Baseline TTID median (min–max) | Candidate TTID median (min–max) | Samples |
| --- | ---: | ---: | ---: |
| Hot / None | 142.2 ms (111.4–167.1) | 151.7 ms (129.4–238.2) | 20 each |
| Warm / Default | 314.9 ms (249.3–452.0) | 319.5 ms (260.6–534.9) | 20 each |
| Warm / None | 300.5 ms (267.4–406.7) | 294.5 ms (258.5–369.2) | 20 each |
| Cold / None, shaders retained | 846.2 ms (801.8–1089.2) | 821.2 ms (576.5–1001.1) | 20 each |

The initial class invocation for each build had one failed cold method: baseline lacked the shader-cache-drop broadcast; candidate reached cold mode while the M0Bench process was already running. The three non-cold methods each completed fully. Cold was then rerun as an isolated method with the documented shader-retention argument; candidate cold passed after stopping only the benchmark process. The failed partial candidate cold attempt produced 17 traces without an accepted TTID distribution; those traces are excluded from the table.

Perfetto Trace Processor successfully queried app-process scheduler slices in all accepted traces. App-process CPU time per iteration (trace-window process CPU, not just a renderer function) was:

| Startup mode | Baseline median / p95 | Candidate median / p95 |
| --- | ---: | ---: |
| Hot / None | 65.2 / 158.2 ms | 59.9 / 142.4 ms |
| Warm / Default | 197.8 / 498.6 ms | 205.5 / 472.2 ms |
| Warm / None | 204.4 / 396.4 ms | 189.4 / 316.2 ms |
| Cold / None, shaders retained | 1705.4 / 2122.5 ms | 1446.2 / 1993.4 ms |

These samples do not establish a meaningful improvement: medians are close, tails are broad, baseline and candidate were run sequentially rather than alternating, and temperatures varied between sessions. The three non-cold candidate methods were run with the shader-retention argument; that argument only changes cold shader-cache handling. Perfetto reported `power_rail_empty_packet: 1` in every imported trace, so power-rail and energy data remain unavailable. The accepted CPU scheduler queries returned rows successfully; no GPU utilization or app-specific energy claim is made.

The artifact preflight and startup comparison are complete. Other M3 device comparisons remain pending. Device mutations were limited to in-place M0Bench baseline/candidate updates, enabling its synthetic-photo guard, and benchmark-only startup launches/stops. The daily app, its five widgets, and all eleven M0Bench widget instances were preserved.
