# Functional requirements baseline (M0 draft)

These requirements preserve observed behavior. Numeric timings are proposed targets from the owner review, not measured facts. Use them for M1 comparisons only after confirming controlled workload and feasibility; do not change behavior solely to meet a target.

| Feature | Required behavior | Boundaries / open acceptance |
|---|---|---|
| Polaroid | Manual shuffle proposed ≤500 ms under controlled conditions; one refresh per eligible screen/unlock cycle; preserve last valid image on transient failure | No polling, wake-capable alarm, foreground service or wake lock. Dynamic receiver cannot guarantee delivery after process death/force-stop. Measure tap-to-update request separately from visible host refresh. |
| Clock | Correct minute while home screen is visible | Verify minute-boundary display and screen-off scheduling behavior. |
| Music | Proposed ≤1 s after Nimbule receives a relevant media event; controls remain functional | Retain conditional fallback until HyperOS necessity/energy measured; report mutex path and optimistic path separately. |
| Weather | Retain last successful cached data and initially preserve 30-minute periodic policy | Do not tune cadence before baseline; measure freshness/network state separately. |
| Calendar | Display permitted events and initially preserve 30-minute fallback | Handle revoked permission/empty result; keep event contents out of diagnostics; confirm IST/all-day UTC policy. |
| Wallpaper | Honor enabled day-part schedule and manual controls | Preserve existing behavior initially; record visible correctness and refresh cascade; no scheduling when disabled. |
| Bus | Proposed ≤500 ms from widget action receipt to update request under controlled conditions | Without location permission, use saved/default value. |
| Notification preview | Process only user-authorized listener data | Sensitive text remains local and excluded from reports/backups according to source rules. |
| All widgets | Preserve existing appearance; zero crashes/ANRs in controlled regression workload | Gate work on demand where possible; preserve placement/data for compatible updates. Force-stop behavior follows Android restrictions. |

All timing values are proposed acceptance goals, not guarantees or M0 results. Capture median, p90/p95, failures and workload conditions.

Target baseline in source: min API36, target36, compile37.1. Installed binary differs; see `OPEN_QUESTIONS.md`.
