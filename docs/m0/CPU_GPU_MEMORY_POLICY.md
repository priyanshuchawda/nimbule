# CPU, GPU and memory policy

## CPU

SM4450 combines six efficiency Cortex-A55 cores with two performance Cortex-A78 cores. Android/WALT scheduling should select suitable cores. Do not set affinity, frequency or priority based on another diagnostic process's snapshot. Keep main-thread work short, perform provider/network/decode work off-main, serialize bitmap rendering, and coalesce duplicate requests where current code permits. Measure CPU time, scheduling, wakeups and thermals before optimization.

## Graphics

Activities use Compose/HWUI. Widget renderers use Android Canvas and Bitmap/RemoteViews in source. Canvas over a software bitmap is CPU rasterization; a displayed bitmap may later be composited by launcher/system graphics. No direct Vulkan/OpenGL renderer or compute workload is justified by the GPU spec alone.

## Memory

An ARGB_8888 640×640 bitmap occupies 1,638,400 bytes (about 1.56 MiB) for pixels alone. This excludes decode intermediates, allocator overhead, IPC/RemoteViews transport and launcher retention. A device dump counted ~4.32 MiB serialized bitmap payload across five hosted widget instances at one instant; it is not PSS. Measure app PSS, Java/native heap, graphics, peak decode memory, launcher PSS, Binder/update payload and repeated-update retention separately. Do not switch formats or downsample without visual and memory evidence.

Android 17's documented target-37+ widget memory enforcement is prospective; at 1080×2460 the 6× formula is ~15.2 MiB. It is not the app's full process memory budget.
