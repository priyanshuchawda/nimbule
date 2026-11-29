# M0 exit checklist and M1 gates

| Item | Classification | Evidence / next action |
|---|---|---|
| Redmi hardware identity/topology and relevant constraints | **Verified** | Existing provenance-linked research plus targeted live ADB; no further general hardware pass required |
| RAM and swap facts/units | **Verified** | Live `/proc/meminfo` raw KiB values and conversions recorded; historical free/available values retained as time-dependent snapshots |
| Launcher and ART versions | **Verified** | Exact package/version recorded in device profile and evidence index; refresh for M1.1 |
| Widget host count and aggregate payload | **Verified** | Five B0 instances, 4,529,200 serialized payload bytes; explicitly not PSS/RAM |
| Per-instance B0 widget dimensions | **Accepted limitation** | Not available in inspected shell dump. B3 test-variant sizes were collected in M1.0; B0 placements and signing were left untouched. |
| Relevant official API constraints/references | **Verified** | Added Android 17 memory, widget sizing, Macrobenchmark, signing, bitmap, battery and Perfetto sources |
| Production Kotlin file path inventory | **Verified** | 84/84 paths match; 38 focused cross-cutting files detailed, 46 leaf/other files indexed and deferred |
| Event/wake/background inventory | **Verified** | Source paths include startup, wallpaper cascade, Bluetooth, clock/music, photo, WorkManager and alarms; runtime frequency belongs to M1 |
| Functional behavior and numeric timing goals | **Accepted for measurement proposal** | <500ms shuffle and <1s media event are proposed targets; start/end definition and feasibility must be approved before scoring |
| M0 broad device research | **Accepted limitation** | Existing report is sufficient; no cache/UFS/NPU or broad HyperOS investigation required |
| Installed B0 identity and signer | **Verified; compatibility unresolved** | APK hash/cert recorded; B0 signer differs from local default debug cert; do not replace daily app |
| Current-source release build | **Verified artifact only** | R8 release build succeeded at source anchor; artifact is unsigned and not installed |
| B0 process/energy observations as current-source baseline | **Accepted limitation** | B0 is an older build; do not attribute its measurements to current source |
| Release-like current-source installation for benchmark | **Verified** | `app.nimbule.m0bench` installed separately, non-debuggable and shell-profileable; signer and APK hash verified; B0 left intact. |
| B3 test widget layout/sizes | **Verified** | Eleven instances across ten provider types are recorded on MIUI Home (Music Rich is duplicated); per-instance options were queried from benchmark app context. Owner reports pages 4–6. B0 placements were not changed; B0 per-instance sizes remain deferred. |
| Perfetto capture path | **Verified** | Official Android CLI saved and pulled a short trace; direct `/data/local/tmp` attempt was denied |
| App-specific/GPU/power Perfetto sources | **Partially verified; workload validation deferred** | Foreground B3 trace included the target process and three short scheduler slices; no GPU counters, power rails unavailable in that capture. Revalidate during controlled workload. |
| Per-app power attribution | **Accepted limitation** | Use total-device counters plus app-attributed CPU/network/wakeup signals; make no app-energy claim without a supported source |
| M0 documentation consistency | **Verified after checks** | Relative links, 84 source paths and claimed detailed count checked before commit |

## Disposition

**M0 research accepted and closed with documented limitations.** M1.0 has a separate installed release-like artifact, verified package/signature, and eleven B3 widget instances across ten provider types with host-reported sizes. M1.1 device setup was captured; M1 workloads remain to be measured. B0 is installed and untouched. A foreground Perfetto trace captured B3 process scheduling, but GPU counters and rail data were absent; omit those metrics unless later captures verify them.
