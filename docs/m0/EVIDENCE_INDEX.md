# Evidence index

Evidence cutoff 2026-11-29. Research root: `C:\Users\Admin\Desktop\redmi13\android-device-intelligence\reports\redmi-13-5g` (local, not copied wholesale into this repository).

| Evidence | Local path / identity | Classification |
|---|---|---|
| Master device corpus | `MASTER_DEVICE_KNOWLEDGE.md`; SHA-256 `6d107aa9133b67fc2bea16f9d25e63b21e19bad4fc8737c5e53b2d75d0fef3dd`; 100,609 lines | Imported historical evidence corpus; not fully reread line by line in this pass |
| Hardware profile | `HARDWARE_PROFILE.md`; SHA-256 `a09e03709ddc067f4be44ad82d9529748293061adb748d42d4294db09fcc49c2` | Consolidated device facts |
| Gap matrix | `PHASE2_GAP_MATRIX.md`; SHA-256 `7294bf6a01ad74dd74d579826f2221e3f2e404bffb9541d2c633c5b4e4ce5` | Historical availability and gaps |
| Evidence index | `EVIDENCE_INDEX.md`; SHA-256 `174360df3ab9b84b8cd8a6c9db1d28a1f3a270165f80ab634e8744c0950e2ea8` | Historical evidence mapping |
| Sources | `SOURCES.md`; SHA-256 `ba9f90b2de060293ddb035254d9e58086723c47bcf8415604dcd0f309ee0d6e0` | Manufacturer/document references |
| Probe manifest | `raw-redacted` ADB command manifest; SHA-256 `410801431b784b9b8558bad518fbcf1a05be1423a9e0d6e99cdfa7ceffda39c1` | 839 probes: 648 complete, 152 unavailable, 39 permission denied; capture Nov 28 2026 |
| Structured profiles | `structured/` | 36 JSON profiles |
| Current device session | Read-only ADB, 2026-11-29; serial omitted | Runtime verified, app state from older installed debug APK |
| Source checkout | Git commit `23055e09cabd7144a6c3c4949ef580533006bee3` | Source verified; same as origin/main at check |

The prior Phase 2 OTA ZIP path mentioned in earlier notes was checked and is absent after the user-requested Recycle Bin action. No ROM was inspected or flashed. Raw output, broad package/activity/alarm dumps, personal notification/calendar/photo content, serial, process identifiers and timestamps are intentionally not reproduced here.
