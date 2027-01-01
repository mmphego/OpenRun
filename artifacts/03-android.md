# Android engineering plan

[Decision brief](README.md) · [Regression evidence](06-evidence.md)

Keep native Java 17 and Views, package app.rwun, minSdk 26 and targetSdk 36 for this plan. Use JDK 21 for release verification. Preserve storage keys, route references, provider IDs, backup identity and archived activity types. No change to these settings is proposed. Android guidance should inform the design, with each new dependency justified separately.

## Data and domain rules

**Finalise a recording exactly once.** RunStore.add and MainActivity feedback currently separate durable history from checkpoint cleanup. Give a recording repository one operation that takes the expected recording ID, immutable summary and route reference. Validate the ID under the existing lock, close and verify the staged route, then commit history, reflection, any eligible match and removal of that same checkpoint in one preferences edit. A repeated ID with identical content returns the prior receipt. Conflicting content requires review. Schedule reminders after commit.

A file and a preferences edit cannot share a transaction. On restart reconcile references across runs, walks, archived records and pending undo before cleanup. Keep unresolved files, never delete on parse failure, and distinguish a stale checkpoint from live recording state. Inject failures before and after each boundary. Preserve a recoverable state on full storage.

**One reviewed plan result.** Extract a pure operation from RunStore.moveEdit and PlanChanges.protectHistory. Pass in date, plan revision, schedule, protected history, recovery state and proposal. Resolve history protection, collisions, limits and taper before returning a proposed schedule plus explanation. At acceptance check the fingerprint and reject a stale proposal. Compare the stored result with the approved one. An unskip uses the same occupancy rule. Preserve completed workouts and pain holds.

**One completion query.** A qualifying treadmill save carries both activity and selected workout IDs. Link them once in the same write after rechecking plan identity. Prompt when the plan changed. Preserve time-only and partial sessions as activities even when completion is unresolved. Use one query for Home, calendar, coach, adherence and reminder eligibility.

**One import and backup policy.** Parse declared sport and provenance before matching. Keep unknown values unknown. Validate per-point readings and apply the same rules on ingest, backup and restore. Preflight actual expanded bytes and entries, stream against limits, stage output, verify references and report success only after completion. Detect partial destinations. Preserve original archives if repair is required. Test old schema fixtures, interrupted writes, low storage, duplicate IDs and valid backups on both sides of every boundary.

## UI and lifecycle

- MainActivity.render at 240–267 rebuilds the hierarchy, moves focus and updates the widget. Start with one screen such as plan review. Expose immutable state including revision, draft, busy status, error and confirmation. User actions call a state holder. Bind only changed views and move widget updates to relevant durable changes.
- Keep state holders free of Activity references. Use a lifecycle-aware ViewModel if the dependency is approved, or a small Java controller with explicit attachment and cancellation. Save compact IDs, filters and draft fields for recreation. Reload authoritative records from disk. Never put routes, credentials or large histories into saved instance state.
- MainActivity.onBackPressed at 1562 and its manual tab state deserve navigation tests. Define Back from detail, wizard, recording review and top-level screens. Integrate supported back callbacks by API level, test gesture cancellation, and never equate navigating away with stopping a recording.
- Keep UiKit as the shared visual layer. Move touched hard-coded copy to string and plural resources, format dates, numbers and units for locale, and separate display strings from persisted identifiers. Test long text, RTL, large fonts and insets with the [experience matrix](02-experience.md).

## Concurrency and performance

The recording service owns elapsed time and sensor collection. The Activity observes it. Keep immediate user-visible tracking separate from deferrable refresh. Persist monotonic duration and reliable wall-clock observations separately. On reboot leave unknown endpoints unavailable to export. Exercise permission withdrawal, missing notification access and a locked screen.

RaceSyncJob lines 8–9 share mutable fields across attempts. Give each invocation its own executor, cancellation handle and completion flag. An old callback must never complete or shut down a newer invocation. Bound retries, retain cached rows on partial results and test simultaneous manual and scheduled refresh. Evaluate WorkManager only if durable constraints and retry needs justify replacing existing jobs. Keep timing-sensitive reminders separate.

Measure cold start, start-to-recorder acknowledgement, history opening, long-frame counts and memory with 0, 100 and 1,000 synthetic activities on the same device and build type. Use StrictMode in debug, system traces and repeated release-like measurements. Record median and p95 with sample counts. Investigate more than 10% repeatable regression against the recorded baseline. Block any main-thread network access or bulk parsing on the recording path. Avoid drawing conclusions from emulator timing alone.

**Storage decision.** Keep RunStore behind repository boundaries initially. Room already backs races. Consider a separate history migration only if profiling shows costly full-history rewrites or the required atomicity cannot be achieved safely. Require explicit approval, schema exports, count and ID reconciliation, interruption tests, old-backup reads and a non-destructive recovery strategy. Avoid dual authoritative stores.

## Verification and privacy

Use synthetic data. Test domain rules first, then the real Activity and storage adapter, process recreation, signed upgrade and physical S23 recording. Keep separate consent for Health Connect reads and writes. Recheck consent at execution, preserve remote IDs, prevent re-export of imports and never log routes, health payloads, keys or account data. A provider outage must leave local recording, recovery and history usable.

## Android reference material

- [Views architecture](https://developer.android.com/topic/architecture/views/recommendations-views) and [offline-first data](https://developer.android.com/topic/architecture/data-layer/offline-first) inform state ownership and repository boundaries.
- [Saving UI states](https://developer.android.com/topic/libraries/architecture/saving-states) and [background tasks](https://developer.android.com/develop/background-work/background-tasks) inform recovery and scheduling.
- [Accessible Views](https://developer.android.com/guide/topics/ui/accessibility/views/apps-views) and [adaptive layouts](https://developer.android.com/develop/ui/views/layout/responsive-adaptive-design-with-views) inform the UI acceptance matrix.
