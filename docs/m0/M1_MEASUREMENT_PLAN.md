# M1 measurement plan (planned, not executed)

## Freeze and safety

Record source commit, APK SHA-256, build variant, signing certificate public-certificate digest, package/version, tool versions, firmware, app permissions, widget providers/host state, battery/thermal state, network and launcher. Do not uninstall or replace the existing package. Use a separately identified verification build only after deliberate installation planning; protect data and widget placement. Keep raw user data local and redact before any report.

## Controlled comparison

Compare an unchanged baseline and one change at a time, with same device, launcher, screen refresh/brightness, network, battery range, ambient conditions, widget placements and interaction script. Reboot/cool down only when the protocol calls for it. Repeat enough runs to report median and spread; distinguish measurement uncertainty from actual change. No arbitrary pass threshold until the user defines freshness/performance requirements.

## Capture dimensions

- Build: clean/incremental wall time and task execution; APK/AAB and DEX sizes.
- Runtime: cold/warm startup, widget update latency, CPU time/frequency/scheduler, ANRs/errors, Binder work.
- Memory: app PSS, Java/native heap, graphics, peak during decode, launcher PSS, widget bitmap payload and retention after repeated updates.
- Background: scheduled jobs, alarms and wakeups; network bytes/requests; receiver/process lifecycle.
- Power: total-device charge/current/voltage counter over controlled idle and scripted workloads; temperature/thermal state; report no per-app attribution unless supported.
- Function: manual shuffle, screen events, permissions revoked, offline weather, calendar empty/denied, music active/idle, wallpaper schedule, bus action, reboot/update.

Use ADB dumpsys and Perfetto sources confirmed available on this firmware, recording denied/unavailable counters instead of bypassing restrictions. Separate total-device traces from app-attributed evidence. Do not publish notification contents, calendar data, photo names/URIs, serial, account IDs or full system dumps.
