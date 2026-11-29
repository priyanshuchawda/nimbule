# Documentation references

Official references checked 2026-11-29. AOSP guidance describes Android platform behavior; it does not establish Xiaomi-specific HyperOS behavior. Links identify the relevant API/topic; consult current revision if implementation starts later.

| Topic / engineering decision | Official reference |
|---|---|
| Android 16 behavior changes | [Android 16 behavior changes](https://developer.android.com/about/versions/16/behavior-changes-all) |
| Broadcast lifetime, `goAsync`, `PendingResult.finish` | [BroadcastReceiver API](https://developer.android.com/reference/android/content/BroadcastReceiver) |
| Broadcast ANRs | [Diagnose and fix ANRs](https://developer.android.com/topic/performance/anrs/diagnose-and-fix-anrs) |
| Process lifecycle | [Processes and app lifecycle](https://developer.android.com/guide/components/activities/process-lifecycle) |
| Cached process freezer | [AOSP cached-app freezer](https://source.android.com/docs/core/perf/cached-apps-freezer) |
| LMKD | [AOSP LMKD](https://source.android.com/docs/core/perf/lmkd) |
| cgroups/task profiles | [AOSP cgroups](https://source.android.com/docs/core/perf/cgroups) |
| Widget update lifecycle | [Advanced app widgets](https://developer.android.com/develop/ui/views/appwidgets/advanced) |
| App widgets | [App widgets overview](https://developer.android.com/develop/ui/views/appwidgets) |
| Android 17 target-37 widget memory policy | [Android 17 behavior changes: widget memory](https://developer.android.com/about/versions/17/behavior-changes-17#memory-limit-widget) |
| Glance update and memory guidance | [Glance AppWidget updates and memory](https://developer.android.com/agents/skills/system/glance-appwidget-updates-and-memory/skill) |
| Persistent background work | [WorkManager persistent work](https://developer.android.com/develop/background-work/background-tasks/persistent) |
| Alarm policies | [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms) |
| Power restrictions | [Power management](https://developer.android.com/topic/performance/power/power-details) |
| Partial photo access | [Android 14 selected photos access](https://developer.android.com/about/versions/14/changes/partial-photo-video-access) |
| Battery / thermal APIs | [BatteryManager](https://developer.android.com/reference/android/os/BatteryManager), [PowerManager](https://developer.android.com/reference/android/os/PowerManager) |
| Perfetto battery counters | [Battery counters](https://perfetto.dev/docs/data-sources/battery-counters) |
| Perfetto CPU frequency | [CPU frequency data source](https://perfetto.dev/docs/data-sources/cpu-freq) |
| dumpsys | [Android dumpsys](https://developer.android.com/tools/dumpsys) |
| Hardware accelerated rendering | [Hardware acceleration](https://developer.android.com/develop/ui/views/graphics/hardware-accel) |
| Canvas / graphics architecture | [Canvas API](https://developer.android.com/reference/android/graphics/Canvas), [AOSP graphics architecture](https://source.android.com/docs/core/graphics/architecture) |
| Compose performance | [Compose performance](https://developer.android.com/develop/ui/compose/performance) |
| Device product specification | [Xiaomi Redmi 13 5G specs](https://www.mi.com/in/product/redmi-13-5g/specs/) |
| SoC specification | [Qualcomm Snapdragon 4 Gen 2 brief](https://docs.qualcomm.com/doc/87-64330-1/87-64330-1_REV_B_Snapdragon_4_Gen2_Mobile_Platform_Product_Brief.pdf) |
| Xiaomi HyperOS widget guidance | [Xiaomi developer widget docs](https://dev.mi.com/xiaomihyperos/documentation/detail?pId=1584) |

## Limits relevant to decisions

- Broadcast/process contracts permit process death and do not guarantee dynamically registered receiver delivery if the process is absent.
- WorkManager periodic work is deferrable/inexact; it is not a clock-like exact freshness guarantee.
- Vendor claims describe product capability, not runtime measurement.
- Android 17 widget memory policy is not a current target-36 enforcement result.
- Public AOSP docs do not prove HyperOS's exact process scheduling decisions.
