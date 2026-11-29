# Device profile

Evidence cut 2026-11-29. Device serial intentionally omitted.

| Attribute | Evidence |
|---|---|
| Product/model | Redmi 13 5G India, 2406ERN9CI; runtime fingerprint identifies `breeze_in` |
| SoC | Qualcomm SM4450 / Snapdragon 4 Gen 2 (device research plus vendor product documentation) |
| CPU | 8 cores: 6 Cortex-A55 (0–5, configured max 1.9584 GHz), 2 Cortex-A78 (6–7, configured max 2.304 GHz); WALT observed in prior capture |
| GPU | Adreno 613; runtime reports Vulkan 1.3 and GLES 3.2 |
| OS | Android 16, API 36; HyperOS OS3.0.304.0.WNUINXM |
| Security patch | System 2026-10-01; vendor 2026-02-01 |
| Kernel / policy | 5.10.246-android12-9; SELinux enforcing; verified boot green/locked in historical capture |
| Memory | 5.53 GiB RAM reported; historical 6 GiB swap and zram0 observed; internal zram details restricted |
| Storage | `/data` F2FS observed; Xiaomi advertises 128 GB UFS 2.2 (manufacturer spec, not handset-measured physical flash identification) |
| Display | 1080×2460, 440 dpi; 30–120 Hz enumerated; historical capture observed 60 Hz |
| Battery | Xiaomi advertised typical 5030 mAh; actual usable capacity unknown |

Historical exploratory storage test: 256 MiB O_DIRECT reported 690.5 MB/s sequential read, 225.6 MB/s write, 4,968/6,271 4K random read/write IOPS. This is not a standardized or raw-UFS benchmark. Historical synthetic CPU loads sampled up to 54.8°C at a sysfs CPU sensor, 48.1°C GPU and 36°C battery; the exact junction-temperature interpretation is not established. Do not infer daily app thermals from it.

Live app-scoped probe observed a process affinity mask of CPUs 0–3,6–7; it is a snapshot of the older installed debug APK, not a guaranteed scheduling policy for every state or the current source build.
