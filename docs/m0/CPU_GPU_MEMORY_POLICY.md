# CPU, GPU and memory policy

## CPU

SM4450 combines six efficiency Cortex-A55 cores with two performance Cortex-A78 cores. Android/WALT scheduling should select suitable cores. Do not set affinity, frequency or priority based on another diagnostic process's snapshot. Keep main-thread work short, perform provider/network/decode work off-main, serialize bitmap rendering, and coalesce duplicate requests where current code permits. Measure CPU time, scheduling, wakeups and thermals before optimization.

## Graphics

Activities use Compose/HWUI. Widget renderers use Android Canvas and Bitmap/RemoteViews in source. Canvas over a software bitmap is CPU rasterization; a displayed bitmap may later be composited by launcher/system graphics. No direct Vulkan/OpenGL renderer or compute workload is justified by the GPU spec alone.

## Memory

An ARGB_8888 640×640 bitmap occupies 1,638,400 bytes (about 1.56 MiB) for pixels alone. This excludes decode intermediates, allocator overhead, IPC/RemoteViews transport and launcher retention. A device dump counted ~4.32 MiB serialized bitmap payload across five hosted widget instances at one instant; it is not PSS. Measure app PSS, Java/native heap, graphics, peak decode memory, launcher PSS, Binder/update payload and repeated-update retention separately. Do not switch formats or downsample without visual and memory evidence.

Earlier Android versions also account for bitmap bytes in RemoteViews and report over-limit conditions; Android 17 changes target-37+ behavior to strict update rejection and documents additional bitmap/icon accounting. The live 4.32 MiB total is serialized payload across five hosted widget instances in the older APK, not app PSS, total launcher RAM, or the same object as an individual update budget. See `DEVICE_CAPABILITY_MATRIX.md`.

### M1 graphics and memory capture

If device sources permit, capture GPU frequency/activity, GPU memory, SurfaceFlinger layers/frame timeline, CPU time for software bitmap rendering, native/Java heap, and app/launcher PSS separately. A direct Perfetto write to `/data/local/tmp` failed with permission denied, but the official Android CLI System Tracing command successfully captured and pulled traces. The initial 2.5-second trace had scheduler and CPU-frequency rows, no GPU counters or Nimbule process slices, and an empty power-rail packet. A later foreground trace of profileable B3 included `app.nimbule.m0bench` and three scheduler slices totaling 0.879 ms across 8.568 seconds; it still had no GPU counters and an empty power-rail packet. These are capture-path/source checks, not app performance or energy results. Compare widget payload bytes separately from host process memory.
