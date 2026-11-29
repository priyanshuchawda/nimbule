# Open questions and disposition

Evidence cut 2026-11-29. M0 has no remaining broad hardware research requirement.

## Verified

- Current source/app configuration differs from the installed debug package (B0); package metadata, hashes and public signer certificates are in `EVIDENCE_INDEX.md`.
- The local default debug certificate does not match B0's signer. No Nimbule release signing configuration/key was found in the repository; no matching release key was identified.
- Current source optimized release APK built successfully, but is unsigned and not installed.
- Isolated `app.nimbule.m0bench` release-like variant is installed separately, signed with the local debug key, shell-profileable, and cold-launched. B0 remains installed with its original signer and widget configuration.
- Launcher/ART identities, five placed B0 widget providers, memory/swap capture, power/idle snapshot and advertised Perfetto source inventory were recorded.
- Direct `adb shell perfetto` output to `/data/local/tmp` was denied, but official Android CLI System Tracing succeeded through its managed trace path. An initial trace lacked target process slices; a later foreground B3 trace included three brief scheduler slices, but no GPU counters and an empty power-rail packet. GPU/energy trace support remains unestablished; no denied path was bypassed.
- A focused source review was added for the requested cross-cutting files plus the contextual time formatter. Wallpaper refresh amplification is a possibility, not an observed duplicate callback; the music optimistic path is outside the mutex.
- WhatsApp preview is stored in DataStore Preferences; its protobuf file is explicitly excluded by cloud, device-transfer and legacy backup XML rules in source. The release manifest itself sets `allowBackup=false`.

## Accepted limitation

- B0 is retained as-is for daily use; no compatible signer has been found. Its process, exit and payload observations are historical-reference evidence only.
- Exact B0 widget dimensions/page positions are unavailable from the inspected shell dump. Exact page coordinates are not needed. B3 widget options were collected from the isolated test variant; they do not reveal B0's options.
- App-specific energy/rail attribution, exact HyperOS overnight behavior, CPU cache capacities, physical flash identity and full sensor access are not established; none blocks M0.
- No full 84-file line-by-line audit was intended; remaining 46 indexed source files are deferred to feature/optimization phases if relevant.

## Deferred to named phase

- Potential duplicate wallpaper broad refresh and target-only refresh policy: M4/M10.
- Multi-size Polaroid instance handling (current source uses options from `ids[0]` for updates): M5.
- Bluetooth refresh gating, MusicPublisher optimistic-vs-mutex ordering, and duplicate-context work: M9.
- Renderer-specific allocation/canvas cost: M5–M11.
- Long screen-off, overnight and OEM battery restriction behavior: M3/M14.
- User confirmation that fixed IST and UTC decoding for all-day calendar events are intended: requirement decision before M1.1 result interpretation; current code behavior is documented.

## Blocking M1.0 measurements, not M0 acceptance

1. Build a separate non-debuggable, profileable, release-like variant with application ID such as `app.nimbule.m0bench`, signed with the local debug certificate; verify package/cert/optimization before installing.
2. Install only if the package ID is distinct and not already present; preserve the existing `app.nimbule.debug` package, its user data and widget placements.
3. Add a test widget manually on a spare launcher page and capture its provider-reported options. Do not claim those dimensions represent the existing B0 placements.
4. Establish controlled battery/display/network/thermal conditions before baseline trials. The live status snapshot was charging, so it is not a battery benchmark.

Freshness thresholds proposed by the owner (shuffle <500 ms; media event <1 s) are targets, not validated requirements or M0 results. Confirm the measurement start/end definition before scoring.
