# V3 Transit T5 — Schedule match selection

## Scope

T5 changes candidate selection in the existing 165/133A live GPS-to-timetable matcher. The projection, score formula, confidence thresholds, schedule-delay calculation, stop selection, and output remain unchanged.

## Change

- Replace allocation of a candidate list followed by a full score sort with a single pass that retains the best and second-best candidates.
- Preserve encounter-order tie behavior: only a strictly lower score replaces the current best or second best, matching the stable ordering produced by `sortedBy(score)`.
- Confidence still uses the score gap between the best two candidates and the existing cross-track/time thresholds.

Candidate selection changes from O(n log n) sorting plus a candidate collection to O(n) selection with at most two retained candidate objects. This is a complexity and allocation reduction; no device runtime improvement is claimed.

## Files

- `app/src/main/java/app/nimbule/data/PmpmlBusScheduleResolver.kt`
- Existing live matcher tests in `app/src/test/java/app/nimbule/data/PmpmlBusScheduleResolverTest.kt` cover a single clear match and equally plausible trips that must remain uncertain.

## Verification

- Full JVM unit tests, Android lint, and debug APK assembly passed in the current workspace.
- No live API observations or physical-device matching accuracy study were performed.
