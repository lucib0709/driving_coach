# Driving Coach implementation plan

**Planning baseline** · 2026-12-16 · `main@fcd6a46` · specification v0.5 · implementation authorized, see execution state

Deliver one native, signed Android APK for local sideload. **GitHub Actions is the primary and sufficient build, automated test and APK generation environment.** The owner needs a browser and an Android phone for installation. No owner installation of Android Studio, SDK, JDK, Gradle, adb, emulator or CLI. Physical validation additionally needs appropriate test hardware. See D12 and the browser steps in the test matrix. The baseline has specifications, agent instructions, seed tasks, eight vehicle JSON files plus generic, a profile schema and experimental analytics 0.1.0. There are no Android sources, wrapper, SDK configuration, CI, measured compatibility results or signing inputs in the project. Build-time downloads are allowed. The installed application must work fully offline.

## How to execute

1. Read [AGENTS](../../AGENTS.md), [PLANS](../../PLANS.md), [README](../../README.md), numbered specifications 01–12, both prompts, configuration and vehicle files. Use the [state](EXECUTION_STATE.md) and current Git status/diff to avoid redoing work. Preserve unrelated changes. Once authorized, start [001.1](../../tasks/001-project-bootstrap.md#t001-1).
2. Follow the [ordered task index](../../tasks/README.md). Each linked child gives dependencies, files, ordered changes, acceptance, tests, physical obligations, risk and effort. Read [decisions](DECISIONS.md) before selecting APIs or changing policy. The [trace map](TRACEABILITY.md) defines scope and [matrix](TEST_MATRIX.md) expands check codes to commands and protocols. All paths refer to this Git root.
3. For each child start with a failing behavioral test or explicit measurable check, implement the smallest coherent slice, exercise adverse paths, inspect diff and public-data safety, run its codes and the standing checks below. Keep changes reviewable. Update state with exact results before moving on. No production work in this planning change. No commits, merge, push, release publication or signing-secret changes without authorization.
4. S = one localized change, M = a feature with integrations, L = multiple seams or failure modes requiring smaller reviewed increments inside the task. Medium reasoning suits established patterns. High reasoning is recommended for policy, concurrency, tooling, inference, migrations and validation. Sizes describe complexity, not elapsed time.

## Milestones and gates

| Slice | Tasks | Software exit | Required additional evidence |
|---|---|---|---|
| S0 Foundation | 001 | Rebuildable debug APK, JVM replay, Compose shell, CI and enforced graph | Clean and cached builds, negative tests and emulator smoke |
| S1 Garage, connection and workbench | 002–004 | Select, discover, inspect, capture, replay, delete and export safely | H1–H3, H7 on integrated workbench |
| S2 Data Collector | 005–006 with 004 | Internal debug APK and collection guide, phone fusion, durable screen-off session, explicit recovery | 006.3 H1–H7 including timed tests. Field gate before S3 release |
| S3 Analysis | 007–008 and 009.1 | Validated deterministic rules, scores and accessible evidence report | R1–R3, annotation audit, H6–H7. No promotion past S2 field gate without proof |
| S4 Offline MVP | rest of 009, 010, 011 | History, statistics, health, bilingual UX, retention and deletion. 011.1 freezes a software candidate | Signed install and upgrade, H1–H8 on final candidate, label review and release checklist through 011.4 |
| S5 Separate P1 increments | 012.1–012.9 | Per-feature opt-in build, verified fallbacks | Relevant MVP gates plus named H rows. No dependency on OEM work for generic P1 |
| S6 Enhanced and research | 013.1–013.10 | Empty safe registry first, then per-variant reviewed additions | H10 plus applicable regressions for every enabled binding. Research may conclude no-go |

**Critical path.** 001 → 002 → 003 → 005.1–005.3 → both 005.4 and 005.5 → 005.6 → 006.1–006.3 → 007 → 008 → 009 → 010 → 011.1–011.4. The 004 branch also starts after 003 and joins at 006.3. Inspector and trace can progress independently after 004.1. Arrange devices and private consent early and run bench checks as soon as possible. Signing and field availability may dominate calendar time.

**Which field cases apply.** Use H codes cumulatively. S1 runs the relevant connection, workbench, accessibility and privacy cases. S2 adds recorder, recovery, calibration, collector export/erase and the full timed H4 trials. H6 at S2 verifies source quality and axes, H7 covers existing screens. Label accuracy, final report, DTC, history and signed upgrade cases first become due when those features exist. S4 repeats the complete H1–H8 matrix. Earlier checkpoints never count later cases as passed.

**Dependency meaning.** A child edge requires the preceding software contract and passing relevant software checks. A parent seed rolls up all children. 011.1 is the 011 software gate for 012 and 013. The two later tracks are independent and require scope authorization. Each 012 increment can proceed separately. 013.3–013.7 are independent after 013.2. 013.9 can test generic context with fakes but each live feature requires its own H10-approved binding. 013.10 is research only. Repeat 011 regression, signed install and impacted field runs on any later release candidate.

If hardware is absent, mark pending field obligations and continue independent JVM, fixture, UI and integration work permitted by PLANS. S3 replay development can follow S2 software readiness. Never declare S2 passed, promote S3 or ship around a failed or missing field gate. If a software dependency itself is blocked, work only on unaffected contracts or other unblocked tasks and record the precise missing proof. Do not waive failed checks.

## Module key and permitted production graph

Paths are provisional until 001. Each Gradle path maps directly to directories, e.g. `:data:obd` → `data/obd`. In task file lists, `O/ElmSession.kt` means `data/obd/src/main/kotlin/<package>/ElmSession.kt`. Root package `ro.drivingcoach` plus module segments. Explicit `src/`, `schemas/` and build paths are relative to the module root, `res/` means `src/main/res/`. Braces expand to individual files. Each implementation also owns `src/test/kotlin/<package>/<Subject>Test.kt`, `src/androidTest/kotlin/<package>/<Flow>Test.kt` where relevant, fixture manifests, migrations and EN/RO resources for any new text. Files can be split to keep responsibilities small. Record final paths.

| Key | Gradle project | Kind and permitted direct project dependencies |
|---|---|---|
| D | `:core:domain` | JVM, no other project. Immutable facts, ports and typed errors. Kotlin stdlib and coroutines-core for Flow contracts |
| U | `:core:application` | JVM → D. Commands, synchronization, eligibility orchestration, presentation facts |
| K | `:core:analytics` | JVM → D. Pure, deterministic state machines, math and scoring |
| C | `:data:vehiclecatalog` | JVM → D. Decode bundled bytes supplied at composition, typed validation |
| O | `:data:obd` | Android library → D. Internal protocol, scheduler, policy, transport implementations. Keep parser Android-free for host tests |
| N | `:data:sensors` | Android library → D. SensorManager and platform location callbacks |
| S | `:data:storage` | Android library → D. Room, private storage, SAF writer, retention and export mapping |
| B | `:platform:recording` | Android library → U, D. Service host and Android lifecycle, notification, wake and permission prerequisites |
| DS | `:core:designsystem` | Android library, no project dependencies. Stateless Material 3 components |
| G, F, Y, H, X, P | `:feature:garage`, `:feature:connection`, `:feature:trip`, `:feature:history`, `:feature:developer`, `:feature:settings` | Android libraries → U, D, DS only. Health in Garage, report in Trip. No feature-to-feature access |
| T | `:test:replay` | JVM → D. Fakes, clocks and synthetic scripts. Consumers use test configurations only |
| app | `:app` | Android application → all production modules. Constructor wiring, assets, navigation, permission and document launchers, no business rules |
| root | `build-logic/` | Included build for conventions, checks and fixtures. No production dependency |

Enforce an explicit matrix for project, variant, plugin, external and test dependencies. Only tests can add T. Put multi-module Android integration tests in app. Host consumer tests use T data and production entry points in the consumer, avoiding test cycles. Keep T free of Android adapters. Product demo uses an isolated synthetic asset and the production replay reader, never T or a backdoor into live Bluetooth. JVM modules cannot import Android, Room or Compose. Application cannot construct repositories or analytics. UI may use Compose and lifecycle APIs, never Context-based storage, location, sockets or DAOs. No service locator in UI. Mappers live at the edges. D02 defines checks.

## Contracts and runtime ownership

- D defines VehicleDefinition, VehicleInstance, AdapterInstance, LocalDriver, SignalDefinition, immutable CapabilitySnapshot and provenance. VehicleProfileRepository.resolve returns definitions and revision. GarageRepository manages consent and selection. Snapshot binds instance, adapter firmware, verified protocol/responders, timestamp, profile digest, signals, quality and measured rates. Separate unverified seed, reviewed binding and live observation.
- VehicleTelemetrySource exposes suspending connect(config), disconnect, samples Flow and status StateFlow. PhoneTelemetrySource exposes start, stop and samples. DiagnosticSession, DeveloperSessionRepository and a document export port serve stationary tools. TripRepository saves checkpoints, completes, queries, annotates and deletes. RecordingControl starts/stops and exposes RecordingStatus. D owns fusion, EventDetector.accept/finish/reset and score strategy interfaces. K implements them with immutable config and per-session state. No Android types in ports.
- One app-scoped arbiter grants one lease at a time. Foreground-only connection setup can transfer the lease to diagnostic or recording after fresh checks. Transfer drains pending work and increments generation. No VM owns transport. B creates and owns the active U coordinator scope using injected factories from app. The coordinator combines streams, calls analysis ports and writes checkpoints. Views observe immutable summaries at a bounded cadence. Process recreation never reconstructs a lease from DB alone.
- Pipeline is timestamped input → validated normalized sample → ordered quality windows → calibration and fusion → detector → exposure and score → repository → immutable reports. Use injected clock, dispatchers and IDs, structured child jobs, bounded queues and explicit overflow gaps. Preserve cancellation and close blocking reads. Data loss is visible and invalidates dependent windows. Never block main or swallow failures.

| Current state and input | Transition and durable action |
|---|---|
| Idle, selected car and visible user request | Connecting → ready or explained failure. Bootstrap checked standard reads only. Parked gate for diagnostics |
| Ready, parked start with valid grants | Acquire recording lease, promote FGS, create snapshot and first checkpoint, publish recording when sources live. Roll back on failure |
| Recording, one source lost | Degraded, mark affected intervals and reset detectors. Reconnecting substate while retrying. Retain legally available other sources |
| Verified reconnection | New source epoch and critical capability snapshot, measured gap and warm-up. Resume same trip only with sufficient identity |
| Stop from app or notification | Always honor promptly. Finalizing → completed or interrupted. Cancel retries and reads, finish qualified evidence, flush, release everything. Controls intended for use while parked |
| Critical grant loss, uncertain timeout, disk failure or unrecoverable fault | Stop unsafe work, mark interrupted where possible. If DB unavailable reconcile last committed prefix next launch |
| Missing owner on next launch | Interrupted, show last persisted time and known/unknown loss. Offer explicit parked resume with fresh checks and new segment or new trip. No resurrection |

## Acquisition and persistence contracts

Treat [03](../03-telemetry.md) as the exact legacy inventory and rate budget. 003.3 must implement separate test vectors for speed 010D, RPM 010C, load 0104, coolant 0105, throttle 0111, pedals 0149/014A/014B, MAF 0110, MAP 010B, intake 010F, fuel level 012F, ECU voltage 0142, oil 015C, fuel rate 015E and trims 0106/0107. Verify conversions, scope and legal source before enabling. Throttle is distinct from pedal. Standard discovery starts at 0100 and follows only advertised continuation support. VIN 0902 requires separate consent. No guessed decoder, ECU address or response semantics.

Use Room foreign keys, explicit non-destructive migrations and schema history from v1. Implement [05](../05-architecture.md) logical tables. Add trip_segment (monotonic origin, UTC anchor, snapshot, calibration revision), gap (source, bounds, reason and uncertainty), raw_chunk (trip, segment, sequence range, encoding version, checksum, samples), checkpoint (cursor, counters and exposure), score_revision, settings, diagnostic_session and draft. Keep vehicle_profile_revision, rule bytes/digests and decoder/algorithm versions for referenced trips. Trip stores selected driver/vehicle, coverage, distance source and statuses. Samples retain sequence, send/receive or sensor time, unit, value or reason, source/ECU, latency and quality. Event evidence and original annotation audit survive raw expiry. Keep location separately removable.

Use one transactional writer with unique (trip, segment, sequence) semantics, batched chunks and small indexed summaries. Never hold a transaction across Bluetooth or UI calls. Test crash before and after each commit. Benchmark throughput and DB growth before changing layout. Enforce default retention and the storage ceiling from the first collector build. 010.2 adds user controls. Use explicit retention and local export per D06. No network permission, remote dependency at runtime, analytics SDK, accounts, backup of sensitive records or personal data in public output.

## Standing completion rule

Run scoped unit tests, applicable replay and instrumentation, lint, formatting, architecture and privacy review on every implemented change as soon as commands exist. Rebuild and run the complete software matrix at milestone boundaries. Check actual device results separately. Review acceptance, errors, cleanup, migrations, safety, offline behavior and dependency changes. Update trace, decisions, matrix, task and state together if scope changes. Use [execution prompt](../../prompts/02-execute-plan.md) only after implementation approval.
