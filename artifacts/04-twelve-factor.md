# Twelve-Factor assessment

[Decision brief](README.md) · [Version plan](05-versions.md)

The [original Twelve-Factor methodology](https://12factor.net/) addresses deployed services. Apply it directly to the optional Python service. Android is installed on a person’s device, can be offline for days and owns durable private records. Port binding and stateless storage are poor requirements for that client. The following ratings describe repository evidence, without making claims about a running deployment.

## I. Codebase · Partial

One Git repository contains app and server, with Android CI and release workflows. Treat the two deployables as independently versioned outputs of this monorepo. Record commit, compatibility range and artifact digest for each. Android builds should use the same source for test and release. **Proof** — trace any APK and server image to a commit and run an older supported client against the newer service.

## II. Dependencies · Partial

The Gradle wrapper has a distribution checksum, Room is pinned and server/requirements.txt pins cryptography. The Docker base uses the moving python:3.12-slim tag. Lock resolved dependencies with hashes, pin a reviewed base image digest and schedule updates. Keep CI caches disposable. **Proof** — build from a clean checkout with empty caches and verify dependency resolution, checksums and the toolchain manifest. Disable no TLS checks.

## III. Config · Partial

server/compose.yaml passes provider settings through environment variables. app.py reads PORT and RWUN_DB. Validate each enabled integration as a complete group, leave unused integrations disabled and describe missing fields without values. Use deployment secret injection. Android accepts explicit runtime configuration and device-protected user credentials. Build-time constants in an APK cannot protect service secrets. **Proof** — missing and partial configurations yield predictable feature status and no secret appears in reports or APK resources.

## IV. Backing services · Partial

SQLite lives on a named volume. The race feed, Strava and Gemini are optional. Define replaceable adapters with deadlines, predictable errors and test doubles. Keep local Android history authoritative for core use. **Proof** — switch between a test provider and an unavailable one without rebuilding and preserve the last successful catalogue. Test stale data after restart as well as in-process failure.

## V. Build, release, run · Partial

Compose builds from the checkout. Build a server image once in CI, record its digest, associate deployment configuration at release time and promote the same image. Android already has separate check and signing workflows. Require passing checks for the exact source revision before distribution and retain the signed APK digest. **Proof** — staging and production plans reference the same image digest and the previously approved release is identifiable.

## VI. Processes · Deliberate single-instance constraint

server/app.py keeps request counters in memory. race_services.py caches a catalogue and per-user calls in memory. Restart can reset quotas and revert refreshed listings to bundled data. Document which caches may disappear. Move durable quotas and last-good feed state to an appropriate shared store before horizontal scaling if those guarantees are required. Android workers should be restartable while the database and route files remain durable. **Proof** — restart during refresh and verify documented quota and cache behaviour.

## VII. Port binding · Aligned for service, inapplicable to client

The service listens on PORT with default 8000, while Compose publishes localhost:8000. Keep the host mapping private and align container and proxy settings if the port changes. Android initiates outbound requests and needs no inbound listener. **Proof** — exercise the configured route through a staging proxy, including a non-default port, and verify the intended exposure remains unchanged.

## VIII. Concurrency · Constrained

ThreadingHTTPServer, process-local locks and SQLite are evidence of a single process with threaded requests. A feed refresh currently holds a lock during remote I/O. Bound worker concurrency and move fetches outside the critical section with one in-flight refresh. Do not add replicas until quotas, writes and coordination work across processes. Android needs one owner per recording and bounded background jobs. **Proof** — delay a provider, issue concurrent reads and repeat a write. Check tail latency, duplicate prevention and database consistency.

## IX. Disposability · Gap

The entry point calls serve_forever directly. Add a controlled termination path, stop accepting requests, bound drain time and ensure incomplete writes can be retried safely. Keep /health as liveness and add a separate readiness check for essential storage and schema. Optional provider downtime should degrade only its feature. Android should rehydrate interrupted sessions from durable checkpoints. **Proof** — terminate before and after a commit and verify the recovered result exactly once.

## X. Dev/prod parity · Partial

The README describes both a local virtual environment and Compose. Run integration tests against the release image with the same Python, SQLite and migration versions, a disposable volume and fake external providers. Match the documented Android JDK, SDK and build tools in release CI. **Proof** — repeat fresh install and upgrade on clean infrastructure, with one service outage and one older client.

## XI. Logs · Gap with an important privacy safeguard

Handler.log_message suppresses request logs to avoid exposing tokens. Keep that safeguard. Emit structured events to stdout using an allowlist of operation name, outcome, duration bucket, build ID and random correlation ID. Exclude raw URLs, query strings, bodies, IPs, provider IDs, GPS, health values and secrets. Android diagnostics should stay local, with explicit review before sharing. **Proof** — inject synthetic secret markers into test data and assert none appear in output while failed operations remain diagnosable.

## XII. Admin processes · Gap

Package schema checks, migration, backup verification and restore rehearsal as versioned one-off commands using the same runtime and configuration as the service. Require explicit target selection and a dry run. Rehearse restoration into an isolated database. Android equivalents are in-app import, backup validation and consented recovery, never an exposed admin API. **Proof** — repeat a migration safely, compare counts and identifiers, and demonstrate no production writes during rehearsal.

## Decision

Keep the optional service single-instance unless measured demand or an availability requirement justifies complexity. Before expanding service use, prioritise readiness, safe logs, restore rehearsal and release traceability. If the service is already relied on by users, move these items forward immediately. This assessment authorises no deployment, credential, network or storage changes.
