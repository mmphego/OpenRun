# Changelog

- Added controls to pause, resume, delete, and edit a running plan while retaining saved activities and recovery holds.

## Unreleased

- Home prioritizes current and interrupted recordings, then recovery holds. Free starts appear ahead of planning on rest days and when there is no plan.
- Pause and resume stay outside the scrolling recording details. Finishing opens a review before saving, and the receipt shows available distance and timing information.
- Indoor recording offers time-only tracking if step access is denied. A phone-step estimate stays in history without completing a planned treadmill workout.
- Recovered GPS sessions and corrected outdoor walks retain their recording identity for Health Connect review. Indoor recovery no longer uses review time as a missing finish time.

## 1.7.4

- Moving a missed workout into race week now saves the reviewed taper. Free the date before restoring a skipped workout.
- The run importer rejects GPX files marked as walks or other incompatible sports.
- Finishing a measured planned treadmill run updates the weekly recap and retires its workout reminder. Partial sessions remain in history.

## 1.7.3

- Use a three-part app version and APK filename. Keep the upgrade code separate.

- Save outdoor runs and walks together with checkpoint cleanup. Discarding an interrupted recording preserves routes already used by history.
- Validate the complete expanded backup size before writing the destination. Preserve GPS points and treat invalid imported heart rates as unknown.

- Open a due workout directly from its reminder, snooze once that day, or test the planned workouts notification channel from settings.
- Preview and record a 10-, 15- or 20-minute timed easy alternative. History retains the original workout identity and the measured effort.
- Review availability, move or let go of missed sessions, and see full and shorter completions in a local weekly recap.

- Size the Home free activity actions from their measured viewport so a narrow window or inset can trigger stacking.

- Keep recording when a run cannot yet be saved because GPS distance is missing. Confirm successful run saves explicitly before showing follow-up training choices.

- Use the same weekday picker when starting a plan from the Plan tab or changing its goal and length.

- Lead with the next workout in Coach, put pace interpretation in activity details, and group diagnostics after regular settings and data controls.

- Share weekday and long-run controls between the plan builder and schedule editor. Show the selected weekly frequency and put the standard plan path first.

- Show the next scheduled workout before free activities on Home. Calendar lists workouts before export, offers plan creation, and can open directly to the first updated week after a schedule edit.

- Keep bottom navigation labels readable on compact screens and at large text sizes. Stack Home’s free run and walk buttons when space is tight and expose navigation selection to accessibility services.

- Edit training days directly from Manage plan. Choose one to seven days, adjust the long run and weekly distance, then review the first updated week before saving.

- Compare run tiles with the previous similar run using pace, a subtle color tint and text. Comparisons remain neutral when distance, timing, venue or activity order is uncertain; pace alone does not measure workout quality.

- Make free run and free walk easy to find on Home. Free runs and walking-pad walks can start without a goal, and walk controls use walk labels.

- Add configurable movement check, break-step, repeat and snooze intervals; remind on unavailable step data and track breaks until completion. Android can delay checks.

- Add immediate notification test results, a high-importance sound-matched test channel and direct spoken-audio preview.
- Version spoken sound channels/URIs and renew exact URI grants, avoiding stale immutable sound settings.
- Hide the inactive fixed-time switch when Health Connect detection controls reminders.

- Add a configurable minimum step target per interval, preserving the existing 50-step default on upgrade.
- Number repeat movement notifications and show the separately configured walking-break target.

- Make granted Health Connect permission controls open system access settings.
- Add optional custom spoken movement notification sounds generated with installed offline TTS voices.

- Clarify Health Connect movement setup with live permission and notification-channel status; preserve form drafts and position after permission requests.
- Prevent fixed-time movement prompts being re-enabled while Health Connect detection is active, keeping planned-workout settings independent.
- Open the correct Android notification channels and report blocked tests without claiming delivery; blocked movement channels no longer consume alert allowances.


## Unreleased — AI responses and generation errors

- Render headings, bold emphasis and bullet lists in coach responses and plan explanations using native text spans.
- Preserve provider failure details instead of mislabelling network errors as file/storage failures; clear stale generation progress after failure.
- Add formatting, network-error and failed-generation/retry regressions.

## Unreleased — Coaching experience

- Put the saved goal, progress, recovery state and coach questions on a dedicated coaching home; move credentials and review preferences into AI Connections.
- Add named AI setup steps, readable distance/pace fields and target-time arithmetic, clearer loading/results, full-plan review and an always-visible preview acceptance action.
- Use consistent native cards, typography, buttons and accessible text contrast; preserve large-font layouts, private-key handling and all training validation.
- Refresh the illustrated user manual and native screenshot evidence.

## Unreleased — AI goal and conversation flow

- Coach questions now use a read-only answer path, including before plan creation and during recovery holds; errors and answers scroll into view.
- AI goal onboarding collects target kilometres and pace before generation, saves both with the accepted schedule and supplies them to later reviews independently of provider defaults.
- Complete AI plans can include evidence-bounded easy paces, visible in preview and workout guidance; automatic reviews retain completed-run, recovery and progression safeguards.
- Added synthetic native journey and storage regressions for answers, goal validation, generated-plan persistence, rotation, pace bounds and backup compatibility.


## Unreleased — AI provider retry and plan setup

- Retry temporary HTTP failures during connection tests, plan generation and coach questions up to three attempts, with exponential backoff, jitter and bounded Retry-After handling.
- Show retry progress and actionable 503 errors; preserve the selected provider/model, credentials, saved schedules and existing background failure policies. Stop further attempts on cancellation or credential changes.
- Route Coach’s new-plan action directly into AI goal onboarding when no plan exists; label existing-plan personalisation explicitly. No saved deterministic plan is required before creating an AI plan.
- Add synthetic transport/cancellation regressions and native large-font/accessibility/onboarding checks.

## Unreleased — Hybrid AI planning and coaching progress

- Added AI Connections in Profile, independent provider testing and explicit keep/retry/pause failure policies.
- Added deterministic or bounded AI full-plan onboarding, complete workout review, rotation-safe previews and atomic saving with provider/reason/evidence history. Kept AI distances precise when reopening the schedule.
- Protected stale previews, completed runs, imported feedback and recovery holds; retained deterministic fallback and existing activity history.
- Added planned-versus-actual progress, training phases, next-run and recovery context, matched-import deduplication and a link to complete change history.
- Replaced expiring race UI fixture dates with execution-relative dates and retained the API 26 stream compatibility fix. Added planning/storage/transport and native UI regressions. See [PR validation](docs/PR-30-VALIDATION.md) for results and external acceptance limits.

## Unreleased — Home navigation and compact actions

- Keep all five bottom navigation icons visible before a training plan exists. The Home tab returns directly to the entry screen; Profile uses an explicit settings icon.
- Compact home action cards and the existing-plan hub with smaller type, icons, padding and gaps. Text still scales with Android accessibility settings and content remains scrollable on smaller screens.

## Unreleased — API-key AI Coach

- Replaced local Gemma support with OpenAI/Gemini BYOK. Removed model installation, inference components, LiteRT dependency and standalone runtime fetch/lock files; preserved historical notices and added background cleanup of old model/cache files.
- Corrected imported feedback handling so placeholders cannot authorise workload increases, and excluded time-only activities from observed pace totals.

- Added direct OpenAI Responses and Gemini GenerateContent adapters with device-encrypted user API keys, explicit data-sharing consent and editable model IDs.
- Added AI personalisation of upcoming easy runs from recent distances, durations, pace and feedback, a target pace, review/apply and coach questions.
- Added opt-in persisted post-run jobs, bounded automatic updates, private notifications, change history and eligible undo. Offline/provider failures retain the saved plan; completed activities, dates, recovery holds and beginner/quality prescriptions stay protected.
- Added domain/storage/provider-response regressions and native UI checks. See [AI Coach](docs/AI-COACH.md) for limits and outstanding acceptance checks.


## Indoor session presentation and Garmin import guidance

- Group live walking-pad distance, steps, duration and recording state into one compact card; make Finish and review the primary action and reduce diagnostics/discard to lower-emphasis controls.
- Rebuild Indoor progress with a seven-day summary card and one card per saved session; keep delete actions visible without letting them dominate the page.
- Rework Movement & run reminders into grouped reminder, day and time cards with compact weekday chips and one clear save action.
- Apply shared cards, compact secondary/destructive actions, hidden-empty status messages and tighter standalone-screen spacing across the native UI foundation.
- Explain that Garmin workouts import through Health Connect only when Garmin Connect publishes an Exercise session; steps or distance alone are not reconstructed as a workout.

## Installed build identity

- Profile, Health Connect and recording diagnostics read the installed APK version instead of a hard-coded Profile label. Android App info now includes the build number, with a debug suffix for test APKs.
- Put Read diagnostics beside the Health Connect result and show the build at the top of the screen. Reject release packaging when the actual APK manifest does not match the expected version and build.

## Health Connect read permissions

- Allow time-only activity imports with Exercise permission when Distance is denied. Add local per-permission read diagnostics and exact query-window reporting for empty reads.

## Release emulator reliability

- Use a shared explicit AVD directory, report startup failures immediately, and execute the release emulator test path in pull requests.

## Signing transition

- Allow the owner-approved one-time fresh installation from the exact legacy build 100048 to the permanent signing key. Future releases retain strict signing and upgrade checks.

## Unreleased

- Guard foreground Health Connect reads with the Android 14 minimum before using newer timeout APIs; fixes the lint failure blocking APK workflows.

- Show immediate Health Connect read feedback and publish activity outcomes independently of slower daily summaries. Preserve time-only markers when rewriting history and review timestamp-matched duplicates with unknown distance.

- Preserve Health Connect runs with missing distance as time-only history; show unavailable distance and keep repeat-import protection.
- Put Health Connect results at the top and explain empty reads, the 30-day window and where activities appear.

## Unreleased — Data-preserving upgrade gates

- Block distribution unless the candidate matches the published APK package and certificate and increases versionCode.
- Require a disposable-emulator in-place upgrade check with synthetic persisted history, route, hold, check-in, ledger and SQLite data.
- Remove uninstall/clear-data recommendations from the supported update path. Existing incompatible installs remain untouched while their original signing key is sought.


## 1.7.2 — Stable APK signing candidate

- Stop publishing APKs signed with a different random key on each runner. Require a persistent distribution key and pinned certificate.
- Add a maintainer setup script that saves private signing material locally and configures GitHub secrets without committing it.
- Reject missing signing configuration and certificate mismatches before publication; document the one-time migration limitation for older debug installations.


## Unreleased — Recovery check-in experience

- Replace check-in dropdowns with visible, mutually exclusive choices grouped into rest, body and evening cards.
- Keep review/save and skip actions visible below the scrolling form, with inline sleep validation and expandable watch/privacy details.
- Preserve optional unknown answers, unsaved drafts across recreation, private storage and explicit training-hold review.


## 1.7.1 — Patch candidate

- Advance the APK display version to 1.7.1, retaining automatic build codes and `v1.7.1-build.<code>` release tags. Local/standalone versionCode advances to 27.

### Health Connect controls

- Replace repeated allow/enable/disable buttons with independent Read and Write switches and one background-import switch.
- Offer a selective read chooser for activities/distance, heart rate, steps, active calories, sleep and resting heart rate, with on-demand summaries.
- Preserve reviewed original-activity exports, duplicate review and local data when paused. Unsupported write metrics are explained rather than invented.


### GitHub APK distribution fix

- Publish a labelled debug-signed APK to GitHub Releases when no private signing secrets exist; no Google Play setup is required.
- Retain optional stable release-key signing and reject partial/invalid configuration.
- Identify signing mode and upgrade limitations in release notes.


### Personal voice coach

- Add next-run lessons, optional manageability/helpfulness reflections, previous-run review and comparable effort/pacing summaries.
- Add repeatable timed beginner run/walk stages for GPS and treadmill sessions, with reviewed progression, stage history and safe undo.
- Add quiet/standard/detailed voice preferences, configurable effort checks, optional kilometre and live HR reminders, and repeat-current-instruction.
- Prioritise/expire speech across phases and interruptions; save running feedback and pain holds atomically.
- See [behaviour, storage and acceptance limits](docs/VOICE-COACH.md). Qualified training review and physical-device audio acceptance remain outstanding.

## 1.7.0 — Daily movement and recovery candidate

- Add opt-in Health Connect step checks during configurable working days/hours, intervals from 60 minutes and walking breaks from three minutes.
- Keep missing/stale steps unknown; suppress reminders during holds or pending recordings. Add snooze, already-moved, skip-today, repeat limits and durable preferences.
- Offer optional pre-session sleep, fatigue, soreness, illness, alcohol and pain check-ins with explainable suggestions. Training changes require review; holds cannot be cleared by a check-in.
- Read optional sleep-window and same-source resting-heart-rate context locally without claiming live Garmin access, alcohol detection or physiological readiness.
- Keep feature data separate from backups, exports, analytics and AI explanations. Retain only the latest check-in with seven-day expiry and deletion controls.
- See [feature behavior and device acceptance](docs/DAILY-HEALTH.md). No background location or venue inference is added.



## 1.7.0 — Plan-change history and safe undo candidate

- Add Plan changes from Plan and Coach, showing applied timestamps, reasons, evidence and actual before/after workout dates, distances and skipped state.
- Show the resulting workout type and changed effort guidance in previews and undo, including restored harder sessions.
- Stage previews without writes; reject confirmations after plan, activity evidence, recovery or recording state changes.
- Save plan edits and append-only history in one preference transaction. Preserve past/completed planned targets when recalculating workload.
- Review and undo only the newest eligible event; append a linked undo event. Reject past/completed/matched workouts, pending recordings, changed plans, collisions and inconsistent imported consequences.
- Keep pain holds and recovery review explicit. Undo never clears or reverses a hold or recovery review.
- Include validated history in portable/encrypted backups without changing the Rwun discriminator. Existing installs and older backups start with empty history.
- Version 1.7.0 / versionCode 26. Signed release workflow and third-party notices are unchanged; project licensing and physical-device acceptance remain unresolved.

### Automated APK releases (included from main)

- Build and publish a signed APK after main merges, with unique build tags and increasing Android version codes.
- Attach versioned APKs and SHA-256 checksums; identify the exact APK in generated release notes.
- Keep PR debug artifacts versioned and signing isolated from untrusted PR checks.


### Progress presentation (included from main)

- Group running history by month, sort activities by recording date/time and show distance, duration and average pace in compact cards.
- Replace truncated filters and Android package names with labelled controls and readable activity sources.
- Open activities into a dedicated detail view with available metrics, an offline route preview and an optional inline OpenStreetMap with pan/zoom.
- Keep review, correction, matching, sharing, export and deletion in activity details; retain Health Connect 1.6.0's reviewed original-activity export flow.
- Preserve selected activity and filters across Android recreation. Use two metric columns at larger accessibility font sizes.
- Missing routes and unsupported metrics remain explicitly unavailable; this change does not add route, cadence or calorie imports.


## 1.6.0 — Health Connect candidate

- Added a dedicated Health Connect screen with independent read and write consent, activity previews and access management.
- Read recent running/walking sessions with same-publisher distance and optional average heart rate; retain duplicate review, bounded pagination, partial-import safety and cancellation.
- Write original GPS runs/walks and timestamped indoor sessions using stable record IDs and content-aware version increments; unknown distance stays time-only. Imported activities are excluded from export.
- Added permission, native record mapping, concurrency, failure, upgrade-safe ID and UI tests. Health Connect service/device acceptance is still pending.


## 1.5.0 — OpenRun candidate

- Reconciled the recovered Rwun 1.5.0 race discovery, provider and planning implementation with the published OpenRun build and CI fixes.
- Updated Today, the home-screen widget, share cards and distribution examples to OpenRun; Android versionCode is 24, above Rwun 1.5.0's 23.
- Preserved multi-day event ranges, conservative duplicate matching, bounded Bield redirects and provider failure isolation.
- Added a non-destructive Room schema 1→2 migration for both previously shipped schema-1 layouts, retaining saved races and training goals.
- Added the recovered native Android host tests to Gradle CI; live-provider checks remain opt-in and physical-device acceptance remains pending.

This is a source/PR candidate, not a published signed release. Package `app.rwun`, storage keys, backup discriminator `Rwun` and external record identifiers remain unchanged. Updating an installed APK also requires the same signing certificate; the original private key is not committed.

## Unreleased — public collaboration preparation

- Renamed visible branding and distribution artifacts from Rwun to OpenRun, preserving `app.rwun` and backup identity.
- Replaced unsupported API usages and literal Android constants; pinned current lint for LiteRT metadata compatibility.
- Added contributor onboarding, community policies, issue/PR templates and release documentation.
- Added secret-free PR checks and signed version-tag release packaging with SHA-256 checksums.
- Restored clean-clone Room dependency/annotation-processing configuration and local debug signing.
- Included Top Events, Bield and approval-gated RunSignup adapters, conservative multi-provider merging, foreground JobScheduler sync, database leases and content-aware Room upserts.
- Connected local race discovery to saved races, provider sources and plan previews.
- Added regression coverage for race persistence, merge identity and saved-user-choice preservation.
- Kept project-wide licensing explicitly pending; no new licence is imposed.

## 1.4.4 — recovered baseline

Recording reliability, stalled-recording diagnostics, notification finish/review and import duplicate review. See [original release notes](docs/RELEASE-1.4.4.md) and [historical release narrative](docs/HISTORY.md) for previous implementation details. Recovered version labels describe source artifacts; they do not imply public Git tags or signed releases exist.
