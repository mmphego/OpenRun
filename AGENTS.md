# OpenRun repository guidance

Repository: <https://github.com/mmphego/OpenRun>

## Purpose and scope

- Build a native Android app for running and walking: training plans, recording,
  audio coaching, progress, race discovery and explicitly configured integrations.
- Preserve OpenRun's original code, branding and Android architecture. Learn from
  reference apps without copying proprietary code, assets or backend dependencies.
- Cycling and strength code is retained for compatibility, outside the active scope.
  Do not delete archived user data or expand those features without a request.

## Start every task with repository evidence

1. Read the local handoff in `artifacts/HANDOFF.md` if present and [implementation plan](artifacts/IMPLEMENTATION-PLAN.md). Inspect the working directory, Git status, current branch, history and remotes.
   Preserve existing changes. If the checkout is missing, clone the repository.
2. Fetch the remote and compare local work with current `origin/main`. Inspect
   relevant open PRs when overlapping work could affect the task. Do not assume a
   previous session's branch, files, version or test results are still current.
3. Read applicable `AGENTS.md` files, [README.md](README.md) and
   [CONTRIBUTING.md](CONTRIBUTING.md), then the source and docs for the affected flow.
4. Establish the requested outcome, acceptance criteria and non-goals. Proceed
   autonomously within the authorized scope; ask only questions that block safe,
   correct implementation. State material assumptions and limitations plainly.

## Architecture and implementation

- Keep Java and native Android Views/framework services. The Java language level
  is 17; the documented build environment uses JDK 21. Avoid framework rewrites or
  new dependencies unless the task needs them.
- Apply SOLID pragmatically: keep UI presentation, domain rules, persistence and
  network/device adapters separate. Prefer small cohesive components and existing
  abstractions over adding more responsibilities to large activities.
- Main source: `app/src/main/java/app/rwun/`; resources: `app/src/main/res/`.
  `RunStore` holds training history; Room backs the separate race catalogue.
  The optional independently hosted service lives in `server/`.
- Keep core planning and recording usable offline. Never block startup or the UI
  thread on network, model inference or substantial file/database work.
- Preserve package ID `app.rwun`, storage keys, backup identifiers, external record
  IDs and upgrade compatibility. Change visible branding independently of these.
- Preserve user history, active-session recovery, pain holds and explicit review
  of training changes. AI explanations must not silently change workouts.

## Data and integration rules

- Prefer transactional, content-aware upserts over destructive full rewrites.
  Keep provider identity, saved user choices and training history separate.
- Preserve cached data on failed/partial fetches. Keep pagination, timeouts,
  retries and background jobs bounded; retain duplicate/concurrency protections.
- Running and walking totals stay separate. Missing distance, timestamps, routes
  or metrics stay unknown. Do not invent values, recording times or GPS tracks.
- Health Connect read/write consent is separate. Retain reviewed exports,
  duplicate review, stable upsert IDs and protection against re-exporting imported
  activities. Follow [docs/HEALTH-CONNECT.md](docs/HEALTH-CONNECT.md).
- Garmin file import is distinct from official account/workout sync. Report real
  approval, credential and service blockers rather than simulating integrations.
- Preserve explicit consent for optional data sharing, uploads and street maps.
  Do not upload personal routes or health data to validate a feature.
- For race ingestion changes, read [docs/RACE-SYNC.md](docs/RACE-SYNC.md).

## Verification

Use JDK 21, Python 3.12 and the Android SDK/Build Tools specified in the README and
CI. Keep SDK paths, proxy settings and credentials local; never disable TLS checks.
Install `server/requirements.txt` in a virtual environment for service checks.

For bug fixes and new behavior, use test-driven development: write a meaningful failing regression first, observe its failure for the intended reason, implement the smallest fix, then run the regression and relevant suite. An environment failure is not a red test. Test user actions and resulting navigation/state, not merely labels or enabled flags. If execution is blocked, record that limit and keep the work unvalidated until CI runs.

Run focused checks while iterating. For changes affecting application behavior,
complete the relevant checks below; `bash scripts/check.sh` runs the full suite:

```sh
python3 scripts/run-host-tests.py
bash ./gradlew --no-daemon :app:lintDebug :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
python3 -m unittest discover -s server -p 'test_*.py' -v
python3 -m unittest discover -s tests/device -p 'test_*.py' -v
git diff --check
```

- Add meaningful regressions for domain rules, ingestion, migrations, persistence,
  recovery and permissions. Avoid tests that only repeat implementation details.
- For UI changes, render and inspect the actual native screens using synthetic
  data, including empty/missing-data states and larger accessibility fonts.
  See [tests/native/README.md](tests/native/README.md).
- Distinguish host tests/renders, emulator evidence, real-device evidence and live
  provider/service checks. Report skipped, failed and unavailable checks honestly.
  Host success does not prove GPS, audio, battery, OEM or Health Connect behavior.
- Device acceptance: [tests/s23/CHECKLIST.md](tests/s23/CHECKLIST.md). The custom
  instrumentation command is `adb -s "$SERIAL" shell am instrument -w app.rwun.test/app.rwun.SmokeInstrumentation`;
  build/install both debug APKs first as documented in the README.
- Documentation-only changes need content/link review and `git diff --check`;
  do not rebuild the app unless the change affects build or runtime behavior.

## Git, privacy and delivery

- Require synthetic emulator acceptance for Android feature merges to develop. Require explicit owner permission before installing or testing on a physical device. Require synthetic emulator acceptance for Android changes entering main. S23 acceptance is not a merge prerequisite. Track unverified hardware behaviour separately and never claim physical validation from emulator results. Documentation-only changes require content, link and diff review.
- Preserve the existing installed app and its data. Never clear or uninstall it for testing. If signing prevents a compatible update, use a separately packaged QA build and report that it does not verify an in-place upgrade.
- Default to one focused feature branch and PR per substantial feature. A direct
  update to `main` is allowed when the user explicitly requests it. Commit/push
  completed authorized work; do not merge PRs, tag or publish releases without
  authorization for that action. Never force-push or overwrite unrelated work.
- If CLI authentication is unavailable, use the connected GitHub tools. Verify
  that published content matches the reviewed/tested files and current base.
- Never commit credentials, signing keys, real health records/routes, local
  databases, model weights, machine configuration or generated build outputs.
  Preserve third-party notices. Licensing is pending: do not add a project licence
  or claim unrestricted open-source reuse without the maintainer's decision.
- Update relevant docs and the changelog for user-visible changes. Keep durable
  decisions and known limitations in repository docs, not only in chat; link to
  canonical files instead of duplicating status, version numbers or test counts.
- Use [ROADMAP.md](ROADMAP.md), [REMAINING-GAPS.md](REMAINING-GAPS.md) and the affected
  source for current scope and limitations. Follow [docs/RELEASING.md](docs/RELEASING.md)
  for versioning, stable signing and release acceptance. A debug APK is not a
  production release; do not uninstall an existing app as an upgrade shortcut.
- Finish with the concrete outcome, relevant checks, remaining blockers and the
  commit/PR link. Do not claim success, publication or device validation without
  observing it.

## Iterative development and acceptance

- Keep minSdk 26, target and compile SDK 36, scoped access and user-initiated permissions. Retain existing accessible labels. Separate display state from recording, persistence and provider operations.
- Start with repository state, resource pressure and the current version's acceptance criteria. Follow the global model assignments. Use Astra for coordination and a fresh independent Astra reviewer for high-risk and release changes, Sol for implementation and routine review, Luna for bounded tasks and Terra for UI. Disclose unavailable choices. Keep expensive checks sequential. Preserve unrelated jobs.
- Keep over 6 GiB of disk free. Before launching a local emulator stop only this project's own Gradle daemon and require over 6 GiB combined available memory and free swap, with acceptable sustained I/O and memory pressure. Otherwise use disposable CI emulators. On noexec storage invoke shell scripts with bash. Never weaken mount or host settings.
- Use a named emulator serial and synthetic data. Inspect compact and tall windows, live resizing, normal and enlarged text, light and dark themes, focus order, insets and reachable primary actions. Preserve selection, date, draft, scroll and recording state. Test the result of each tap without corrective actions. Never branch production layouts by device name.
- Exercise plan creation, review, scheduling, holds and undo, free and planned runs and walks, indoor and outdoor pause, resume, recovery, save, reopen, GPX export, import, duplicate review and backup restore. Test permission denial, cancellation, provider failure, missing sensors, reminders with the app closed and exploratory navigation through every tab. Use timed evidence for distance, clocks and audio. Keep phone, emulator and host evidence distinct.
- Verify signed clean install and seeded upgrade in disposable environments. Confirm package, signing certificate, version and checksum. Never substitute a debug build for release evidence. Record expected and actual outcomes, device, build, steps, screenshots, failures and blockers in the local version report.
- Before packaging, trace each changed action through persistence, recovery and export. Have an independent reviewer identify reproducible findings and missing tests. Fix confirmed defects with regressions. Repeat independent review on the integrated fixes and record both passes. Never report self-review as independent.
- Use feature or fix branches from develop. Integrate tested changes into develop and cut release/<version> for stabilisation. Merge accepted releases to main and synchronise develop. Start emergency hotfixes from main and propagate fixes to develop. Use scoped commits and check the staged file list. Never force-push, publish or create a version tag without explicit authorisation.
- Monitor reliable five-hour usage before substantial operations, after delegation and at milestones. Below 75% continue normally. At 75% prioritise closing the iteration. At 85% avoid new substantial work and prepare the handoff. At 90% stop development, update the local handoff and pause. Report unavailable or stale readings as unknown. Never infer quota from context length.
- Update artifacts/HANDOFF.md and local progress at every milestone. Include branch, commits, working changes, tests, blockers, approvals, usage, reset time and exact next steps. Keep the handoff, raw evidence, local reports and progress out of Git. Verify local exclusions and staged paths before committing. Never commit the handoff or schedule an automatic restart.
