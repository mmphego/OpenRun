# UX and UI · One run from start to history

[Decision brief](README.md) · [Android implementation](03-android.md)

Keep the charcoal and teal identity, light theme, labelled navigation, prominent distance, visible units and separate activity types. The biggest opportunity is deciding **which action should be easiest right now**. A person holding a phone at a desk can compare plans. A person running needs to find Pause immediately.

This is a source and historical render review. The four images below are existing repository fixtures with synthetic data. They are examples of related states, not a recording of one user session. The older Progress render says Today where the current code labels the tab Home. No clipping, contrast failure or task duration is asserted without measurement.

## 1. Open Home · Useful actions compete for attention

MainActivity.java 446–451, 516–519 and 579–600 already offer free starts, planning, a weekly summary, coaching, indoor activities and tools. Make the first card depend on current state. Keep Home, Plan, Calendar, Progress and Coach stable.

| State in priority order | First action | Supporting information |
|---|---|---|
| Recording or paused | Return to run or walk | Elapsed time and explicit state |
| Interrupted | Review recording | Last reliable distance, captured time and what was lost |
| Recovery hold | Review recovery | Reason and permitted options, with no prescribed start |
| Workout due | View today’s workout | Distance, effort and indoor option |
| No plan or rest day | Start a run · Start a walk | Create plan or view the week |

An active session takes priority for safe controls even if a hold arrives. Display the hold before offering another workout. Keep the week below the primary card. Move detailed trend breakdowns to Progress and group optional connections under Profile. Never require onboarding to record.

**Test** a fresh install, returning runner, held plan and interrupted walk. Each must have the expected first action without scrolling. With permission already granted, aim for outdoor recording within two deliberate taps from Home. Verify the service actually starts.

## 2. Review a plan · Clear goal, expensive inspection

<img src="../docs/screenshots/ai-flow-preview.png" width="280" alt="Historical plan review showing a ten kilometre goal, review all workouts and a fixed Create my plan action">

The step indicator and persistent action are useful. The goal is immediately visible, while detailed workouts require more reading. For an existing plan show what changes before asking for acceptance. For a new plan show first week, longest session, weekly frequency and first rest day. Keep the complete schedule accessible.

**Suggested change summary** — “Long run moves to Sunday. Distance drops from 4.2 km to 2.0 km for race week.” Offer **Apply reviewed change** and **Keep current plan**. If evidence changed, preserve the draft and ask for a refreshed preview. Explain when replacement cannot be undone. Give the final row enough scroll clearance above the action bar and keyboard.

**Test** the preview against the saved plan after rotation and reopening. Read the change in TalkBack in the same order a sighted user would compare it. Verify Back keeps the old plan.

## 3. Choose indoors · Clear choice, dense instructions

<img src="../docs/screenshots/indoor-walk.png" width="280" alt="Indoor setup with walking mode, a ten minute goal, step counting, calibration and a Start indoor session button">

The existing screen explains estimation honestly. Keep the consequence next to the switch. Example copy is “Carry your phone to estimate distance. You can enter the machine distance later.” Put calibration details behind **How distance works**. Display the selected workout name when launched from Plan. Keep goal, step consent and Start visible. If steps are denied, offer a time-only recording.

**Test** a free walk with no goal and a planned treadmill run. Verify the free walk never inherits a ten-minute default, a machine-entered value replaces any estimate, and only the linked measured run completes its planned entry.

## 4. Record and recover · Highest interaction risk

RunDashboard.java 12–45 already provides recording state, large distance, pace, GPS and cue announcements. MainActivity.java 944–1016 adds controls below it in a scrolling container. There is a reachability risk on small windows. A current live recording screenshot is still needed.

- Keep elapsed time, distance and the current instruction in the main view. Collapse disconnected sensors and secondary coaching details. Use a dash for unavailable pace.
- Keep **Pause** or **Resume** in a stable bottom action area above navigation insets. Separate **Finish** from destructive discard. Label the next step **Finish and review** if the activity is still unsaved. Preserve a visible route back to the paused session.
- Announce changes such as GPS loss, pause and recovery once. Avoid announcing each tick. Pair colour with a word and icon. Keep an accessible tap action for every gesture.
- After interruption offer **Review saved portion** and **Discard unsaved recording**. If already saved, show **View saved activity** and retire the stale checkpoint. Never offer to delete a route referenced by history.

**Test** screen lock, location off, permission denial, lost GPS, rotation, system Back, double taps and relaunch after process loss. Confirm the first GPS fix and service acknowledgement separately. Confirm no distance accrues while paused.

## 5. Save and inspect history · Strong grouping, ambiguous precision

<img src="../docs/screenshots/progress-history.png" width="280" alt="Progress with Runs and Walks tabs, three filters, 5.0 km monthly total and a 5.01 km activity">

The monthly grouping and separate tabs work. A single activity reads 5.01 km against 5.0 km in the header. Use consistent display precision within the same comparison and retain full precision for calculations. Keep one visible period selector, move other filters into **Filters (2)** when space is tight and offer **Clear filters** on an empty result.

Show a saved receipt with sport, measured or estimated distance, elapsed versus active time, linked workout and next action. Import review should show the declared sport, source and possible duplicates side by side or stacked on narrow screens. Never silently convert a walk to a run.

**Test** import, duplicate review, saved receipt, detail and Back. Restore scroll position and filters. Show “No matching activities” separately from “No activities yet.”

## 6. Ask Coach · Make authority and data sharing explicit

<img src="../docs/screenshots/ai-flow-home.png" width="280" alt="Coach with provider status, review plan and ask coach actions, plus an explanation below the question form">

The goal summary helps orient the runner. Two equally prominent actions compete. Make **Ask coach** primary when composing, with plan review as a separate task. Show provider, shared data categories and automatic review status before sending. Keep local guidance accessible offline. A failed request should preserve the draft and explain whether a retry could send it twice. Link applied changes to their history and eligible undo.

**Test** an absent key, offline mode, expired consent, stale advice, a recovery hold and provider timeout with test doubles. Confirm viewing an explanation alone never edits a workout.

## Cross-screen acceptance

- Check 320, 393, 600 and 840 dp available widths, short landscape, live resize, 100%, 150% and 200% font scale, both themes, gesture and button navigation. Use two panes only when each remains usable.
- Verify at least 48 × 48 dp actionable bounds, meaningful focus order, selected tab announcements, accessible error summaries, chart text alternatives and distinction without colour. Check muted text and error states with a contrast tool.
- Use a small moderated pilot across first-time walkers and trained runners. Record completion without hints, wrong starts, missed Pause, confusion about saving and ability to explain a plan change. Any accidental discard or unintended plan replacement blocks release. Treat a small pilot as qualitative evidence.
