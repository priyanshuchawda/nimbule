# Power and background policy

Goal: preserve feature semantics while minimizing unnecessary frequency and duration of work. Do not use permanent polling, a foreground service, wake locks or forced CPU settings for widget freshness.

| Work | Current source policy | M0 constraint |
|---|---|---|
| Photo | Screen/unlock and manual events; bounded rendering | Event-driven; no periodic photo scan. Document process-death receiver limitation. |
| Clock | Interactive minute updates; RTC minute scheduling | Avoid redundant tick paths; don't change until behavior/latency measured. |
| Music | Media events plus conditional 5-minute wake-up fallback | Verify fallback necessity and actual wakeups before altering. |
| Wallpaper | Conditional day-part RTC_WAKEUP alarm | Preserve configured behavior; evaluate whether a non-wakeup alternative meets requirements. |
| Weather | 30-minute constrained WorkManager | WorkManager is inexact; define freshness SLA before reducing frequency. |
| Calendar | 30-minute WorkManager | Define acceptable event staleness and assess event-driven provider options. |
| Startup | Several subsystems initialize | Measure cold process work and gating by widget presence. |

Live ADB reports charging at 53%, 3.897 V and 37.0°C at capture; this single reading is not an energy or temperature benchmark. Battery/Perfetto counters are available, but per-app rail attribution is unestablished. Do not add battery polling to the app.
