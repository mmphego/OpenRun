# OpenRun · CTO decision brief

**31 December 2026 · Proposed roadmap against 1.7.2, commit 0151fae.** No implementation or release is implied. The scope is running and walking on Android, including the optional Python service where relevant.

**My first decision would be to hold feature expansion until a runner can save, recover and restore an activity reliably.** Then make the saved workout match what the runner approved. A cleaner start screen is valuable, but it also directs more people through the current failure paths.

## Read in this order

1. [Reframe and decision vocabulary](01-reframe.md) explains which problem to solve and how to commission the work.
2. [UX and UI recommendations](02-experience.md) walks through the runner’s day, with four existing renders, proposed copy and tests.
3. [Android engineering plan](03-android.md) maps the source to changes, trade-offs and verification.
4. [Twelve-Factor assessment](04-twelve-factor.md) separates the service obligations from the mobile equivalents.
5. [Version plan](05-versions.md) sequences delivery, acceptance and rollback. Start with the first two pull requests.
6. [Evidence and regression cases](06-evidence.md) records seven host findings and three source-level risks.

## What success looks like

A runner can start a walk offline, finish a planned treadmill run, recover after interruption, see one accurate activity in history, review the next workout and restore the same data on a replacement device. No account, provider or AI key is required for those core journeys.

| Decision | Expected benefit | Cost or limit |
|---|---|---|
| Preserve Java, Views and the existing package | Smaller changes with measurable effects and compatible upgrades | Some screens will use the old rendering path during transition |
| Fix persistence rules before changing storage technology | Faster protection for existing users | Large-history performance still needs measurement |
| Keep one service instance until scaling is justified | Avoid divergent limits and unsafe assumptions about SQLite | No high-availability claim |
| Keep training decisions reviewable | Runners can explain and reverse eligible changes | Extra confirmation for consequential changes |

**Evidence boundary.** The 15 existing host suites passed in the earlier local run. Additional synthetic probes found gaps. The screenshots are historical native renders. No new device session, field trial, user study, live provider test or production deployment was performed. The targets below are proposed acceptance criteria, not measured performance. Recheck open PRs before starting implementation because the latest GitHub listing timed out.
