# Nimbule M0 evidence pack

**Status:** M0 research accepted with closure corrections; M1.0 installation/build identity gates remain. **Evidence cut:** 2026-11-29. **Application source anchor:** `23055e09cabd7144a6c3c4949ef580533006bee3`; docs closure follows at the current documentation commit.

This pack records device-specific engineering requirements and M1 preparation; it does not claim performance results. The phone has an older debug APK whose signer does not match the local default debug key. A current optimized release artifact was built but is unsigned and was not installed. Use an isolated release-like benchmark package for M1; see `M1_MEASUREMENT_PLAN.md`. Keep the daily install/data/widget placements untouched.

Documents: `M0_REPORT.md`, `DEVICE_PROFILE.md`, `DEVICE_CAPABILITY_MATRIX.md`, `SOURCE_CODE_COVERAGE.md`, `APPLICATION_ARCHITECTURE.md`, `EVENT_AND_EXECUTION_MATRIX.md`, `CPU_GPU_MEMORY_POLICY.md`, `POWER_AND_BACKGROUND_POLICY.md`, `FUNCTIONAL_REQUIREMENTS.md`, `DOCUMENTATION_REFERENCES.md`, `EVIDENCE_INDEX.md`, `OPEN_QUESTIONS.md`, `M1_MEASUREMENT_PLAN.md`, and `M0_EXIT_CHECKLIST.md`.

Personal data policy: no device serial, notification text, photo identifiers/URIs, calendar content, account identifiers, private signing keys, or broad unfiltered system dumps belong in this pack.
