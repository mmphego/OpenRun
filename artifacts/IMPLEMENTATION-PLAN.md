# Execution tracker

[Decision brief](README.md) · [Acceptance and rollback per version](05-versions.md) · [Regression cases](06-evidence.md)

Each numbered step within a version is an iteration, not a separate public version. Finish acceptance before advancing. Keep actual progress and test reports local. Use the same acceptance criteria for fixes discovered during review.

| Version | Iterations in execution order | Exit evidence |
|---|---|---|
| Foundation | 01 instructions and local handoff protection · 02 integration CI and explicit tag publication · 03 local toolchain and performance baseline · 04 executable regression cases A–G | Verified Git exclusions and workflow triggers, recorded host baseline and red cases |
| 1.7.3 | 01 atomic finalisation · 02 route protection · 03 invalid readings · 04 backup validation · 05 interruption, storage and upgrade · 06 independent acceptance | A, B and F pass, signed recovery and restore verified |
| 1.7.4 | 01 race taper · 02 unskip · 03 GPX sport and duplicates · 04 treadmill completion · 05 progress and reminders · 06 independent acceptance | C, D, E and G pass including persisted state and closed-app reminders |
| 1.8.0 | 01 Home priorities · 02 free starts · 03 indoor setup · 04 dashboard · 05 recovery controls · 06 save receipts · 07 Health Connect provenance and reboot time · 08 field acceptance | H and I, offline, locked and interrupted journeys |
| 1.9.0 | 01 shared UI · 02 adaptive navigation · 03 plan comparison · 04 progress filters · 05 coach consent · 06 accessibility and locale · 07 retained state | [Experience matrix](02-experience.md) and lifecycle evidence |
| 1.10.0 | 01 repository boundaries · 02 shared state · 03 lifecycle · 04 job ownership · 05 performance and battery · 06 measured fixes | J and [Android criteria](03-android.md) |
| S1 | 01 dependencies and config · 02 provider isolation · 03 image promotion · 04 readiness and shutdown · 05 safe logs · 06 parity and one-off commands · 07 restore rehearsal | [Service acceptance](04-twelve-factor.md) in isolation |
| S2 | Only after demonstrated need and approval, test multi-instance coordination, limits and failover | Equivalent results across replicas |
| 2.0.0 | 01 upgrades · 02 extended field trials · 03 signing and licensing · 04 qualified training review · 05 privacy and accessibility · 06 support and recovery · 07 release decision | No unresolved release blockers, explicit approval |

## Working agreement

Use develop for integration, scoped feature and fix branches, a release branch per app version and hotfix branches from main. Require a failing regression, scoped fix, targeted and integrated tests, two review passes for release risks and the applicable device evidence before acceptance. Propagate accepted main changes back to develop. The optional service has a separate release decision. Do not deploy it as part of an Android merge.

At every milestone read the five-hour usage meter and refresh the local handoff. Stop development at 90%. Record blocked steps honestly and never substitute a scheduled continuation for completed work.
