# Device capability matrix

| Area | Established | Limitation / Nimbule relevance |
|---|---|---|
| CPU | 6×A55 + 2×A78 topology and configured frequency limits; WALT historically observed | Let scheduler choose cores. No affinity/frequency forcing. App affinity observation is state- and build-specific. |
| GPU | Adreno 613; Vulkan 1.3/GLES 3.2 runtime-reported | No reason for Nimbule to adopt direct APIs. Trace actual UI/composition if a measured issue warrants it. |
| RAM | 5.53 GiB reported; historical swap/zram present | Per-app PSS is a point-in-time sample. Need heap/native/graphics/launcher measurements under controlled workload. |
| Widget payload | Live AppWidget host dump lists five providers and ~4.32 MiB combined serialized bitmap payload at that snapshot | This is payload accounting, not app PSS or exact memory residency. Individual configured dimensions/page positions unavailable. |
| Storage | F2FS observed; vendor UFS specification; one exploratory throughput run | Do not treat the throughput test as storage-device specification. Writes should be minimized by semantic necessity. |
| Battery | Battery level/voltage/temp/current properties and Perfetto battery counters supported | Total-device measurements do not establish Nimbule-attributed energy. Rail/per-app energy attribution not established. |
| Thermal | `dumpsys thermalservice` returned status 0 but no current temperature entries in this pass | Does not prove all sensors or API headroom are supported. No permanent polling recommended. |
| Tracing | Perfetto v49 advertises ftrace, process/system stats, Android power, GPU memory, heapprofd, Java heap, packages, SurfaceFlinger sources | Source advertisement does not ensure permission, event availability, or reliable per-app attribution. |
| HyperOS | Current firmware and HOME package `com.miui.home` observed | OEM scheduling behavior must be tested on-device; AOSP docs alone do not establish Xiaomi behavior. |

### RemoteViews memory planning

Android 17 documentation describes a widget bitmap memory cap for apps targeting API 37+, estimated at six times boot display width×height. Applying 1080×2460 gives about 15.2 MiB. This is future/API-target-specific policy, not a current API 36 target hard limit and not a recommended budget. Confirm dimensions and target behavior when relevant.
