# Nimbule M5 Foundation Summary

Date: 2026-12-17
Source baseline: `ef328f864f9a9ea23dcf4c085e974be2e7074aec`

## Milestone status

| Milestone | Scope | Status |
| --- | --- | --- |
| M5.0 | Device and engineering baseline | Complete |
| M5.1 | Wallpaper safety and build integrity | Implemented and validated; see milestone report |
| M5.2 | Smart Glance reliability | Implemented; genuine notification acceptance remains with user |
| M5.3 | Music responsiveness and artwork correctness | Implemented and reviewed; real-player acceptance remains with user |
| M5.4 | Transit software reliability | Implemented and reviewed; timetable validation was explicitly excluded |
| M5.5 | Performance and widget publication | Implemented and independently approved; measurements were limited and not proof of broad speed gains |
| M5.6 | Memory lifecycle and diagnostics | Implemented and reviewed; cache-trim callback and visual checks remain unverified |
| M5.7 | Integrated benchmarks and foundation acceptance | Automated startup baseline complete; independent review and user's manual acceptance pending |

The foundation is **not yet declared accepted**. Complete the independent review and user acceptance checklist before starting M6 research or implementation.

## Automated evidence

- Debug unit suite: 222 passed, 0 failures/errors/skips on a forced rerun.
- Debug lint: passed with 75 warnings and 0 errors.
- Debug and isolated M0Bench targets build; Macrobenchmark instrumentation build succeeds.
- Four connected startup benchmark cases passed, 20 iterations each (80 measured launches). Results and conditions are in [M5.7 Integrated Benchmarks](M5_7_INTEGRATED_BENCHMARKS.md) and [machine-readable startup results](M5_7_STARTUP_RESULTS.csv).
- The benchmark target was isolated `app.nimbule.m0bench`, not the daily debug package. Shader-cache dropping was disabled because HyperOS did not deliver the helper broadcast; the cold result is cold process with shader cache retained.
- Daily package remains `app.nimbule.debug`, version `0.9.24-debug`, code 56. Its installed APK matched the local APK during validation; notification-listener authorization and widget provider records remained present.
- Startup results are initial-display latency, not fully-drawn latency. No interactive frame, live widget publication, GPU workload, or energy benchmark is claimed.

## Next checkpoint: manual acceptance

Use [M5_MANUAL_ACCEPTANCE_CHECKLIST.md](M5_MANUAL_ACCEPTANCE_CHECKLIST.md) to test normal daily use and report any visual or behavior problems. Screenshots are useful; hide private notification or message content before sharing. Timetable timing checks are explicitly excluded. Do not start M6 until the manual acceptance and independent review are complete.

## User's standing boundaries

- Use the existing debug app for normal device tests.
- No unnecessary release signing, private-key work, or package migration.
- Do not uninstall the daily app, clear its data, remove widgets, or change wallpaper/settings without explicit request.
- Do not audit, verify, or change bus/metro timetable accuracy or timing offsets.
- No CI/CD.
- Wait for manual acceptance and review before M6.
