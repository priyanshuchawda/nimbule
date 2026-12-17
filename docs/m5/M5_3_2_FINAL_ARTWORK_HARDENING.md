# M5.3.2 — Final Artwork Concurrency Hardening

Date: 2026-12-17  
Starting commit: `f8b5a6b`  
Scope: artwork replacement, request ordering, staged-file ownership, and debug-device update.

## Findings and changes

- **Same-track artwork changes:** confirmed the publisher skipped enrichment whenever a session-art manifest already existed. Explicit metadata and active-session events now request a fresh enrichment. A source-policy check permits this explicit revalidation while ordinary playback callbacks continue to use the existing session artwork.
- **Request identity:** artwork jobs now carry a monotonically increasing request token as well as the track identity. A prior request for A cannot become current again after A → B → A. Same-track work still coalesces unless a metadata event explicitly requests a restart.
- **Staged-file ownership:** content-addressed artwork staging now uses reference-counted leases. Commit, discard, prune, and clear coordinate with per-file locks, so one cancelled same-hash operation cannot remove a file while another staged operation still owns it. A current manifest also protects a committed file from cleanup.
- **Cancellation cleanup:** both notification-artwork and session-artwork paths release staged ownership in `finally`. The notification path also cleans up when cancellable `Mutex.withLock` is cancelled while suspended. Explicit coroutine cancellation checks run before manifest commit.
- **Stale cancellation:** no-track/no-widget cancellation is guarded by the current publication generation while holding the request lock, preventing an older snapshot from cancelling a newer artwork request.
- **Shuffle and Media3:** no Media3 migration was made. Shuffle behavior remains capability-based; arbitrary custom action labels are not treated as proof of a shuffle toggle.

No device-level data loss or a reproduced same-hash deletion failure was observed. The cancellation and ownership protections are covered at the token/lease layer and by code-path review; they do not claim a full Android MediaSession integration test.

## Verification

- Focused tests: `MusicArtworkJobCoordinatorTest`, `ArtworkFileLeasesTest`, and `MusicActionPolicyTest` passed.
- Full debug unit suite: **216 tests, 0 failures, 0 errors, 0 skipped**.
- `:app:lintDebug`: passed with **99 warnings, 0 errors**.
- `:app:assembleDebug`: passed.
- Debug APK SHA-256: `46D46D42AD897E6C38271FBA4FD0D6739EC32FA75F25DD312D0520D8B55443FB`.

## Redmi 13 5G update

Installed the debug APK with `adb install -r` on connected device `1431df87` (model `2406ERN9CI`). The in-place update succeeded. Package remains `app.nimbule.debug`, version `0.9.24-debug` / code `56`; the notification listener authorization is still present and the six widget providers remain registered.

The retained Android application-exit history contains low-memory and system/package-update exits, but no recorded Java crash or ANR reason. This is bounded system history, not proof that no crash ever occurred.

No media transport command was sent during validation, to avoid interrupting the user's active playback or changing a queue. Therefore real-player play/pause, skips, artwork transitions, shuffle, session switching, and a real WhatsApp delivery/dismissal remain unverified on-device. The APK was installed successfully; this is not a claim that those interactive behaviors were physically exercised.

## References

- Kotlin `Mutex.lock` cancellation behavior: <https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.sync/-mutex/lock.html>
- Kotlin `ensureActive`: <https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/ensure-active.html>
- Android `ApplicationExitInfo`: <https://developer.android.com/reference/android/app/ApplicationExitInfo>
