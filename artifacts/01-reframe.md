# Reframe the engineering brief

[Decision brief](README.md) · [Version plan](05-versions.md)

## Which problem are we solving?

- **Usability** is the primary issue if runners hesitate to start, miss Pause or cannot tell which activity was recorded, even though the stored result is correct.
- **End-to-end data integrity** is the primary issue if the screen promises one result and reopening, exporting or restoring produces another.
- **Operational maturity** is the primary issue if a service behaves differently after restart, deployment or scaling.

Lead with integrity. A synthetic move preview showed 2.0 km and persisted 4.2 km. A valid export operation produced an archive the app rejected. Those measured discrepancies outweigh a visual preference. Usability work can proceed in designs while the underlying contracts are repaired. The optional service is a separate track.

## Ten terms ranked by how much they change the work

Each linked example defines or applies the term in its own context. The last column translates it into a task for OpenRun.

| Rank and term | Plain meaning and relevance | Ask an engineer to |
|---|---|---|
| 1. [Atomicity](https://www.sqlite.org/transactional.html) | Related writes succeed or fail together, as needed when saving history and retiring a checkpoint. | Interrupt each save boundary and prove a saved route survives. |
| 2. [Single source of truth](https://developer.android.com/topic/architecture/recommendations) | One owner decides a fact such as whether a workout is complete. | Make the recap, Home and reminder use the same completion query. |
| 3. [Offline-first](https://developer.android.com/topic/architecture/data-layer/offline-first) | The essential journey works on local data even when a provider is unavailable. | Run plan, record, review and recovery in airplane mode. |
| 4. [Unidirectional data flow](https://developer.android.com/topic/architecture/recommendations) | User actions travel to a state owner and the resulting state drives the screen. | Use one reviewed workout result for preview, commit and confirmation. |
| 5. [Repository](https://developer.android.com/topic/architecture/data-layer/offline-first) | A data-layer component coordinates access to stored and external records. | Put import reconciliation behind a small history interface and test repeated imports. |
| 6. [ViewModel](https://developer.android.com/topic/architecture/views/recommendations-views) | A screen-level state holder can retain UI state across configuration changes. | Pilot a plan editor that survives rotation without retaining an Activity. |
| 7. [Touch target](https://developer.android.com/guide/topics/ui/accessibility/views/apps-views) | The tappable area can extend beyond the visible icon. | Measure Pause, Back and filter controls at each supported window size. |
| 8. [Adaptive layout](https://developer.android.com/develop/ui/views/layout/responsive-adaptive-design-with-views) | The arrangement changes with available space, including split screen. | Stack crowded metrics and show history beside detail when space permits. |
| 9. [Disposability](https://12factor.net/) | A service should start quickly and tolerate termination. | Stop the service mid-request and verify a safe restart and retry. |
| 10. [Dev/prod parity](https://12factor.net/) | Development and production use closely matched tools and services. | Exercise the same container image and database migrations in a clean staging environment. |

## Borrow useful ideas from adjacent fields

**Database engineering.** Atomicity and a single source of truth transfer to workout completion. A database transaction cannot also commit a separate GPS file and a remote provider write. Stage the file, commit its reference, then reconcile leftovers and ambiguous external outcomes.

**Human factors in transport.** Clear mode indicators and generous touch targets help when attention is limited. A phone has no dedicated physical instrument panel. Keep current state and Pause visible, provide an accessible alternative to gestures, and avoid asking people to read while moving.

**Service operations.** Disposability and dev/prod parity help test failure recovery. Android controls process lifetime and the phone holds irreplaceable data. Apply disposability to workers and processes while keeping recordings durable.

## Missing decisions

Choose upgrade and backup compatibility windows before changing formats. Define who signs off training rules, how to support someone with an unreadable backup, which data can leave the phone and how users revoke consent. Collect task results locally with synthetic fixtures first. Product analytics would need a separate purpose and permission decision.

## Rewritten request

> Plan a versioned, offline-first improvement programme for OpenRun. Establish atomic recording finalisation and a single source of truth for plan completion. Make preview and saved state agree, then improve accessible, adaptive Java Views using unidirectional data flow. Assess the optional service against all twelve factors, document deliberate exceptions on Android and give every release a testable outcome, a stop condition and a recovery path.
