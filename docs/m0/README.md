# Nimbule M0 evidence pack

**Status:** M0 research accepted; M1.0 isolated install and B3 widget-size setup verified. **Evidence cut:** 2026-11-29. **Production application source anchor:** `23055e09cabd7144a6c3c4949ef580533006bee3`; benchmark-only build configuration and diagnostic are documented in the current source.

This pack records device-specific engineering requirements and M1 preparation. The daily debug APK's signer does not match the local default debug key. The standard optimized release artifact is unsigned and remains uninstalled. The separate release-like profileable package, `app.nimbule.m0bench`, is installed with all 10 unique widget types placed (11 instances because Music Rich is duplicated); the five daily app widgets remain untouched. Startup measurements and limitations are recorded in [`M1_0_BENCHMARK_RESULTS.md`](M1_0_BENCHMARK_RESULTS.md); see `M1_MEASUREMENT_PLAN.md` for remaining work.

Documents: `M0_REPORT.md`, `DEVICE_PROFILE.md`, `DEVICE_CAPABILITY_MATRIX.md`, `SOURCE_CODE_COVERAGE.md`, `APPLICATION_ARCHITECTURE.md`, `EVENT_AND_EXECUTION_MATRIX.md`, `CPU_GPU_MEMORY_POLICY.md`, `POWER_AND_BACKGROUND_POLICY.md`, `FUNCTIONAL_REQUIREMENTS.md`, `DOCUMENTATION_REFERENCES.md`, `EVIDENCE_INDEX.md`, `OPEN_QUESTIONS.md`, `M1_MEASUREMENT_PLAN.md`, `M1_0_BENCHMARK_RESULTS.md`, `M1_3_WIDGET_RESULTS.md`, and `M0_EXIT_CHECKLIST.md`.

Personal data policy: no device serial, notification text, photo identifiers/URIs, calendar content, account identifiers, private signing keys, or broad unfiltered system dumps belong in this pack.
