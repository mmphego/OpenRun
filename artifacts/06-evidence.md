# Evidence and regression cases

[Decision brief](README.md) · [Version plan](05-versions.md)

The review covers commit 0151fae. Source references below are relative to app/src/main/java/app/rwun. The first local probe output and second local probe output are historical synthetic observations. The local host suite results cover 15 passing test programs with local JDK 17. The release toolchain calls for JDK 21. The previous Android checks encountered HTTP 429 dependency downloads. This does not establish either Android failure or success.

## Host observations with source tracing

- **A · Saved route at risk.** Seed saved history and the matching checkpoint. RunStore.java 490–499 returns its route for deletion. MainActivity.java 1014–1015 deletes the returned file. The probe stopped before deletion. Cover both sports, corrupt checkpoints, unrelated drafts and repeated discard.
- **B · Imported sample prevents restore.** ActivityFiles.java 67–87 retains 255 bpm in a GPX point. MainActivity.java 1780–1788 persists point values. A synthetic route with that value exported and failed validation in BackupManager.java 50–68. Test missing, valid and invalid readings without losing valid coordinates.
- **C · Reviewed and saved targets differ.** RunStore.java 760–772 and PlanChanges.java 25–39 preserve the missed target after tapering. The probe previewed 2.0 km easy and persisted the original 4.2 km long run. Cover the day before a race, the seven-day boundary and stale review after a new activity.
- **D · Walk accepted by run parser.** ActivityFiles.java 42–71 accepts a Walking GPX. MainActivity.java 1729 and 1742–1761 expose a run import path. The parser was exercised. The final save and totals need UI verification. Round-trip an exported walk, check duplicate review and verify running totals stay unchanged.
- **E · Duplicate day.** RunStore.java 529–536 and 783–787 permit skip A, move B to its day, unskip A. Two active workouts resulted. Keep A skipped until the date is free and show the conflict.
- **F · Size mismatch.** BackupManager.java 17–45 and 89–92 exported 55,500,000 bytes of synthetic route data into a ZIP of about 2 MB. Restore rejected the expanded size. Include manifest bytes and many individually small routes in the regression.
- **G · Treadmill mismatch.** RunStore.java 174 and 309–312 saved a measured indoor activity with the selected plan key. Reopening showed the indoor record complete and the plan entry incomplete. Exercise the UI, matching policy and next notification after a full session.

## Source risks still requiring reproduction

- **H · Reboot end time.** IndoorState.java 8, IndoorClock.java 6 and IndoorActivity.java 48. Reboot between checkpoints, wait, save without resuming and inspect the proposed Health Connect interval. A missing end must remain unknown.
- **I · Export eligibility.** MainActivity.java 1046 and 1153, HealthWritePlan.java 8–13. Compare original GPS, recovered GPS, corrected outdoor walk and imported route using equivalent timestamps. Check that provenance and consent determine eligibility independently of display text.
- **J · Overlapping sync jobs.** RaceSyncJob.java 8–9. Block the first worker in cleanup, stop it and start a replacement. Release the first worker and verify only the current worker owns its executor and calls job completion.

## Reproduce locally

After running the host test suite, run `bash tests/openrun-regressions.sh` (optionally append case letters) with JSON_JAR and KXML2_JAR pointing to the two checksum-verified host dependencies. The original demonstration outputs remain local. The storage adapter cannot reproduce actual device disk flushes or process kills. Follow [the device matrix](../tests/device/API-MATRIX.md) and [the S23 checklist](../tests/s23/CHECKLIST.md) for acceptance.
