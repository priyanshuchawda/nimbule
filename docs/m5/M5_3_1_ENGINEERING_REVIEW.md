# M5.3.1 — Independent engineering review and regression hardening

## Scope and baseline

- Reviewed M5.1 (wallpaper/build isolation), M5.2 (Smart Glance), and M5.3 (music) at starting commit `2e329bd9affd28f515a7f0d6532c3bedc45ff4b9`.
- Target app remains `app.nimbule.debug`; the Redmi 13 5G was connected as ADB serial `1431df87` during this review.
- The review does not include a release-signing migration or any changes to release credentials.

## Findings and changes

| Finding | Classification | Result |
| --- | --- | --- |
| App-icon fallback was stored with the same track identity as real session artwork; `hasArtworkForTrack()` therefore suppressed later enrichment. | Confirmed defect; fixed | The artwork manifest now records `APP_ICON`, `NOTIFICATION`, or `SESSION` provenance. Session artwork can replace either fallback; lower-quality candidates cannot replace session artwork. Existing manifests without provenance migrate as `APP_ICON`, allowing a later session image to enrich them. |
| `MusicArtStore.prepare()` and bitmap decode held the class-wide monitor used by the fast manifest hash lookup. | Confirmed contention path; fixed | Expensive fingerprinting, encoding, and decoding now occur outside that shared monitor. File creation uses a bounded set of per-file lock stripes; manifest operations remain serialized. |
| Every callback canceled the previous artwork task, including repeated callbacks for the same track. A caller could also pass its generation check before waiting on the request lock. | Confirmed scheduling weakness; fixed | `MusicArtworkJobCoordinator` coalesces same-identity work, cancels superseded identities, and rechecks generation while scheduling. Commit revalidates the active track and latest generation. Staged files are discarded in `finally` unless committed. |
| Custom shuffle detection accepted any action or label containing “shuffle”, including one-way or unrelated actions. | Confirmed permissive matching; fixed | Custom actions must explicitly describe a toggle (`shuffle_toggle`, `toggle_shuffle`, or an exact “Toggle shuffle” label). Ambiguous shuffle-on/off and queue actions are unsupported. No custom action is used to infer or display actual shuffle state. |
| M5.3 used deprecated `androidx.media:media:1.8.0` compatibility APIs. | Verified tradeoff; retained | AndroidX Media3 can create a `SessionToken` from a platform `MediaSession.Token`, so it is technically possible to control platform and compatible legacy sessions through Media3. That requires asynchronous controller connection/lifecycle changes. No latency, APK-size, or memory evidence shows a benefit for this existing synchronous active-session path; retain the narrow compatibility implementation for now and keep the deprecation visible. |
| M5.1 variant isolation could have removed normal user wallpaper selection or allowed a benchmark variant to mutate the system wallpaper. | Verified correct in source | `NimbuleWallpaper.apply()` checks both build-variant capability and explicit intent. `busPreview` and `m0Bench` set the capability false; their manifests remove `SET_WALLPAPER`. Main/debug retains explicit user selection. Startup reconciliation only runs for an enabled automatic schedule without a manual override. |
| M5.2 dismissal state might be removed when a card was filtered out; conversation display names might collide. | Verified correct in source and tests | Dismissal entries are pruned by expiry, not by the currently visible page set. Notification card IDs use opaque conversation identity plus message revision; shortcuts are preferred when available, otherwise the notification key is used. New revisions can surface after an earlier card was dismissed. |
| M5.2 notification snapshots can be superseded while a repository write is in progress. | Potential transient stale repository value | Connection epoch and event revision checks reject publication after the write, keep `snapshotReady` false, and the conflated channel requests a fresh read. The stale value is not treated as a verified empty/current source by the widget. Live WhatsApp delivery remains a physical-use validation item. |

## Implementation details

- `MusicArtStore` manifest format gained a source line. Old manifests remain readable.
- `MusicArtworkJobCoordinator` provides a production scheduling boundary that returns immediately, coalesces repeated track identities, cancels obsolete work, and executes cleanup on cancellation. Publisher work runs on `Dispatchers.IO`; tests inject the virtual test scope dispatcher.
- Notification artwork is classified separately from session artwork. It can replace an app icon but not authoritative session artwork.
- Placeholder artwork is no longer rewritten on each repeated metadata callback when a usable source is already stored. Later callbacks still attempt session enrichment.
- An empty session cancels active enrichment; a removed music widget cancels enrichment when the publisher next observes that no music widget is placed.
- Artwork preparation now runs without a cancellable dispatcher handoff between writing a staged file and retaining its cleanup handle.
- No new dependencies, polling loop, service, wake lock, or release-signing changes were introduced.

## Regression tests

Added coverage for:

- Session artwork replacing notification or app-icon artwork, while fallback art cannot replace session art.
- Same-track artwork request coalescing and fast return from the scheduling path while loading is blocked.
- A newer track canceling the older artwork task, including cancellation cleanup.
- Explicit coordinator cancellation cleanup.
- Rejection of ambiguous shuffle-on/off, “shuffle queue”, and generic “Shuffle” actions.

The focused and full debug unit suites report **214 tests, 0 failures, 0 errors** (210 previous baseline plus four new tests).

## Official API review

- Android documents Media3 `SessionToken.createSessionToken()` overloads for platform `MediaSession.Token` and legacy `MediaSessionCompat.Token`; a `MediaController` can connect using that token. This makes a Media3 comparison feasible, but not a drop-in replacement for this active-session control path.
- AndroidX Media 1.8.0 deprecates the compat transport-control surface. The dependency remains narrowly used for its shuffle-mode semantics, where the active session advertises support and exposes a known current mode.
- Sources: [Media3 `SessionToken`](https://developer.android.com/reference/androidx/media3/session/SessionToken), [Media3 `MediaController`](https://developer.android.com/reference/androidx/media3/session/MediaController), [MediaControllerCompat shuffle APIs](https://developer.android.com/reference/android/support/v4/media/session/MediaControllerCompat).

## Validation

- `:app:testDebugUnitTest`: passed; 214 tests, 0 failures, 0 errors.
- `:app:lintDebug`: passed; 99 reported findings, matching the prior reported warning count; no lint errors.
- `:app:assembleDebug`: passed.
- Final debug APK SHA-256: `59FB363D5EB677B39CC221597764243308F169342B49046011DBE6290466CFAF`.
- `adb install -r` succeeded on Redmi 13 5G. Installed package remains `app.nimbule.debug`, version `0.9.24-debug`, code 56. Android still lists the notification-listener component as enabled; all six Nimbule widget provider registrations remain present.
- The update did not clear app data or remove widgets. No wallpaper API was invoked by this change; a before/after wallpaper image comparison was not captured. Recent Nimbule exit-info showed package-update stops, not a new crash; the recent error-buffer scan had no Nimbule fatal/ANR record.
- Actual play/pause/skip/shuffle behavior and live WhatsApp delivery were not exercised, to avoid changing the user's active playback or sending a test message. These remain physical-use checks, not claims based on unit tests.

## Remaining limits

- This review does not establish end-to-end launcher-visible latency. No controlled active player session was used for a timing claim.
- The custom shuffle action policy deliberately favors a false negative over sending a potentially non-toggle action. A player exposing only a generic custom action may not show Shuffle.
- App-icon/notification artwork upgrade depends on a later media-session or notification callback when authoritative art becomes available.
- M5.2 source-state and dismissal behavior is verified in code and unit tests; real WhatsApp notifications and HyperOS listener recovery still need natural-device validation.
