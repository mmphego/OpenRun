# Proposed version plan

[Decision brief](README.md) · [Evidence](06-evidence.md)

Start from the 1.7.2 source candidate. These are proposed product milestones, independent of the CI-generated Android version code. Keep existing signing and upgrade guards. No release dates are assumed. One outcome per milestone makes a regression easier to isolate.

## 1.7.3 · Protect saved activity and backups

**Owner** — Android persistence with independent data-integrity review. **Depends on** the current baseline. **Cases** — A, B, F.

- PR 1 reproduces stale checkpoints for runs and walks, then fixes finalisation, reference checks and repeated saves. Exercise interruption on each side of the commit and reopen the route and GPX.
- PR 2 reproduces invalid samples and size-limit mismatches. Share validation, check expanded size before reporting success and provide an actionable failure without replacing a good backup. Support existing archives through a separately reviewed recovery path.
- PR 3 adds signed upgrade fixtures for existing history and archives, and a restore rehearsal on synthetic data with limited space.

**Ship when** every successful fixture export restores with matching IDs, counts and route references. Test just below, at and above 50 MiB including the manifest. An oversized archive may be rejected clearly before success. **Stop** on any lost route, unreadable prior supported data or ambiguous export success. Preserve originals, halt distribution and issue a forward fix.

## 1.7.4 · Make the plan and history agree

**Owner** — Training domain and import maintainers. **Depends on** safe writes in 1.7.3. **Cases** — C, D, E, G.

Use the same reviewed plan for saving, validate unskip, respect GPX sport and link eligible measured treadmill completions. Split scheduling and import work into independent reviews. Keep history immutable unless the runner explicitly corrects it.

**Ship when** the saved date, title, effort and distance equal the preview after reload, all four regressions pass, an active hold remains effective and one completion updates Home, weekly progress and the next reminder exactly once. Test an actual reminder with the app closed. **Stop** on changed completed history, wrong sport, lost hold or a stale plan applied. Preserve the prior plan on failure and block the faulty operation pending a fix.

## 1.8.0 · Start, pause, finish and recover

**Owner** — Recording and mobile UX. **Depends on** the two patch releases. **Cases** — H and I.

Deliver the Home priority rules, persistent recording controls, indoor setup and a saved receipt. Separate recorded source from distance correction. Correct reboot timestamp handling before allowing affected records into Health Connect. Test doubles first, then a consented device test.

**Ship when** a beginner can start without an account, Pause stays reachable, reopening never invents elapsed time, imported data stays excluded from export and the S23 completes locked indoor and outdoor sessions. **Stop** on missed controls, silent loss or invented times. Retain the proven recording engine and revert presentation independently if needed.

## 1.9.0 · Accessible plans, history and coaching

**Owner** — Android UI and accessibility. **Depends on** stable completion and review contracts.

Introduce the plan review state holder, accessible change summaries, responsive history filters, locale-aware formatting and Coach sharing disclosure. Migrate one screen at a time. Keep the existing tabs and offline planning path.

**Ship when** the [screen matrix](02-experience.md) passes, TalkBack can complete the review, rotation and Back preserve drafts and filters, and consent denial leaves the local plan intact. **Stop** if the pilot shows accidental replacement or loss of navigation state. Revert only the affected screen.

## 1.10.0 · Bound background work and measure performance

**Owner** — Platform engineering. **Depends on** baselines collected from 1.7.2 onward. **Case** — J.

Fix job ownership, measure startup and large histories, remove observed main-thread bottlenecks and finish repository boundaries. Pull J into an earlier patch if a restart test confirms it affects live work. Do not postpone a proven data-loss bug for this milestone.

**Ship when** delayed old workers cannot stop new ones, cached data survives failures and benchmark comparisons meet the [Android criteria](03-android.md). **Stop** on missing reminders, corrupted cache or a repeatable unexplained slowdown. Keep prior scheduling available until the replacement is proven.

## Optional service track · Independent of APK numbering

- **S1, before wider service use.** Platform owner delivers factors I–V, VII, IX–XII for one instance. Run the same image through configuration, readiness, log privacy, migration and restore checks. Revert to the previous compatible image on failure. A schema change requires its own tested recovery procedure.
- **S2, only if demand justifies replicas.** Resolve VI and VIII with a measured concurrency target, shared quotas, coordinated writes and failover tests. Hold at one instance if equivalent behaviour is unproven. Local training must remain independent of this work.

## 2.0.0 · Conditional production milestone

Reserve this label for demonstrated production readiness. If changes stay compatible and there is no product reason for a major version, continue 1.x. Require a licensing decision, qualified training-rule review, a supported upgrade matrix, stable signing evidence, a tested support and recovery guide and a named release owner. Use [the project roadmap](../ROADMAP.md) and [release rules](../docs/RELEASING.md) as the source of release policy. Confirm current signing status from the build and certificate. The documented historical exception for build 100048 is not a new permission to wipe data.

## Every milestone

For Android changes, synthetic emulator acceptance gates feature integration and main merges. Physical checks below apply to device-specific claims and distribution evidence only. No S23 is required to merge.

1. Reproduce the defect before fixing it. Add a regression that exercises the visible result and persisted state. Use independent review for data, permissions, security and releases.
2. Run host tests, Android lint, unit tests, both debug builds, service tests and QA utility tests using the documented toolchain. Reconcile CI failures on the precise revision. Separate provider, emulator and physical evidence.
3. Install a signed upgrade over seeded history without uninstalling. Check package, certificate, increasing version code, schema, route access, consent, reminders and backup restore. Use supported API boundaries and the S23 checklist.
4. Give a small authorised test cohort a labelled build before broader release. Stop on any confirmed lost activity, unauthorised disclosure or bypassed training hold. Preserve the affected data. A higher-version corrective APK is safer than assuming Android permits downgrade. Publish only with explicit release approval.

## Side quests

Defer a Kotlin or Compose rewrite, wholesale Room migration, wearable or Garmin account expansion, extra AI providers, public infrastructure and new sports. Reconsider only with measured need, owner approval and a compatibility plan. Preserve archived cycling and strength history throughout.
