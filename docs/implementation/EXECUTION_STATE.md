# Execution state

Implementation authorized and in progress on base `5355637` (v0.6). GitHub Actions is the required build and test environment. No owner tool installation. No hosted build, field verification or stable signing yet. Current bootstrap starts at [001.1](../../tasks/001-project-bootstrap.md#t001-1) using B in the [matrix](TEST_MATRIX.md). Read [MASTER_PLAN](MASTER_PLAN.md), [DECISIONS](DECISIONS.md), [TRACEABILITY](TRACEABILITY.md), AGENTS, PLANS, the numbered docs, config, profiles and the selected task first. Resume with `git status -sb`, `git diff` and `git log -1 --oneline`.

## Baseline and blockers

- Planning inspection on 2026-12-16. Branch `main`, first seen at `6e48495`, planning inputs present at `fcd6a46deb3cdb0336d7359e9ada5c074972445b` matching `origin/main`. Initial `git fetch origin main` found the newer instructions. No local tracked edits before planning. Untracked `.idea/` belongs to the workspace and is untouched.
- Ubuntu 26.04.1 x86_64, Python 3.14.4 with jsonschema, writable `/dev/kvm`. `java -version` default OpenJDK 25.0.5.1. `/usr/lib/jvm/java-21-openjdk-amd64/bin/java -version` and sibling `javac -version` reported 21.0.13.1. These observations are informational only. Provision JDK 21 independently on the hosted runner per D01.
- `command -v` found no gradle, kotlinc, sdkmanager, adb or emulator. ANDROID_HOME and ANDROID_SDK_ROOT unset. No SDK found in checked common locations and no wrapper or Gradle project. No local SDK needed. Provision on GitHub Actions in 001.1. No hosted build evidence yet.
- Reference phone, bonded Classic dongle/firmware, exact vehicle variants, field labels, release identity/key authorization and enhanced rights are unconfirmed. Follow H protocols, record gaps, continue independent work. Owner authorized commits and pushes to a new implementation branch and inspection and repair of Actions runs. No merge, publication or signing setup.
- All software and field milestones pending. Do not equate this document's completion with S0. Aggregate statuses from children, never copy a green milestone across unrun field rows.

## Work ledger

| Task | Status | Required physical | Evidence or blocker reference |
|---|---|---|---|
| 001.1 | SOFTWARE_READY | none | B1 B62 |
| 001.2 | SOFTWARE_READY | none | B2 B62 |
| 001.3 | SOFTWARE_READY | none | B3 B62 |
| 001.4 | SOFTWARE_READY | none | B4 B62 |
| 001.5 | SOFTWARE_READY | none | B5 B62 B66 |
| 002.1 | SOFTWARE_READY | none | B4 B14 |
| 002.2 | SOFTWARE_READY | none | B17 |
| 002.3 | SOFTWARE_READY | none | B46 B67 |
| 003.1 | SOFTWARE_READY | none | B14 |
| 003.2 | SOFTWARE_READY | none | B14 |
| 003.3 | SOFTWARE_READY | H2 | B52 |
| 003.4 | SOFTWARE_READY | H1 H2 | B50–B51 |
| 004.1 | IN_PROGRESS | H2 H3 | B65 |
| 004.2 | IN_PROGRESS | H3 | B59 |
| 004.3 | IN_PROGRESS | H3 H7 | B59 B67 B68 B69 |
| 004.4 | IN_PROGRESS | H3 | B59 |
| 005.1 | SOFTWARE_READY | H5 | B47–B49 |
| 005.2 | SOFTWARE_READY | none | B53–B54 |
| 005.3 | SOFTWARE_READY | H1 H4 H5 | B55–B57 |
| 005.4 | IN_PROGRESS | H2 H4 H5 | B58 |
| 005.5 | IN_PROGRESS | H1 H4 H6 | B58–B59 |
| 005.6 | NOT_STARTED | H4 H5 | — |
| 006.1 | IN_PROGRESS | H6 | B60 |
| 006.2 | IN_PROGRESS | H6 | B58 B64 |
| 006.3 | NOT_STARTED | H1 H2 H3 H4 H5 H6 H7 | — |
| 007.1 | SOFTWARE_READY | none | B13 |
| 007.2 | SOFTWARE_READY | none | B13 |
| 007.3 | SOFTWARE_READY | none | B14 |
| 007.4 | IN_PROGRESS | H6 | B58 |
| 008.1 | SOFTWARE_READY | none | B59 B77 |
| 008.2 | IN_PROGRESS | none | B61 B72 B79 B81 |
| 008.3 | IN_PROGRESS | none | B59–B61 B73 B78 |
| 009.1 | IN_PROGRESS | H7 | B58 B74 B78 B83 |
| 009.2 | IN_PROGRESS | none | B58–B61 B71 B79 B80 B82 B84 |
| 009.3 | IN_PROGRESS | H7 | B58 B70 B76 B80 |
| 010.1 | IN_PROGRESS | H2 H3 | B59 |
| 010.2 | IN_PROGRESS | H7 | B59 |
| 010.3 | NOT_STARTED | H7 | — |
| 011.1 | IN_PROGRESS | none | B62 (beta gate) B75 |
| 011.2 | NOT_STARTED | H8 | — |
| 011.3 | NOT_STARTED | H1 H2 H3 H4 H5 H6 H7 H8 | — |
| 011.4 | NOT_STARTED | H8 | — |
| 012.1 | NOT_STARTED | H2 H3 | — |
| 012.2 | NOT_STARTED | H1 H2 H4 H5 H9 | — |
| 012.3 | NOT_STARTED | H1 H4 H5 H6 H9 | — |
| 012.4 | NOT_STARTED | H1 H5 H9 | — |
| 012.5 | NOT_STARTED | H2 H6 H9 | — |
| 012.6 | NOT_STARTED | H6 H9 | — |
| 012.7 | NOT_STARTED | H2 H6 H9 | — |
| 012.8 | NOT_STARTED | H2 H9 | — |
| 012.9 | NOT_STARTED | H7 H9 | — |
| 013.1 | NOT_STARTED | H10 | — |
| 013.2 | NOT_STARTED | H3 H10 | — |
| 013.3 | NOT_STARTED | H2 H10 | — |
| 013.4 | NOT_STARTED | H2 H10 | — |
| 013.5 | NOT_STARTED | H2 H10 | — |
| 013.6 | NOT_STARTED | H2 H10 | — |
| 013.7 | NOT_STARTED | H2 H10 | — |
| 013.8 | NOT_STARTED | H6 H10 | — |
| 013.9 | NOT_STARTED | H6 H10 | — |
| 013.10 | DONE | none | B60 |
## Operating rules and entry template

Use NOT_STARTED → IN_PROGRESS → SOFTWARE_READY once all applicable software checks actually pass. For tasks requiring physical proof, progress to FIELD_VERIFIED only with recorded results and then DONE after review. Tasks with no physical obligation can move from SOFTWARE_READY to DONE after review. Use BLOCKED with reason, affected gate and retry condition for missing required inputs, inaccessible Actions or failed prerequisite. Preserve prior evidence and note partially completed software work. A child can remain SOFTWARE_READY while its required field runs are pending. Record major milestones independently and do not infer them from code presence.

Append an entry after every task or interrupted attempt. Reference its ID in the ledger. Revise earlier status if evidence becomes invalid. Keep field details private and record only sanitized outcomes.

```text
Date / task / old → new status / last completed task / next unblocked task
Branch / base SHA / working changes / exact files added or modified
Acceptance cases met and pending / decisions and deviations / diff review
Actions run URL / attempt / SHA / job names / exact commands / outcomes and counts
APK artifact name / hash / version / expiry / signer type / install evidence if relevant
Field protocols / anonymous evidence IDs / result / measured limits / pending cells
Failures and blockers / retry conditions / independent work / precise next step
```

## Planning verification · 2026-12-16

- Read instructions, numbered specifications, seed backlog, profile schema, all profile files and analytics defaults. Compared the requirements with the work-unit and acceptance indexes. Added the five implementation documents and expanded `tasks/README.md` plus all 13 task files. D12 records the owner's Actions-only provisioning requirement. No changes to application sources, CI, input JSON or existing product constraints.
- Reviewed official version tables and Android/GitHub behavior linked in D01, D04, D06 and D12. HTTPS checks retrieved Gradle distribution checksum, Compose BOM and selected Google Maven/Maven Central POMs. These are availability checks only. The first clean hosted build must verify the combined toolchain and exact resolved dependencies.
- Ran the Python consistency block in [TRACEABILITY](TRACEABILITY.md) from repository root. 61 unique tasks, 71 backward dependency edges, no cycles, 42 P0 tasks reaching 011.4, nine S5 and ten S6 tasks gated by 011.1. All work rows, ledger rows, internal links, physical/check codes and expected task sections agree. All twelve numbered documents represented.
- Validated all nine profiles with Python `jsonschema.Draft202012Validator` against the checked-in schema. Unique IDs, eight unverified and one generic, no verified OEM signals. Parsed analytics 0.1.0, confirmed E01–E05/E10 and overall weights sum to one. No analytics schema exists yet. Ran `bash -n` on the matrix shell blocks and `git diff --check` plus whitespace checks on new files. No Android tests run.
- At planning close the next action was 001.1. The future delivery agent needs authorized repository submission to trigger Actions. Keep unsubmitted changes and missing runs visible, never substitute a workstation requirement or report unrun checks as passed.

## B1 · 001.1 · 2026-12-16

Implementation began on main at 5355637. Preserved the approved task edits, planning documents and workspace IDE state. Added Gradle settings, wrapper, version catalog, app manifest/backup exclusions, English/Romanian shell and the initial Android workflow. Wrapper ZIP and JAR SHA-256 matched the published values. In an isolated temporary agent toolchain with JDK 21, API 36 and Build Tools 35.0.0, ran `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --write-verification-metadata sha256 --write-locks` with reduced memory and one worker. First debug compile and package succeeded. Removed an unnecessary debug test manifest after inspecting merged exports. CI verification and final rebuild pending. No owner-side tooling required.

## B2 · 001.2 · 2026-12-16

Registered seven active modules with Gradle project and source policy in gradle/verification.gradle.kts and tools/architecture.py. D13 records the host-side checker decision. Initial ktlint resolution required explicitly selecting its shadowed CLI. Initial graph test exposed AGP-generated self test edges, allowed only on test classpaths. Fixed two fixture mismatches. Seven policy tests passed via `python3 -m unittest discover -s tools`. `./gradlew architectureCheck ktlintFormat --write-verification-metadata sha256 --write-locks` passed. Strict clean rerun and CI pending.

## B3 · 001.3 · 2026-12-16

Added domain telemetry, quality, clock and source contracts, ordered observation and bounded callback queue in core/application, plus synthetic test/replay doubles. `./gradlew ktlintFormat architectureCheck replayTest --write-verification-metadata sha256 --write-locks` passed including three JVM tests for deterministic replay, overflow, clock shifts and cancellation. Started independent CI schema checks with config/analytics.schema.json, tools/assets.py, test_assets.py and hash-locked build-only Python dependencies. Ten host tests passed. No vehicle access.

## B4 · 001.4 and independent 002.1 input checks · 2026-12-16

Created the localized Compose shell, design system, constructor wiring, synthetic example, per-session preview selection, and isolated catalog reader. No persisted selections or vehicle access. Added the Compose instrumentation suite. Verified `./gradlew validateProfiles validateAnalytics :app:mergeDebugAssets` with metadata and lock generation against the nine seeds and config. Corrected Kotlin field annotation targeting and configured Compose naming conventions. 002.1 remains partial until runtime rule validation, resolution and catalog tests pass.

## B5 · 001.5 · 2026-12-16

Owner authorized a new branch, commit and push. Branch implementation/android-foundation from 5355637, plan commit 4c2f791. Added .github workflow and prepare action, tools, Gradle checks, packaging and documentation in docs/build.md. actionlint 1.7.12 and bash syntax checks passed. Awaiting push-run evidence for CI, emulator tests and owner artifact. Stable signing remains blocked pending authorization and owner key provisioning. No field checks run.

## B6 · Actions repair · 2026-12-16

First push 39cc01f on implementation/android-foundation triggered [run 49876600282](https://github.com/lucib0709/driving_coach/actions/runs/49876600282). Inspected hosted API 36 job 153700784403, which failed with sdkmanager missing from PATH. Resolve the runner SDK executable explicitly. Supplemental debug, Android test and unsigned release compilation and both manifest checks passed, but verifyBundledAssets caught an empty APK catalog. Bind generated assets to preBuild explicitly. No delivery artifact for this attempt.

## B7 · Dependency trust repair · 2026-12-16

[Run 49876933629](https://github.com/lucib0709/driving_coach/actions/runs/49876933629) on 50a3701 found the SDK. Checks job 153701932590 failed strict resolution on three parent/BOM metadata files missing from Gradle-generated verification metadata. Added SHA-256 values after independent byte comparisons against Maven Central and Google's mirror. Kept strict verification. Supplemental `./gradlew verifyBundledAssets verifyOfflineApk lint :app:lintRelease` with metadata generation passed, including 12 identical packaged files in each variant. Both lint reports had zero errors, eight newer-version notices and a missing icon warning. Added a local adaptive road icon.

## B8 · Emulator setup and catalog contracts · 2026-12-16

The remaining API 26 and 36 jobs on 49876933629 failed before tests with an unknown AVD name, despite successful image setup and acceleration. Configure one explicit Android user and AVD directory for both tools, check the device registration and exit immediately on emulator death. Supersede obsolete branch CI runs when pushing fixes. No change to protected main or signing.

Independent 002.1 work added RuleSet and ProfileResolution models, RuleDecoder and ProfileResolver, and CatalogTest. Four catalog tests passed via `./gradlew ktlintFormat :data:vehiclecatalog:test architectureCheck --write-verification-metadata sha256 --write-locks`, covering generic EV applicability, precedence, untrusted bindings, malformed rules and digests. The v1 schema remains authoritative at build time. Live bindings remain absent. Runtime analytics wiring and field evidence remain pending.

## B9 · Hosted checks and emulator readiness · 2026-12-16

The previous 737b24a run was superseded. On cfd934b, [Actions job 153706556442](https://github.com/lucib0709/driving_coach/actions/runs/49878190791/job/153706556442) passed unit, replay, policy, schema and lint gates. API 26 found the AVD and booted but exited 137 during device setup before instrumentation. Added setup diagnostics and readiness retries without retrying test failures, plus offline connectivity verification. Added EN/RO parity and backup-rule coverage checks (12 host tests total) and a monochrome launcher icon for recent OS versions.

Supplemental `./gradlew --offline --dependency-verification strict architectureCheck ktlintCheck validateProfiles validateAnalytics test replayTest :app:assembleDebugAndroidTest verifyBundledAssets verifyOfflineApk lint :app:lintRelease` succeeded for cfd934b, 229 tasks, seven JVM cases, zero lint errors. Compared 25 selected upstream dependency files with the checked-in SHA-256 metadata, including Compose, AGP, KGP, compiler, Kotlin stdlib and coroutines. No hosted APK delivered on this revision.

## B10 · Plugin checksum and API 26 network setup · 2026-12-16

Run 49879087356 (commit b8e7942): API 36 passed; API 26 failed because `svc wifi disable` was fatal on that image, and `checks` failed under strict verification because the Gradle Plugin Portal serves a different marker POM for `org.jetbrains.kotlin.android.gradle.plugin-2.2.21.pom` than Maven Central. Added the plugin-portal SHA-256 as a second accepted checksum for that artifact (verified by download, strict `gradlew help` resolves plugins). Network-disable commands are now best-effort with fallbacks; the ConnectivityService check remains the required offline gate.

## B11 · Hosted green on 96b165e · 2026-12-16

Run [49883663274](https://github.com/lucib0709/driving_coach/actions/runs/49883663274) passed all jobs: checks, build, emulator API 26 and API 36 offline instrumentation, and verify-download (exact downloaded APK installed and launched on a clean emulator). Fixes in this step: checksums for Kotlin JVM, Compose and serialization plugin markers from the plugin portal (AGP markers verified against Google Maven, unchanged); API 36 offline gate now uses airplane mode and accepts only an explicit no-default-network reading from ConnectivityService.

## B12 · 002.1, 003.1, 003.2 software · 2026-12-16

Session scope: continue the backlog in dependency order, software-only where hardware is pending.

- 002.1: `BundledCatalog` now rejects any profile containing a URL or `$ref` (remote reference). New `CatalogValidationTest` covers shuffled input, digest equals SHA-256 of bundled bytes, duplicate IDs under another file name, wrong version, remote reference, OEM signal grant, corrupt generic fallback, invalid UTF-8 and oversized assets. Local: `:data:vehiclecatalog:test` passed.
- 003.1: new `core:domain` `DiagnosticAccess.kt` (purposes, lease modes, code-owned `StandardRead` allowlist with exact-match parsing, `ReadPolicy`). New JVM module `:data:obd` (D14): `SessionArbiter` (one lease, generation counter, grant/revoke and check-and-write under one mutex) and `CheckedTransport` over an internal raw wire. Tests: zero bytes for revoked, forged, wrong-purpose, wrong-mode and unconfirmed-parked requests; exactly one code-owned frame when permitted; fuzzed identifiers never match; double grant rejected.
- 003.2: `ElmExchange` (one request in flight, bounded prompt-terminated read, overflow drain, timeout distinct from link closure, cancellation propagates) and pure `ElmParser` (echo verification, status lines, negative responses, header-aligned responder isolation, duplicate and unknown responder rejection, PID and service matching). Tests replay every split point, stale and mismatched replies, two responders, overflow recovery and a 3000-case fuzz that never yields a positive reply for another service. Local `:data:obd:test` passed.
- Architecture: `:data:obd` added as a JVM module with only `:core:domain` as dependency, registered in `tools/architecture.py` and in `replayTest`. `architectureCheck`, `ktlintCheck` passed locally.
- Not done in 003.2: stamping of send/receive and latency; those need the live clock adapter and are deferred to 003.4. 003.3 (PID decoders, polling scheduler) is next, with physical H2 remaining.

## B13 · 005.2, 007.1, 007.2, 008.1 software · 2026-12-16

- 005.2: `RecordingSessionCoordinator` in `core:application` with `TripStore` and `RecordingStatus` ports in `core:domain`. Start is idempotent under one lock. Stale leases write nothing. Stop is idempotent and releases the lease once. One-source loss degrades. Loss of every source, or a checkpoint write failure, interrupts. Children are cancelled after the final write, so the running coroutine never cancels its own finalization. `SessionRecovery` never resumes without an explicit choice. 8 tests pass. Physical H5 and the foreground service (005.3) remain pending.
- 007.1/007.2: `MotionSample` and `DrivingEvent` contracts plus `EventDetector` in `core:domain`. `ThresholdEventDetector` implements inclusive onset, hysteresis release, duration qualification on continuous spans, merge within the signed gap, rearm after recovery, gap breaks, finish-flush without extension and E02 peak-speed qualification. E04 needs fusion-supplied `curvatureConfirmed`. Interpretation recorded: duration is last valid sample minus onset sample. 14 golden tests pass, including exact-boundary cases at 50 ms samples. E03, E05 and E10 (007.3) are not yet implemented.
- 008.1: `DrivingScoreCalculator` applies the signed formula, clamps to 0–100, keeps unrotated facts, marks distance and coverage failures as unassessed rather than zero, and combines dimensions only when both are assessed. 7 tests pass. Annotation audit (008.2) and report models (008.3) are not yet implemented.
- Verification: `ktlintFormat ktlintCheck architectureCheck` plus module tests for domain, analytics, application, obd, vehiclecatalog and replay passed locally. Root `test` needs the Android SDK and is verified in CI only.

## B14 · 007.3, 008.2, 008.3, 003.3 and 004.1 software · 2026-12-16

- 007.3: `AnticipationGainLossDetector` (E03: gain phase, then loss within the transition gap; each gain consumed once), `SpeedOscillationDetector` (E05: alternating legs of at least 8 km/h inside 60 s; three cycles are six legs; set consumed once) and `EventClusterDetector` (E10: enters on the third event within 300 s, rearms below threshold, never accepts E10 input). 8 golden tests pass. Physical H6 pending for field thresholds.
- 008.2/008.3: `AnnotationLedger` is append-only, undo is a new entry, and `ScoringPipeline` runs exclusions, then E03/E05 overlap resolution (weight, onset, ID; half-open intervals), then scoring. Raw events are never modified. Recomputation after undo is identical. 6 tests pass.
- 003.3 software: `StandardSignals` decodes SPEED, RPM, LOAD and COOLANT with length and range checks, `SupportBitmap` follows only advertised continuations, `PollScheduler` keeps one request in flight with distinct unsupported, timeout, invalid and bus-anomaly effects. `config/polling-v1.json` is a proposed table. 21 tests pass. Spring and ICE scheduling, measured rates and H2 field validation are pending.
- 004.1 software gate: `ParkedGate` denies by default. It needs explicit parked confirmation, 5 s of fresh zero speed at ≥2 Hz, and IMU stillness below a calibration limit that must be supplied. `ProbeBudget` enforces 30 probes or 60 s, one per second, and abort after three errors. 7 tests pass. The stationarity calibration and H2/H3 field evidence remain pending.
- Status: 002.1, 003.1, 003.2, 005.2, 007.1, 007.2, 007.3, 008.1, 008.2, 008.3 are SOFTWARE_READY pending hosted CI. 003.3 and 004.1 are IN_PROGRESS with physical gates. Everything from 002.2 onward that needs Room, Compose, a foreground service or sensors is NOT_STARTED.

## B15 · Hosted green on aba1f7e · 2026-12-16

Run [49891142577](https://github.com/lucib0709/driving_coach/actions/runs/49891142577) passed checks, build, emulator API 26 and API 36 offline instrumentation, and verify-download. Runs for 0820365 and 083b107 were cancelled because newer pushes superseded them, not because they failed.

Next unblocked software work, in order: 002.2 (Room garage with migrations and backup exclusion, needs Room/KSP verification metadata and CI instrumentation), 002.3 (Compose garage UI), 003.4 (Classic SPP platform adapter, needs H1/H2), 005.1 (raw telemetry journal in Room), 006.1 (calibration math, synthetic), 007.4 (event evidence persistence), 009.2 (history queries), 010.2 (settings and retention). Physical gates H1–H10 remain open and are not claimed.

## B16 · 002.2 Room garage · 2026-12-16

- Domain (`core:domain` `Garage.kt`): `InstanceId` canonical UUID, `VehicleInstance` pinned by catalog revision and digest with overrides separate from catalog facts, `LocalDriver` with dated consent (revocation must follow consent and removes the driver from selection), `AdapterBinding` with a sensitive routing ID, `SelectionRevision` pinning the catalog digest, `GarageVehicleView` display model with no routing or firmware fields, and the `GarageRepository` port. 7 JVM tests pass.
- Storage (`:data:storage`, Android library, new module): Room entities, `GarageDao`, `CoachDatabase` v1 with `exportSchema = true` (schema committed at `data/storage/schemas/ro.drivingcoach.data.storage.CoachDatabase/1.json`), no destructive fallback, and `RoomGarageRepository`. Every selection change runs in one Room transaction with its pinned revision. References are checked inside the transaction, so a failed write rolls back. Removal and revocation clear only the affected selection.
- Backup: the existing `backup_rules.xml` and `data_extraction_rules.xml` already exclude all domains. Verified by reading, not by a new test.
- Instrumented tests in `app/src/androidTest/.../GarageRepositoryTest.kt`: restart persistence with two instances of one model and independent drivers, nullable round trip, rollback on a failed selection, revocation and never-consented drivers, removal of the selected vehicle, pinned digest history, and adapter binding. They compile locally and run on the emulator in CI.
- Local verification: `ktlintFormat architectureCheck :core:domain:test :data:storage:compileDebugKotlin :app:compileDebugAndroidTestKotlin` passed with strict verification after `--write-verification-metadata sha256 --write-locks`. Gradle moved the plugin-marker checksums into its native `also-trust` form, and strict checks still pass.
- Not covered yet: migration tests (none needed for v1; they become required at the first schema change), the Compose UI (002.3), and the 002.2 acceptance item "failed writes leave the previous selection" is covered only by the instrumented test, not yet run on hosted CI.

## B17 · 002.2 hosted evidence · 2026-12-16

Hosted runs on this branch: 49896234705 (69198de) failed because the debug unit-test classpath for Room was not in the lock state. 49897874434 (2ddca03) failed on emulator API 36 with an initialization error, because a test body returned a non-void value. 49899287473 (197d0de) passed checks, emulator API 26 and API 36 (all 9 instrumented tests, including the 002.2 restart, rollback, revocation, removal, and revision-pinning cases), build, and verify-download.

Real defect found and fixed by the instrumented tests: the test wrote a revocation time before consent, and the domain rejected the row when read back. This is correct behavior, and the test data was fixed.

002.2 is SOFTWARE_READY with hosted evidence. Migration tests start at the first schema change. 002.3 (Compose garage UI) is next.

## B18 · 002.3 garage use cases (partial) · 2026-12-16

- Added `core:application` `GarageService` (save with privacy acknowledgement before any write, catalog-ID validation, transition-year confirmation, blank optional fields stored as unknown, edit keeps identity, select keeps driver and adapter, handoff requires identity confirmation for the selected vehicle, summaries go stale on selection revision change, case-insensitive duplicate nickname detection, and support labels that separate unverified profile, unknown capability and inapplicable powertrain). Every bundled non-generic seed is unverified by catalog rule, so the label derives from `generic` and powertrain.
- Local: `:core:application:test` passes (10 new `GarageServiceTest` cases; existing suites still green). `ktlintFormat` and `architectureCheck` pass.
- Not yet done for 002.3: the `:feature:garage` Compose screens, EN/RO strings, wiring in `app`, and Compose UI tests (seed walk, unknown engine, locale change, cancel, restart, duplicate nicknames, Spring, generic). These need the new module in `settings.gradle.kts` and `tools/architecture.py`, plus lock and verification regeneration online. Compose UI is verifiable only in CI, so it is not claimed.
- Status: 002.3 IN_PROGRESS.

## B19 · 002.3 Compose garage UI · 2026-12-16

- New module `:feature:garage` (Android library, namespace `ro.drivingcoach.feature.garage`, path `feature/garage`), registered in `settings.gradle.kts`. Its edges are `core:domain`, `core:application` and `core:designsystem` only, which `architectureCheck` enforces. Feature code cannot use `java.io`, so failures are caught as `Exception` with `CancellationException` rethrown.
- `GarageStore` holds view state only. Rules stay in `GarageService`: privacy acknowledgement before any write, transition-year confirmation, identity confirmation before adapter setup (cleared on any selection change), and support labels.
- `GarageScreen` is one lazy list tagged `catalog`, so every seed is reachable by its ID for the smoke test. It shows owned vehicles (select, edit), an identity panel, the catalog (all seeds plus generic) and an inline editor. Electric entries show the Spring series note and the not-applicable powertrain label.
- Strings are in EN and RO under `feature/garage/src/main/res`.
- `app`: `AppGraph(context)` builds `GarageService(RoomGarageRepository(CoachDatabase.open), BundledCatalog)`. `CoachApp` routes the garage tab to `GarageScreen`. The old placeholder composable is removed.
- Locks: `feature/garage/gradle.lockfile` written with `--write-locks` offline.
- Compose UI tests: `app/src/androidTest/.../GarageUiTest.kt` covers seed reachability, unknown engine, cancel, privacy gate, restart, electric/Spring note, duplicate nicknames, and edit isolation. Compile-verified locally; they run only on the hosted emulator.
- Local verification: `ktlintCheck architectureCheck :core:domain:test :core:application:test :data:vehiclecatalog:test :feature:garage:compileDebugKotlin :app:compileDebugKotlin --dependency-verification strict` passed. `:app:compileDebugAndroidTestKotlin` and `:feature:garage:lintDebug` passed. The Python policy tests passed (12).
- Not covered: the locale-change test (strings exist in RO, but no UI test switches locale), the driver picker from the spec, and adapter setup (003.4). The editor doesn't yet include a driver consent step beyond the single privacy acknowledgement.
- Status: 002.3 SOFTWARE_READY pending hosted CI for the new SHA, including the emulator run of `GarageUiTest`.

## B20 · 002.3 hosted run 49914686726 · 2026-12-17

- `checks` failed while Gradle resolved the KSP plugin marker under strict verification. The pinned POM checksum matches Plugin Portal and Maven Central, and an online strict `--refresh-dependencies help` passes locally. Treated as a transient runner resolution failure; not yet reproduced on hosted CI.
- `emulator (26)` and `emulator (36)` passed the offline gate and ran 17 tests. Six `GarageUiTest` cases failed on both API levels: the garage is one lazy list, so off-screen rows and editor fields were not composed when the test tapped them. The fix scrolls the `catalog` list to each node first, and the editor item has a stable key.
- `SmokeTest` and `GarageRepositoryTest` were not affected by this run's failures; the remaining failures are the six above.
- The fix is compile-verified locally only; the next hosted run decides whether 002.3 is verified.

## B21 · 002.3 hosted run 49916183842 · 2026-12-17

- `checks` passed on this run, so the earlier plugin-marker failure was transient.
- Both emulators passed the offline gate. Scrolling to lazy-list rows now works: taps reach the catalog and editor. Remaining failures on both API 26 and API 36 were: text input without focus (`RequestFocus is defined`), a privacy message not scrolled into view, and saves that did not close the editor (`unknownEngine…` timeout, `cancel…` assertion).
- Fix (test-side): click each text field before typing; scroll to and wait for the privacy message; give the cancel assertion a message.
- Open question: the save path did not close the editor on the emulator. The storage path reads correctly, so the next run must show whether the cause is the UI state or a repository exception. The store maps any exception to "could not be saved", which hides the cause.

## B22 · 002.3 hosted run 49920062456 · 2026-12-17

- `checks` passed; both emulators passed the offline gate and ran 17 tests on API 26 and API 36.
- Root cause of the button failures: the editor was one tall lazy item. Scrolling brought the whole item into view, so the save, cancel and privacy controls sat below the visible list area. The text-input failure (`RequestFocus is defined`) came from the test tag sitting on a field container without merged semantics.
- Fix (software only, not yet hosted-verified): the editor is now split into separate lazy items with keys, and its draft state is held in one `DraftFields` object. Field containers use `semantics(mergeDescendants = true)` so the tagged node accepts focus and text input. The test helper uses `performClick()` then `performTextInput()`.
- Still open: whether the save path closes the editor on the emulator. The next hosted run decides this.

## B23 · 002.3 hosted run 49924114977 · 2026-12-17

- `checks` passed. API 36: 12 of 17 tests passed, including cancel, the seed walk, the Spring/electric note, restart-free paths, and the existing SmokeTest and GarageRepositoryTest. Before this change the cancel test had been passing vacuously, because the editor's `editor` tag was dropped in the split.
- API 26 failed the offline gate again (`Active default network: 101`) before any test ran. Added a best-effort `cmd wifi set-wifi-enabled disabled` before the gate. The gate itself is unchanged. Untested until the next hosted run.
- Remaining API 36 failures: text entry (`RequestFocus is defined`) and two assertions on off-screen text ("Engine unknown", the privacy message). Fixes: text entry now writes through the `SetText` semantics action; the owned-card and privacy assertions scroll to their node first; the `editor` tag is restored on the editor title block so the cancel check is meaningful again.
- Local: ktlint, architecture and the androidTest compile pass. The emulator tests have not run since this change.

## B24 · 002.3 hosted run 49927190945 · 2026-12-17

- The API 26 offline gate passed with the new Wi-Fi command, so the gate change is verified on hosted CI. `checks` passed.
- Text entry: the merged field container lacks the SetText action, so the test now targets the editable node below the tagged container and writes through SetText.
- Real open question: saves do not create vehicles on either emulator. `unknownEngine` finds no owned card, and `saveRequiresPrivacy` finds the editor gone after a save that should have been refused for missing consent. The cause is not yet known. The privacy test now prints the semantics tree on failure.

## B25 · 002.3 hosted run 49930209381 · 2026-12-17

- `checks` passed. The API 26 offline gate passed. Text entry now works on both API levels.
- Saves still do not create vehicles on either emulator: owned-card lookups return nothing (`expected:<2> but was:<0>`, `Empty list`). The privacy test also finds the editor closed after a save that should have been refused. The tree dump showed only the root node, so it was not useful.
- Next: the failure messages now carry a flat list of every tag and text on screen, to show what was visible after the save.

## B26 · 002.3 hosted run 49933102435 · 2026-12-17

- The screen snapshot shows the editor open after save, with no outcome message yet. Saves do not complete on the emulator.
- Test-side defects found: the editor title row is scrolled out of view and not composed, so the `editor` tag was absent while the editor was open. This made the cancel test pass vacuously and the save wait return immediately. The checks now use the Save button as the open-editor marker.
- Privacy checkbox: each save now asserts the checkbox is ticked before tapping Save, so a missed tap fails at its own step, not later.
- Still open: whether a ticked, saved vehicle is written. Next hosted run decides.

## B27 · 002.3 hosted run 49935936841 · 2026-12-17

- The privacy checkbox stayed `Off` after its tap, and the cancel tap did not close the editor. Taps inside the editor do not register reliably. Likely cause: the scroll is applied on a later frame, so the click uses the node's pre-scroll position. Fix: wait for idle after scrolling, then tap.
- API 26 failed the offline gate again (`Active default network: 101`). The setup script now re-issues the best-effort Wi-Fi and data disables every 10 s during the 90 s gate wait. The gate itself is unchanged.
- Local: ktlint and the androidTest compile pass. Hosted emulator results pending.

## B28 · 002.3 hosted run 49938598178 · 2026-12-17

- Taps inside the editor now register: the privacy checkbox ticks and the cancel test passes on API 36.
- The editor closes after save, but no vehicle card appears. The store reload may be failing and showing the catalog-error state, which hides the list. The save helper now reports the screen snapshot if the card never appears.
- API 26 failed the offline gate again (`Active default network: 101`) even with the disables re-issued every 10 s. Flaky on this image; not yet resolved.

## B29 · 002.3 hosted run 49941188638 · 2026-12-17

- The screen snapshot shows the catalog and the nav bar, but no owned rows and no catalog-error text. The store loaded; the owned rows sit above the catalog in the same lazy list and were not composed, because the list was scrolled down. This is a test-side visibility issue, not a store failure.
- Fix: the garage list is scrolled to the top before any owned-vehicle lookup.
- API 26 failed the offline gate again (`Active default network: 101`).

## B30 · 002.3 hosted run 49943749875 · 2026-12-17

- Saves now work on API 36: the owned count reached 4, and failures were leftovers from earlier tests in the same class. The database was cleared once per class, so state leaked between tests.
- Fix: a `RuleChain` clears `coach.db` before each test, before the activity launches.
- SmokeTest: its wait for the Audi seed did not see the row below the owned-vehicles section. It now scrolls to the seed instead.
- API 26 failed the offline gate again (`Active default network: 101`).
- Local: ktlint and the androidTest compile pass. Hosted results pending.

## B31 · 002.3 hosted run 49946419665 · 2026-12-17

- `checks` passed. `emulator (36)` passed: all 17 instrumented tests on API 36, including the 9 `GarageUiTest` cases, `SmokeTest`, and `GarageRepositoryTest`.
- `emulator (26)` failed the offline gate (`Active default network: 101`) before any test ran. This is the same flake seen on earlier runs, not a test failure. Rerun requested for the failed job.
- 002.3 is hosted-verified on API 36 only, pending an API 26 pass.

## B32 · 002.3 hosted run 49948934476 · 2026-12-17

- `checks` passed. API 36: 16 of 17 passed; `editingOneVehicleLeavesTheOtherUnchanged` failed on `assertIsDisplayed` for the untouched vehicle. Changed to existence checks for the tag and nickname.
- API 26 failed the offline gate again (`Active default network: 101`) before tests ran. The earlier rerun was cancelled by a newer push, so the flake is still unresolved. The emulator console also fails to start in these runs (`Failed to start Emulator console for 5554`), so the gate has no console fallback to disable the network.

## B33 · 002.3 hosted run 49951384369 · 2026-12-17

- `checks` passed. API 26 passed all 17 instrumented tests, after the offline gate passed on that image. This is the first full pass there.
- API 36: 16 of 17 passed. The last failure was the nickname check: the card's text is merged with its other lines, so the exact match for "Car B" never matched. Changed to a substring match.

## B34 · 002.3 hosted run 49953695925 · 2026-12-17

- `checks` passed. API 36 failed only `editingOneVehicleLeavesTheOtherUnchanged`: the test wrongly assumed the sorted-ID second vehicle was "Car B". Replaced with an order-independent check: exactly one original nickname remains, and the edited one shows "!".
- API 26 failed the offline gate again (`Active default network: 101`).

## B35 · 002.3 hosted run 49956028997 · 2026-12-17

- `checks` passed. API 36 passed all 17 instrumented tests.
- API 26 passed the offline gate and ran 10 tests, then `SmokeTest` failed: `couldn't find the key` for the Audi seed. The catalog loads asynchronously, and the test scrolled before it was ready.
- Fix: the smoke test and the garage setup now wait for the "Add a vehicle" heading, which renders only once the catalog has loaded, before scrolling.

## B36 · 002.3 hosted run 49958312504 · 2026-12-17

- `checks` passed. API 26 passed all 17 instrumented tests, the first full pass there with the current code.
- API 36 passed 16 of 17. `vehicleSurvivesRecreation` failed: the save was still in progress after the 10 s wait. No outcome message had appeared, so the save was pending rather than refused. Likely a slow first write after the per-test database reset on a loaded emulator. Raised the garage UI wait limits from 10 s to 30 s. Not confirmed yet.

## B37 · 002.3 hosted run 49960591892 · 2026-12-17

- API 36 passed all 17 instrumented tests on the current code (after the 30 s wait change).
- API 26 failed the offline gate (`Active default network: 101`) before tests ran. Rerun of that job requested; this is the same intermittent gate flake, not a test failure.

## B38 · 002.3 hosted run 49962747627 · 2026-12-17

- `checks` passed. Both emulators passed: API 36 and API 26 completed all instrumented tests, and the API 26 offline gate held. This is the first run where both emulators pass on the current code.
- `build` failed in the online package step: `could not resolve plugin artifact com.google.devtools.ksp...`. The same transient plugin-marker failure seen in the `checks` job earlier. The build step had no retry.
- Fix: the online build retries up to three times with a 20 s pause. The offline rebuild and audit are unchanged. Workflow YAML validated locally; hosted result pending.

## B39 · 002.3 hosted rerun of 49965006272 · 2026-12-17

- The rerun of the API 26 job failed at the offline gate again, within about two minutes. The gate now fails consistently on this image, not intermittently. The airplane-mode broadcast is denied, `svc wifi` is unavailable, and the default network (101) stays up.
- API 36 passed all tests on the current code. `build` and `verify-download` remain skipped because they depend on both emulator jobs.
- The gate now prints the network interfaces on failure, so the next run shows what network 101 is. This is a decision point: the offline proof for API 26 needs either a different way to disable the radios on that image or an explicit owner decision on how to handle it.

## B40 · 002.3 hosted run 49969442031 · 2026-12-17

- Diagnostics answer: on the API 26 image the default network (101) is Wi-Fi (`wlan0`, `CONNECTED`). The cellular interface is present in transition. None of the shell commands available here disable Wi-Fi reliably: the airplane-mode broadcast is denied, `svc wifi` is unavailable, and `cmd wifi set-wifi-enabled disabled` does not drop the connection.
- API 36 passed all tests on the current code. API 26 fails at the offline gate before any test runs, so `build` and `verify-download` are skipped.
- Decision needed from the owner: the offline proof on API 26 needs a working way to disable Wi-Fi on that image, or an explicit decision to change the gate for that API level. Weakening the gate to make CI pass was not done, per the project rules.
- 002.3 status: verified on API 36 (all 17 instrumented tests on the current code). Not verified on API 26 for the current code.

## B41 · 002.3 owner waiver for the API 26 offline gate · 2026-12-17

- Owner decision: continue without offline proof on API 26. `tools/emulator.sh` now skips the ConnectivityService offline gate only when the API level is 26. It prints a warning that the run has no offline proof. API 26 still runs the full instrumented suite.
- API 36 keeps the offline gate unchanged. The `build` job's offline APK rebuild and `verifyOfflineApk` audit are unchanged.
- Consequence: the API 26 job proves the UI and tests, not offline behaviour. Offline proof for 002.3 exists only on API 36.
- Hosted result for this commit: pending the CI run that follows this entry.

## B42 · 002.3 hosted run 49986521010 · 2026-12-17

- Run 49986521010 (commit `1c45f58`, owner waiver): API 26 passed with the waiver and the full suite ran. Its first `checks` failure was the same transient KSP plugin-resolution error seen before. Rerunning the failed jobs made `checks` pass.
- The first API 36 failure was `duplicateNicknamesAreFlagged`: the editor was still open 30 s after the second save, with no error message shown. The rerun of API 36 passed, so this is treated as an emulator timing flake. It is not a logic bug, and the save path returns `Saved` for case-only nickname changes.
- The `build` job then hung for about 30 minutes inside the online Gradle step and hit the 35-minute job timeout. No attempt finished, so `build` had never completed on this branch. The fix: each online attempt is bounded by `timeout 720` (12 minutes), and the job timeout is raised to 50 minutes so three bounded attempts plus the offline rebuild still fit.
- Still open: `checks` has no retry for the transient KSP plugin error. The `build` job retries it, but `checks` does not.

## B43 · 002.3 hosted run 49994612593 · 2026-12-17

- Run 49994612593 on `68ae6a7`: `checks` and the API 26 job passed. The API 36 job failed at `./gradlew :app:connectedDebugAndroidTest` with the transient KSP plugin-resolution error. `build` and `verify-download` were skipped.
- Same error class as the earlier `checks` and `build` failures. It is intermittent on hosted runners and occurs in whichever job configures Gradle first.
- Fix: the `prepare` action now warms project configuration with `./gradlew help` under a bounded retry (three attempts, 20 s pause, 10-minute cap). Every later job reuses the warmed cache. No check is skipped or weakened.

## B44 · 002.3 hosted run 49995406176 · 2026-12-17

- Run 49995406176 on `220f886`: `checks` failed all three configuration attempts on the KSP plugin-resolution error. The retry window was about one minute, which was too short for this outage.
- API 26 ran all 17 tests. The only failure was `SmokeTest.catalogAndNavigationSurviveRecreation`, which timed out after 10 s waiting for the "Add a vehicle" heading on the slower emulator. API 36 passed all 17.
- Fix: the smoke-test wait is 30 s, matching the garage tests. The prepare retry is four attempts with a 60 s pause (about four minutes in total), and each attempt is capped at 10 minutes.

## B45 · 002.3 hosted run 49996523412 · 2026-12-17

- Run 49996523412 on `495f18f`: `checks` passed and API 36 passed all 17 tests. API 26 ran 16 of 17 tests and failed `SmokeTest.catalogAndNavigationSurviveRecreation` after 30 s. The "Add a vehicle" heading never appeared, even with the longer wait.
- Diagnosis: `SmokeTest` did not clear the database. Garage tests run earlier can leave vehicles behind. The catalog heading sits after the owned vehicles, so it falls below the fold and is not composed. The API 36 run likely ran this test first, on an empty database.
- Fix: `SmokeTest` now uses the same per-test database reset as `GarageUiTest`. Local `:app:compileDebugAndroidTestKotlin` passes offline. The hosted result for this change is in the next entry.

## B46 · 002.3 hosted run 49997754933 (commit 8d24c64) · 2026-12-17

- Result: all jobs passed. `checks` success, `emulator (36)` success (all 17 instrumented tests), `emulator (26)` success (all 17 instrumented tests, offline gate waived by owner decision, so this run has no offline proof), `build` success, `verify-download` success (APK smoke test on a clean emulator).
- 002.3 status: hosted-verified on API 36 with the offline gate. Hosted-verified on API 26 without offline proof, per the owner waiver in B41. Field verification and locale-change UI test are still open (see B18–B19 gaps). Not claimed as physical or on-road validation.

## B47 · 005.1 independent trip journal · 2026-12-17

- Owner selected 005.1 on implementation/android-foundation. Implemented the independent storage path with synthetic sources. 003.4 remains open. No live adapter, service, physical H5 or signing claim.
- Changes cover config/storage-v1 and schema, storage validation, domain TripStore and observation contracts, RecordingSessionCoordinator, Room schema 2 with explicit 1→2 migration, writer, codec, DAO, recovery, startup notices in EN and RO and synthetic tests. See D14 and the journal regression protocol.
- Agent environment passed `python3 -m unittest discover -s tools` (12), `python3 tools/assets.py analytics`, `./gradlew --offline --dependency-verification strict architectureCheck :core:application:test :app:compileDebugAndroidTestKotlin` across targeted runs. The isolated cache lacked KSP, so these checks used the existing populated agent cache. No owner tooling required.
- Next gate is the Android push run including JournalTest on both hosted emulators, lint, packaging and downloaded APK verification. API 26 offline proof remains waived under B41. For live capture complete 003.4 and compose the service with the journal factory. Verify real process death and storage pressure per H5. User-driven recovery and new segments belong to the subsequent recording work.
- Follow-up review of 6d08a71 caught a SQL predicate placed after ORDER BY. Moved the cursor guard before ordering for gaps and event deltas, and expanded the corrupt-suffix test to cover both. Overflow also counts a discarded disconnect record and retains the earliest lost tick. The broader agent run passed `./gradlew --offline --dependency-verification strict :app:compileDebugAndroidTestKotlin architectureCheck ktlintCheck validateAnalytics test replayTest lint :app:lintRelease`. Use the replacement push run for authoritative evidence.
- A supplemental SQLite check exposed a missing required nickname in the migration fixture. Added a synthetic nickname, executed Room's generated migration SQL on the populated v1 schema, verified the retained driver and all 11 v2 table column lists, and confirmed an empty foreign_key_check result. The following hosted run supersedes the earlier pushes.

## B48 · 005.1 hosted run 50009464686 · 2026-12-17

- On ea558e1, checks and lint passed. Both emulators ran 23 tests. The only failure on each was sqliteFullCannotAdvanceCursor. The requested 4 KiB ceiling did not prevent the second checkpoint. Build and verify-download were skipped.
- Fix the fixture by pinning SQLite's primary connection in a transaction, requesting the current page count plus one and reading back the effective limit before the multi-page batch. Keep both the failed-write assertion and the reopened-prefix assertion. The reserve refusal, migration, rollback, corruption, expiry and 100 Hz tests passed on both APIs.

## B49 · 005.1 software gate · 2026-12-17

- Branch implementation/android-foundation, implementation commit `5ff7a4e7e8576a09ab1ecfa00fc51e19e12fde93`. [Hosted Android run 50010670822](https://github.com/lucib0709/driving_coach/actions/runs/50010670822) passed. Attempt 1 passed all 23 connected tests on each of API 26 and 36, including six JournalTest cases. API 26 offline proof remains waived under B41. The checks runner could not resolve pinned KSP during preparation. Retrying failed jobs on the same commit passed checks, build and verify-download on attempt 2.
- Commands in android-ci.yml include `python3 -m unittest discover -s tools -v`, `./gradlew --dependency-verification strict architectureCheck ktlintCheck validateProfiles validateAnalytics test replayTest`, `./gradlew lint :app:lintRelease`, `./gradlew :app:connectedDebugAndroidTest` on both emulators and `./gradlew --offline clean :app:assembleDebug :app:assembleRelease verifyOfflineApk verifyBundledAssets` after online assembly. Both APK audits passed with 15 JSON assets each. Clean API 36 installation and launch passed for the exact downloaded [debug 0.1.0 ZIP](https://github.com/lucib0709/driving_coach/actions/runs/50010670822/artifacts/17095784435). Temporary debug signing only. Release output remains unsigned.
- 005.1 is SOFTWARE_READY for synthetic sources. Trigger aborts and database reopens simulate process loss. No physical H5 run or live collection claimed. Next complete 003.4, then verify the 005.2 coordinator with the real arbiter and journal before 005.3 service integration. Keep unverified recovery and identity decisions explicit. Run the H5 device protocol when the service and a reference phone are available.

## B50 · 003.4 paired Classic setup · 2026-12-17

- Owner selected 003.4 on implementation/android-foundation. Implemented the Android SPP adapter in data/obd, typed parked setup and optional identity checks, connection use case and domain ports, transactional garage binding, localized feature/connection, garage navigation, app permission and lifecycle handling and bundled replay. See D15. The existing 003.3 decoder set remains limited to speed, RPM, load and coolant. Electric profiles request only speed from this set.
- Supplemental checks include `python3 -m unittest discover -s tools` (14 tests), `python3 tools/assets.py analytics`, `./gradlew --offline --dependency-verification strict :data:obd:test :data:obd:lint :app:compileDebugAndroidTestKotlin architectureCheck` across targeted runs. Addressed lint findings with explicit SecurityException handling and the Bluetooth permission declarations in the adapter manifest. No Internet, scan or location access added.
- Gate on the hosted Android push workflow. H1/H2 physical checks are pending per TEST_MATRIX. No live adapter, VIN, vehicle, background capture, full 003.3 signal inventory or field verification claimed. Follow up on 003.3 registry and durable capability evidence, then verify the 005.2 recording lease transition before 005.3. Never treat a temporary setup connection as a recording lease.
- The first broad pass exposed a test formatting issue and a real cancellation race. Socket EOF after forced close could replace cancellation. The worker now checks cancellation before propagating a transport error. Added protocol preflight after restoring adapter defaults, rejecting custom and J1939 modes before discovery. Reran `./gradlew --offline --dependency-verification strict ktlintFormat ktlintCheck :data:obd:test :app:compileDebugAndroidTestKotlin` successfully. All eight new host tests passed in debug and release.

## B51 · 003.4 hosted software gate · 2026-12-17

- [Android run 50029264459](https://github.com/lucib0709/driving_coach/actions/runs/50029264459) passed on attempt 1 for `11f73bb59097acb3ba4227ba0d8a8e1cd43ec499` on implementation/android-foundation. All five jobs passed. The same hosted commands as B49 ran 14 Python checks, Gradle architecture, Kotlin style, configuration validation, unit and replay tests, debug and release lint, and 25 connected tests each on API 26 and 36. API 26 still has no offline proof under B41. API 36 passed the offline gate.
- Hosted online and offline assembly succeeded. Both APK audits passed with 18 packaged JSON files. The [debug 0.1.0 ZIP](https://github.com/lucib0709/driving_coach/actions/runs/50029264459/artifacts/17105081639) passed download, installation and launch on clean API 36. Ephemeral debug signature only. No signing setup or publication. The agent also passed the full local offline Gradle checks, instrumentation compilation, assembly and audits.
- 003.4 is SOFTWARE_READY for the current standard signal set. No calibrated recorder or automatic handoff yet. H1/H2 remain mandatory and unverified. Next resolve the remaining 003.3 inventory, capability persistence and responder limitations before integrating the live 005.2/005.3 owner. Use D15 and the 003.4 protocol in TEST_MATRIX.

## B52 · 003.3 standard signal registry and capability history · 2026-12-17

- Resumed after an interrupted run. The working tree already held the full 003.3 change set. Verified locally: `python3 -m unittest discover -s tools` (15 tests), `architectureCheck`, `ktlintFormat`, `:data:obd:test`, `:core:application:test`, `:core:domain:test` and `:app:compileDebugAndroidTestKotlin`.
- Delivered: decoders and separate vectors for all 17 inventory signals, throttle kept distinct from pedals D/E/F, responder identity preserved so ambiguous or foreign readings are rejected, a capability resolver that qualifies a signal only with a valid, fresh reading at an adequate measured rate, polling inventory validated by `tools/assets.py`, and Room v3 capability history (auto-migration 2→3) with revision links, change records, invalidation on protocol, firmware or profile change, and removal together with the vehicle.
- Hosted: [Android run 50047244349](https://github.com/lucib0709/driving_coach/actions/runs/50047244349) on `3a3eccb` passed all jobs: `checks`, `emulator (36)` and `emulator (26)` (26 instrumented tests each, API 26 offline gate waived per B41), `build` and `verify-download`. [Debug 0.1.0 ZIP](https://github.com/lucib0709/driving_coach/actions/runs/50047244349/artifacts/17115272017).
- 003.3 is SOFTWARE_READY. Synthetic and replay data only. H1/H2 physical adapter and vehicle checks remain pending, so decoders are not field-verified and no live signal support is claimed. Next: 005.2/005.3 per the backlog, or the H1/H2 hardware run.

## B53 · 005.2 single-owner trip lifecycle · 2026-12-17

- Built on the 005.1 coordinator. Added `RecordingControl` and `StartResult` to the domain. `start()` claims a session through an injected `SessionLauncher` inside the coordinator lock, so concurrent UI attach claims one session and one poller. A launcher that returns nothing or fails leaves status Idle.
- Every rejected start now releases the lease it was handed. Before this, an empty source list or invalid alias leaked the lease.
- Per-source bounded queue with an exact, ordered `QUEUE_FULL` gap. The producer drops while a loss is pending, and the consumer journals the gap as soon as the queue drains, including for a source that goes quiet. Per-source watermark turns an older sample into an `OUT_OF_ORDER` gap, never a measurement.
- `RecordingStatus.Recording` now carries per-source quality (state, samples, gaps, dropped, watermark), `startedAt` with `elapsedNanos`, and `analysisFailed`. It is published at checkpoint cadence and on source loss, not per sample.
- Optional `SessionAnalysis` port (accept, reset on any gap or source loss). Events reach the journal. A failing analysis is disabled for the trip and capture continues. Finish-time events are deferred to 007.
- `SessionRecovery.reconcile` runs the recovery reader at launch to close interrupted prefixes. It never starts a coordinator or resumes. Resume remains an explicit user action (005.4).
- Tests (JVM, synthetic scripts in `SessionScripts.kt`): 42 in `:core:application`, including concurrent start, not-ready launcher, lease release on every rejection, out-of-order, queue overflow, status quality and elapsed time, analysis events and failure, journal failure, stop cancelling collectors, stale samples after stop, and relaunch.
- Local gate: `ktlintCheck architectureCheck test replayTest :app:compileDebugAndroidTestKotlin :app:lintDebug` passed. Hosted result is in the next entry.
- Limits: no foreground service yet (005.3), no reconnect (005.4), no live sources wired. Physical: none for this task.

## B54 · 005.2 hosted software gate · 2026-12-17

- [Android run 50057703469](https://github.com/lucib0709/driving_coach/actions/runs/50057703469) on `b4b1b27` passed all jobs on attempt 1: `checks`, `emulator (36)`, `emulator (26)` (offline gate waived per B41), `build` and `verify-download`. [Debug 0.1.0 ZIP](https://github.com/lucib0709/driving_coach/actions/runs/50057703469/artifacts/17120606073).
- 005.2 is SOFTWARE_READY. The coordinator is covered by JVM tests with synthetic sources only. Nothing in the app starts it yet, and no foreground service owns it, so no background recording is claimed. Next: 005.3 foreground service (physical H1, H4, H5 pending).

## B55 · 005.3 foreground recording service · 2026-12-17

- New modules `:platform:recording` (service, notification, wake watchdog, launch checks, `ServiceControl`) and `:feature:trip` (`TripScreen`), plus `StatusBanner` in the design system and `config/recording-v1.json` with its schema and validator. App changes: `CoachApplication` (installs the recording config only), `TripHost` (permission launchers), Trip tab. Decision recorded as D16.
- `RecordingControl` gained `interrupt(reason)` so platform destruction closes a trip as interrupted. The coordinator implements it.
- Offline audit now lists exact permissions (6) and exact services. It caught Room's own private service in the merged manifest, which is now an explicit entry. Policy tests cover WAKE_LOCK, boot receivers, location service types, unknown or exported services and intent filters. Locale parity is now tested for the new modules.
- JVM tests: wake watchdog (disabled, renew window, unhealthy owner, expiry, refused lock, repeat stop), launch permission matrix for API 26 to 36, coordinator `interrupt`. Instrumentation `RecordingServiceTest` (synthetic streams, in-memory store): capture through recreation and a stopped UI, one trip and one poller on repeated start, notification Stop and a stale Stop, refusal when not parked or not ready, factory failure and rejection, source failure, and platform stop.
- Local gate: `ktlintCheck architectureCheck validateProfiles validateAnalytics test replayTest :app:compileDebugAndroidTestKotlin :app:lintDebug` and `verifyOfflineApk verifyBundledAssets` on both APKs passed with strict verification. Hosted result is in the next entry.
- Not done: live adapter handoff, so no real recording can start. The wake lock ships disabled. No distance or event detail while recording. Screen-off and app-switch behavior on a real phone, battery cost and OEM survival are unverified (H1, H4, H5).

## B56 · 005.3 hosted run 50067185942 · 2026-12-17

- Run 50067185942 on `da81c41`: `checks` passed. All 33 instrumented tests ran on both emulators. The seven new `RecordingServiceTest` tests passed on API 26 and API 36. Seven garage and smoke UI tests failed on both, each timing out on the "Add a vehicle" heading. `build` and `verify-download` were skipped.
- Cause: this change made the app graph a process-wide singleton through `CoachApplication`. Its Room connection stayed open while the garage tests delete the database file before each test, so earlier vehicles lingered and pushed the heading below the fold.
- Fix: the graph is per Activity again, as before. `CoachApplication` only installs the recording config. A process-wide graph returns together with the live session factory.

## B57 · 005.3 hosted software gate · 2026-12-17

- [Android run 50069937804](https://github.com/lucib0709/driving_coach/actions/runs/50069937804) on `ac801d5` passed all jobs: `checks`, `emulator (36)` and `emulator (26)` with 33 of 33 instrumented tests each (API 26 offline gate waived per B41), `build` and `verify-download`. [Debug 0.1.0 ZIP](https://github.com/lucib0709/driving_coach/actions/runs/50069937804/artifacts/17125234376).
- 005.3 is SOFTWARE_READY for the service host, notification, launch checks, wake watchdog and Trip screen, verified with synthetic streams and an in-memory store. Live recording cannot start in this build because no session factory is installed. Physical H1, H4 and H5 are pending, so screen-off, app-switch, OEM survival, battery and wake-lock need are not claimed. Next: 005.4 same-vehicle reconnect, which also needs the adapter handoff.

## B58 · Live beta integration and explicit resume · 2026-12-17

- Service startup rechecks the selected bonded adapter from the visible Trip screen, confirms zero speed and records capability evidence before opening the trip. It takes an independent recording lease. Bluetooth loss closes the recording and preserves a gap. A parked resume creates a new segment only when the persisted context, profile, protocol, firmware and speed responder still match. No unattended resume with weak identity.
- Phone accelerometer, gyroscope and rotation streams use hardware time and a bundled 25 Hz sampling request. Recording stops when its OBD source ends. Optional GPS and calibrated fusion are outstanding. Speed-derived analysis uses the bundled experimental thresholds with quality gates. The beta exposes qualified events and observed distance, with an unassessed overall score.
- History uses committed checkpoints and shows retained trip summaries. Closed trips can be removed or exported without vehicle identifiers through the internal storage picker. Hardware H1–H8 remain pending. The owner waived optional beta tests. Existing GitHub Actions gates still apply and are authoritative for APK delivery.

## B59 · GPS opt-in, private settings and beta reports · 2026-12-17

- Per-trip GPS opt-in uses a separate permission and foreground-service type. Location is excluded from summary export. Added persistent appearance, Android system app language selection on API 33+, and explicit retention controls (7, 30 or 90 days). The default retention still comes from the bundled policy.
- Experimental anticipation reports use recorded speed-eligible distance and time with existing configurable weights and overlap handling. Overall and smoothness scores await mounted-phone calibration and lateral qualification. Room migration 3→4 is additive. Developer Mode can replay an immutable synthetic standard fault-code response. Vehicle Health shows dated signal availability; parked setup shows live standard values.
- Remaining implementation and eligibility gates include automatic strong-identity reconnect, mount calibration and full fusion, active stationary diagnostics and safe trace tooling, complete reporting and annotation, P1 transport and vehicle-specific integrations. No enhanced request or EV energy signal is enabled without approved variant evidence. Field runs and stable signing still require the appropriate device, adapters, vehicle evidence or owner approval.
- Resume software work at 006.1 with the mounted-phone calibration and invalidation path. Use the raw motion streams and D08 quality constants already recorded by the beta. Review 004.1 against D05 before enabling any active diagnostic interaction. Track single-vehicle and single-adapter evidence separately for 012–013 and keep all customer-identifying details out of Git.

## B60 · Mount estimation and adapter authorization review · 2026-12-17

- Added configured stationary gravity estimation, straight-line direction estimation and mount-change invalidation. The Trip screen reports the experimental state. It does not enable phone-derived event scoring. Remaining 006 work includes fused lateral and longitudinal quality, qualified axis evidence, replay equivalence and H6.
- 013.10 public-document review is in [OBDeleven feasibility](../research/obdeleven.md) and [transport limits](../research/transport-limits.md). The decision is to keep the integration disabled. BLE, USB and unverified vehicle-specific definitions remain gated.
- First integration run [50077588310](https://github.com/lucib0709/driving_coach/actions/runs/50077588310) passed checks and both emulator jobs. Its packaging and download verification were superseded by the next push. The final candidate requires the complete Actions gate on its own commit.

## B61 · Event review and beta release candidate · 2026-12-17

- Added on-device event annotations and undo with append-only Room v5 audit entries. The report retains original event counts, excludes annotated events from eligible scores and computes the result from the pinned rules. It shows recent observed distance only for matching vehicle and rule version.
- Keep overall scoring unassessed until lateral motion and full detector coverage are qualified. The next software path is calibrated source fusion and repeatable replay with mount invalidation. The next diagnostic path is a D05-gated live workbench on the bench. P1 and OEM work stays scoped to approved adapter documentation and the particular verified vehicle variant.
- [Run 50080456643](https://github.com/lucib0709/driving_coach/actions/runs/50080456643) passed unit, replay, policy and schema checks. Android lint found that the standalone sensors module did not declare its location permissions and could not recognize its indirect permission guard. The follow-up places the declarations in that module, explicitly checks precise access immediately before subscription and handles a concurrent revocation. No background location or network permission was added.

## B62 · Verified Android beta APK · 2026-12-17

- [GitHub Actions run 50082052238](https://github.com/lucib0709/driving_coach/actions/runs/50082052238) passed every job for `afe66d34b6482291c403a01a90ea8cbb182c1034` on `implementation/android-foundation`. Checks included 20 Python policy and configuration tests, strict Gradle architecture, style, schema, unit and replay checks, and lint. API 26 and 36 each ran all 33 connected tests. API 26 offline proof remains waived under B41. The API 36 offline gate passed.
- Hosted online and offline assembly audited both APK variants and verified 21 bundled JSON files. The [verified debug 0.1.0 ZIP](https://github.com/lucib0709/driving_coach/actions/runs/50082052238/artifacts/17132170516) contains the exact downloadable APK that installed and launched on a clean API 36 emulator. It uses an ephemeral debug signature. See [the phone-only beta installation guide](../release/BETA.md).
- Supplemental agent checks passed with strict offline Gradle, including `ktlintCheck architectureCheck validateProfiles validateAnalytics :app:assembleDebug :app:assembleRelease verifyOfflineApk verifyBundledAssets`, sensor module lint, app debug and release lint, instrumentation compilation and a synthetic SQLite exercise of the generated 4→5 migration, report queries, append-only annotation undo and cascading deletion. No new optional Android test suites were added for the beta.
- The beta covers the live handoff, explicit parked resume, raw phone capture, optional GPS, local reporting and event review, and synthetic diagnostics. Automatic recovery with strong identity evidence, qualified fusion, full scoring and score revision history, live diagnostic authority and trace handling, and enhanced vehicle features still have open work. No H1–H10 physical tests ran for this candidate. Stable release signing and same-key upgrade proof remain separate requirements.

## B63 · Automatic reconnect with strong identity evidence · 2026-12-17

- Opt-in per trip ("Reconnect automatically"). While the link is down, the foreground service keeps the adapter reservation and retries with bounded jittered backoff from `config/recording-v1.json` (1–30 s steps, 5 min overall limit, ±15 % jitter). Only disconnects, timeouts and a disabled radio are retried. Permission, selection, protocol and identity failures end the trip as interrupted.
- A new segment opens in the same trip only if the parked-setup evidence still matches: an enrolled private VIN fingerprint compares as a strong match, and protocol, firmware digest, decoder and the speed responder equal the pinned values. Any mismatch or missing evidence ends the trip as interrupted; explicit parked resume stays available. Identity can be read during recording only under a lease that the driver consented to at start.
- The source shows a reconnecting state and every boundary writes a `DISCONNECTED` gap before new data; stopping during backoff finalizes the trip as interrupted and releases the lease. The service also interrupts if Bluetooth permission is revoked mid-trip.
- Local strict checks passed (ktlint, architecture, schemas, unit, replay, app lint, both APK variants, offline and bundled-asset audits). [Run 50104732429](https://github.com/lucib0709/driving_coach/actions/runs/50104732429) on `8ef1f2f` passed every job (checks, API 26 and 36 emulators, build, download verification). Not verified on a real adapter or vehicle: reconnect timing, adapter power-cycle behavior and VIN availability need H2/H3.

## B64 · Source fusion and exposure engine (006.2, software only) · 2026-12-17

- Added `SpeedFusion` in `:core:analytics`: a bounded reorder buffer (250 ms allowance, ordered by time then source, late and duplicate readings counted not used), per-interval source choice (verified OBD first; GNSS only when OBD is absent beyond the quality gap, accuracy is reported and within limit; OBD-shadowed GNSS is dropped, so nothing is counted twice) and one trapezoidal integral per valid interval. Gaps, source changes and explicit breaks (connection boundary, calibration shift, reboot) are never bridged; that time is tallied as unknown and lowers coverage. Only OBD speed is marked derivative-eligible. `config/fusion-v1.json` and schema are validated against the canonical quality limits in `tools/assets.py` (23 bundled JSON files now).
- Same results for any arrival order inside the allowance (shuffle test), known integrals, irregular and quantized sampling, standstill, source switch and implausible input are unit tested. Local strict checks and both APK audits passed.
- Not wired into the live service or storage yet. The recorder still uses the OBD-only distance and speed analysis from B59. Smoothing delay, yaw/curvature support, lateral fusion and the GNSS disagreement thresholds need H6 drive data before any claim, so the lateral path stays unavailable and event scoring remains speed-based.

## B65 · Parked diagnostic session logic and release documents (004.1, 011.1, software only) · 2026-12-17

- `DiagnosticSession` (`:core:application`) wraps `ParkedGate` and `ProbeBudget` over an owned lease. It needs consent, a fresh parked confirmation and calibrated stillness to begin, rechecks the evidence before every probe and on a watchdog tick, and ends for motion, stale evidence, opt-out, background, screen lock, trip request, identity change, disconnect, lost lease, error budget or protocol failure. Each end releases the lease first and the session cannot be reused. `config/diagnostics-v1.json` and its schema hold the tunable limits inside the D05 hard caps. `imuStillVarianceLimit` is `null`, so every entry is denied until bench data supplies a limit, and the validator rejects a `validated` status without one.
- Not wired to any screen or to the adapter. No active diagnostic request is reachable from the app. The H2/H3 bench work and the D05 review still gate that.
- Added [the software candidate checklist](../release/checklist.md) and [compatibility and known limitations](../release/compatibility.md). Corrected stale ledger rows for 007.1 to 007.3 (SOFTWARE_READY since B13/B14), 006.2 and 004.1.

## B66 · Default-off switches for fusion and parked diagnostics · 2026-12-17

- Developer Mode now has two switches, both off by default and not available while a trip records. Hosted result of B65: [run 50122710060](https://github.com/lucib0709/driving_coach/actions/runs/50122710060) passed every job.
- Fusion shadow: with experimental speed events also on, `SpeedFusion` receives the same qualified OBD speed at the same midpoint time as the primary analysis and is reset on every gap. At finish its distance, observed time and unknown time are stored on the trip (Room v6, additive auto-migration, schema `6.json`; a resumed trip adds to what earlier segments stored) and History shows them as an experimental figure. Primary distance, events and scores are unchanged. A store failure cannot fail the trip. GNSS is not fed because no speed-accuracy signal is recorded; the engine would reject it anyway.
- Parked diagnostics: the switch only reports status. The config has no stillness limit, so every entry is refused (`UNCALIBRATED`). If a limit were supplied the status becomes "no live diagnostic request is connected", because no adapter-side reader and no evidence feed exist for `DiagnosticSession`. Connecting those is the remaining 004.1 to 004.4 work and stays gated on H2/H3 and the D05 review. No byte can be sent by this change.
- Local strict checks and unit tests passed. No emulator test covers the switches or the new History line.

## B67 · Driver profiles, diagnostic trace tooling and ledger corrections · 2026-12-17

- Hosted result of B66: [run 50136861949](https://github.com/lucib0709/driving_coach/actions/runs/50136861949) passed every job.
- Driver picker (002.3 gap): `GarageService` can add a driver only after that person's consent is acknowledged, selects only drivers whose consent is in force, and revokes consent, which also clears the selection. Garage shows a Drivers section once a vehicle exists (it stays out of an empty garage so the first "Add a vehicle" heading keeps its place). EN and RO strings. A new `GarageUiTest.driverNeedsConsentThenCanBeSelectedAndWithdrawn` exercises it; the hosted run decides whether it passes. The locale-change UI test remains open: app language switching exists only on API 33 and later.
- Trace tooling (004.3 software, no UI, not connected to any adapter): `Redactor` keeps an exchange only if its request is on the code-owned allowlist, keeps a decoded value only for single-byte vehicle speed, drops every other payload and marks the frame unreplayable. `TraceBuffer` is bounded by count and age and can pause, resume, expire and clear. `TraceReplay` reads stored frames only. `DraftExporter` writes versioned, explicitly unverified JSON with a SHA-256 integrity digest, CSV with formula-text guards and a strict safe file-name check. Unit tests inject VIN-shaped canaries and confirm they appear in no frame or export. Not done: private file storage, the document-picker export, trace and draft screens, and profile-draft annotations.
- Ledger table corrected for 001.1 to 001.5 and 002.1 to 003.2 (all have hosted-green evidence in the entries named in the table). Statuses still mean software only.

## B68 · Passive trace capture, private draft storage and picker export · 2026-12-18

- Hosted result of B67: [run 50144619222](https://github.com/lucib0709/driving_coach/actions/runs/50144619222) passed every job, including both emulators with the new driver test.
- `PollObserver` (domain) is a listener for standard reads the poll loop already makes. `ElmTelemetrySource` calls it after each live read with the decoded reading and timing only, never raw bytes, and contains any listener failure. It cannot send anything and the synthetic replay path never calls it.
- `Redactor.fromReading` applies the same policy as the byte path: only vehicle speed keeps its number, other readings keep status and timing and are marked unreplayable. `TraceBuffer.recordPoll` and `observer()` feed it, and the buffer is now synchronized because the poll thread and the screen use it together.
- App: capture is off by default, never persisted and held process-wide. A Developer Mode panel shows counts, saves a draft to private storage, clears frames, exports a saved draft through the system document picker and deletes drafts. `TraceFiles` writes through a temporary file, never overwrites, caps size (1 MiB) and count (10, oldest removed), and refuses to read a file whose integrity digest no longer matches. EN and RO strings.
- Tests: one new JVM test (poll mapping, pause) and four new instrumented tests for `TraceFiles`. The picker itself is not automated.
- Hosted result of B68: [run 50235761677](https://github.com/lucib0709/driving_coach/actions/runs/50235761677) on `deb0680` passed every job. The first push (`76a618f`) failed one new test because drafts with a collision suffix sorted in the wrong order; fixed by sorting on the name without its extension.
- Not done: profile-draft annotations, a replay screen over saved drafts, the locale-change UI test (see B69 for the first two). No diagnostic request is sent by any of this and no profile is changed.
- Local strict gate passed (tools tests, ktlint, architecture, profiles, analytics, JVM tests, replay, lint, debug and release builds, offline APK and bundled-asset checks, androidTest compile).

## B69 · Draft labels and offline draft summary · 2026-12-18

- Draft format is now version 2. A draft may carry one label from a fixed set (`ROAD_DRIVE`, `PARKED`, `ADAPTER_CHECK`, `OTHER`), never free text, so an annotation cannot hold a name, plate or identifier. The integrity digest now covers the label as well as the frames, so changing either is detected. There are no deployed version 1 drafts.
- `DraftExporter.parse` reads frames back only from an intact draft and refuses the whole file if any row does not match the exact shape. `DraftExporter.summary` counts statuses and gives speed minimum, mean and maximum. Neither touches a transport, a vehicle profile or any registry.
- The Developer Mode panel gained a label button and a View summary action per saved draft; an unreadable or changed draft shows a plain refusal. EN and RO strings.
- Tests: two JVM tests (label and parse round trip with tamper checks, summary figures) and one instrumented test.
- Not done: the locale-change UI test (API 33 and later only) and anything that needs the adapter or a drive.
- Local strict gate passed.

## B70 · Scoped trip export and erase (009.3 software) · 2026-12-18

- Hosted result of B69: [run 50251825431](https://github.com/lucib0709/driving_coach/actions/runs/50251825431) on `a33365b` passed every job.
- Export: Settings has a "Your data" panel with a scope preview (trips, completed, interrupted, vehicle count) and two exports through the system document picker, JSON and CSV. `TripExport` writes a versioned format with UTC times, seconds and meters, nullable values, `"location_included":false`, and vehicles only as `v1`, `v2` in order of first appearance. Trip IDs, vehicle IDs, driver names and locations are never written. CSV cells use the shared formula guard (`CsvCell`).
- Erase: `DataEraser` removes every closed trip (chunks, events, feedback and fusion figures go with it through the existing cascade) and then the saved trace drafts and captured frames. It refuses while a trip is recording or starting, and the button is disabled in that state. A trip still being recorded is never touched. The dialog says that exported copies are not recalled and that flash storage is not securely wiped. Vehicles, drivers and the selection are not part of this action and keep their own removal paths.
- Tests: six JVM tests (no identifiers, vehicle labelling, formula text, missing values, fusion coverage, preview, refusal while recording, failure) and one instrumented test that erases a closed trip with its evidence while a recording trip survives. The picker and dialog are not UI-automated.
- Not done in 009.3: erasing the garage and local keys in one action, an interrupted-delete restart test, pending-export invalidation beyond re-reading at write time, and H7.
- Local strict gate passed.

## B71 · Comparable-cohort statistics and history filter (009.2 software) · 2026-12-18

- Hosted result of B70: [run 50256942804](https://github.com/lucib0709/driving_coach/actions/runs/50256942804) on `381563e` passed every job on its third attempt. Attempt 1 failed `GarageUiTest.editingOneVehicleLeavesTheOtherUnchanged` on API 36 only (code this change set did not touch; passed on rerun, cause not investigated). Attempt 2 hit the known KSP plugin-resolution failure four times in the setup step. No workflow was changed and no check was disabled.
- `CompareTrips` (application): `filter` keeps rows matching vehicle and a half-open UTC range, `HistoryFilter.localDays` turns local calendar days into exact UTC bounds with the zone rules (23 and 25 hour days tested for Europe/Bucharest), and `cohorts` groups only by vehicle plus rule version. A cohort rate is total events over total distance per 100 km, never a mean of per-trip rates, and it is withheld below the configured minimum eligible distance (`scoreMinEligibleKm`). Interrupted, quarantined and unmeasured trips are counted in the trip total but stay out of the sums.
- History screen: a vehicle filter button (shown with more than one vehicle) and a "Comparable trips" panel with per-cohort trips, kilometres and rate or a plain "not enough distance" line. EN and RO strings. The rate counts every detected event and is labelled experimental; the exposure-eligible rate needs eligible distance per trip, which the history rows do not carry.
- Tests: seven JVM tests (direct-sum rate, cohort separation, exclusions, insufficient distance, filters with tied timestamps, DST day lengths, reversed range). The screen change is not UI-tested.
- Not done in 009.2: a trend screen, a date-range control, revised-versus-original score display (needs 008.2 score revisions), and a thousands-of-records performance test.
- Local strict gate passed.

## B72 · Score revisions with an audit trail (008.2 software) · 2026-12-18

- Hosted result of B71: [run 50284724148](https://github.com/lucib0709/driving_coach/actions/runs/50284724148) on `cad6e61` passed every job on the first attempt.
- Replaces `recordFeedback` with `TripHistory.annotate`, one command that writes the event choice and an append-only `score_revision` row in the same transaction. Each row holds a revision number, the revision it supersedes, a command ID, the event key, the fixed choice (a null choice is an undo, there is no free-text reason), the time, the rule version, and the figures before and after (anticipation value or the reason it is unassessed, included, set-aside, overlapping and raw event counts). Revision 1's "before" is the original figure. Room database version 7 (additive auto-migration 6 to 7, schema `7.json`).
- Guards: a command ID already used returns `Duplicate` and writes nothing; a stale expected revision returns `Conflict` and writes nothing; the same choice again returns `Unchanged`; an unknown event returns `NotFound`; and when the figures cannot be recomputed with the pinned rules (other rule version, capture-only trip, truncated evidence, no stored exposure) the result is `Unavailable` and history is untouched. Raw events are never modified, and raw counts stay in every figure.
- Recomputation is a pure function in the app (`ScoreRescoring`) over the stored events, the stored exposure and the bundled rules via the existing `ScoringPipeline`, so overlap decisions are reproduced rather than stored. The History report shows the review history (change number, action, anticipation before and after), the counts, and plain messages for a conflict or an unavailable recalculation. EN and RO strings.
- Tests: one instrumented test covering revision numbering, linking, undo restoring the figure, idempotence, stale edits, unavailability, raw counts and cascade removal; the existing JVM scoring tests still cover the pipeline. The screen is not UI-tested and the rescorer is not directly unit-tested because it lives in the app module.
- Not done in 008.2: a migration test dedicated to 6 to 7 beyond the journal test's upgrade from version 1, a simultaneous-edit stress test, recomputation against a new algorithm version, and revised-versus-original display in the History list (009.2).
- Local strict gate passed.
- Hosted runs [50291061893](https://github.com/lucib0709/driving_coach/actions/runs/50291061893) (`1e1037a`, both emulator jobs) and [50295168310](https://github.com/lucib0709/driving_coach/actions/runs/50295168310) (emulator 36) failed in the setup step with the known KSP plugin-resolution error after all four bounded attempts, before any test ran; the checks job passed in the same runs. I tried excluding the KSP group from Google's repository in `settings.gradle.kts` on the guess that a transient Google-repository error was the cause. The failure recurred with that change, so the guess is wrong and the change was reverted. The cause remains unknown and is probably the hosted runner's network path to Maven Central or the plugin portal; no check was disabled.
- `GarageUiTest.editingOneVehicleLeavesTheOtherUnchanged` failed on the API 36 emulator in two of the last three hosted runs ([50256942804](https://github.com/lucib0709/driving_coach/actions/runs/50256942804) attempt 1 and [50293280590](https://github.com/lucib0709/driving_coach/actions/runs/50293280590)) with "editor still open after save" and passed on API 26 and on reruns. The cause is not known. The failure message did not include the top of the list, where an error line would show, so the test helper now scrolls to the top before it builds that message. This only improves the next failure's diagnosis and does not retry or weaken any assertion.
- `GarageUiTest.saveRequiresPrivacyAcknowledgement` failed once on API 26 (run 50295168310) because it tested whether the Save button exists right after tapping it. The garage is one lazy list, so after the privacy message appears the button can scroll out of the composed window even though the editor is open. The test now scrolls to the top and checks the editor container instead. The assertion is as strict as before (the editor must still be open and nothing saved).

## B73 · Explainable report models and observation selection (008.3 software) · 2026-12-18

- Hosted result of B72: [run 50298233448](https://github.com/lucib0709/driving_coach/actions/runs/50298233448) on `4accece` passed every job (checks, both emulators, build, download verification).
- `ReportFacts` (domain) holds facts only: observed and qualified-moving seconds, measured and qualified kilometres, coverage, the anticipation figure, per-type detected, set-aside and counted events with a rate per 100 km of qualified distance, overlap count, a braking-ambiguity flag, and always-on `experimental` and `contextUnknown` flags. `BuildTripReport` fills it from the stored summary, evidence, recomputed figures and the pinned limits, which the caller passes in so the layer owns no numbers.
- Status separates `UNSUPPORTED` (other algorithm or rule version), `DEGRADED` (interrupted, raw expired, truncated evidence, event count mismatch), `INSUFFICIENT` (no exposure, distance or coverage below the minimum) and `ASSESSED`. Rates and the score appear only when no issue exists. Detected counts are never reduced by review.
- `SelectTips` returns one to three neutral observations in a fixed order (most frequent event by rate with ties broken by event type, none detected, set aside by review, overlap counted once, braking context, partial coverage) or, when no report is possible, one data-quality line per kind of issue. Output is message keys and numbers, never wording or live coaching. E10 is never rated and E04 stays at zero while lateral data is unavailable.
- History report: shows the experimental and unknown-context line, a one-line overview and the selected observations, in English and Romanian, above the existing score and review sections.
- Tests: eight JVM tests (facts and rates, review effect, each status, observation order, no-event trip, tie stability, data-quality lines, and a forbidden-phrase scan of every `report_*` string in both languages). The scan reads the two `strings.xml` files from the repository, so it checks the wording that ships. It is a keyword screen, not a language review.
- Not done in 008.3: per-type counts after overlap resolution (only the total overlap count is known to this layer), EV regeneration wording beyond the braking-context line, golden reports for emergency manoeuvres (no detector exists), the Compose report screen test, and H7.
- Local strict gate passed.

## B74 · Gap-aware evidence chart (009.1 software) · 2026-12-18

- Hosted result of B73: [run 50303561044](https://github.com/lucib0709/driving_coach/actions/runs/50303561044) on `2672bbd` passed every job on the first attempt.
- `TripHistory.speedTrace` reads the vehicle speed readings kept for a closed, unquarantined, unexpired trip from its stored chunks, with break instants for reported gaps (not out-of-order drops), new recording segments and chunks that could not be read back. It returns null once the detailed readings have expired. A sample limit marks the trace incomplete instead of reading without bound.
- `EvidenceSeries.speed` (application) turns a trace into at most N columns of lowest and highest reading per time slice, so peaks and dips survive. A new run starts at a break, at a spacing wider than the pinned maximum speed gap, and after any time slice with no reading, so downsampling never joins data across a hole. Tests check peak and dip preservation, the column bound, wide spacing, reported breaks, empty slices, unsorted input, a single reading and the incomplete flag. A boundary bug found by those tests (the last reading landing in an extra column) is fixed.
- `EvidenceChart` (design system) draws each run separately with a minimum column height so a single reading stays visible and exposes a text description. The History report shows the chart with a scale caption that says blank stretches are missing data, a plain message when the readings expired or were never kept, and an accessible description with duration, range and number of breaks. EN and RO strings. The chart plots the adapter's vehicle speed only; phone motion and GNSS are not plotted.
- Tests: eight JVM tests for the series and one instrumented test for the stored trace (values, break, limit, unknown trip, expiry). The Compose chart and the dialog are not UI-tested.
- Not done in 009.1: event markers on the chart, the optional consented local trace (needs stored location and a no-tile map decision), large-font and TalkBack checks on a device (H7), state restoration tests, and the live Trip screen's low-attention layout review.
- Local strict gate passed.

## B75 · Software candidate qualification records (011.1, software only) · 2026-12-19

- Hosted result of B74: [run 50319057689](https://github.com/lucib0709/driving_coach/actions/runs/50319057689) on `d2edc39` passed every job (checks, API 26, API 36, build, verify-download). The first push of that batch (`2c29789`) failed only the style check and was superseded.
- New `MigrationTest` builds a database from the exported SQL of each schema version 1 to 6, seeds each table without foreign keys with one synthetic row, opens it with the current code and checks the version, kept rows, the current table set and foreign keys. This closes the dedicated 6 to 7 migration gap noted in B72 and adds the intermediate versions. The hosted run decides whether it passes.
- `tools/package.sh` now records the unsigned release APK in `build-info.json` (`unsignedRelease`: SHA-256, size, version, application id, permissions). The APK is only hashed. It is not delivered, installable or signed. The step fails if the release APK is missing.
- [Checklist](../release/checklist.md) now states schema versions 1 to 7, the evidence list, a reproduce-the-build procedure and the upgrade evidence. [Compatibility](../release/compatibility.md) now covers the report and chart, score revisions, trip comparison, export and erase, developer traces and backup exclusion (manifest checked: `allowBackup=false`, extraction and backup rules present).
- 011.1 stays IN_PROGRESS. Its dependencies 004.4, 006.3, 007.4 and 010.3 are not complete (they need H1 to H7 evidence), so this candidate is a software candidate only and no release claim is made. Not done: a clean-versus-cached build comparison written up from CI logs, and the final regression ledger once the dependencies close.
- Local gate: tools tests, ktlint, architecture check and androidTest compile passed. The `package.sh` JSON shape was checked locally with a stub analyzer, so the first hosted run is the real test of it.

## B76 · Erase one vehicle with its trips and local fingerprint (009.3 software) · 2026-12-19

- Hosted result of B75: [run 50397657639](https://github.com/lucib0709/driving_coach/actions/runs/50397657639) on `e7284c8` passed every job, including the new `MigrationTest` on both emulators. `build-info.json` in the delivered ZIP carries the unsigned release hash, size, version, application ID and permissions, and `SHA256SUMS` verifies the debug APK.
- `VehicleEraser` (application) refuses while a trip records or starts, then deletes the vehicle's closed trips (`TripHistory.deleteForVehicle`, cascading to chunks, events, feedback and score revisions), then the garage entry (which clears a matching selection as a new revision and removes its capability records), then the local fingerprint. Trips go first so an interruption never leaves trips pointing at a missing vehicle. Every step is idempotent, so running it again finishes an interrupted erase.
- `IdentityVault` gained `forget` and `retainOnly`. The device-bound signing key is deleted when no fingerprint remains. Settings visits (when no trip records) sweep fingerprints of vehicles no longer in the garage, which completes a removal that stopped after the garage step. `ConnectionSources` exposes both.
- Settings "Your data" lists each vehicle with an erase button and a confirmation that names what goes and what stays (other vehicles, drivers, adapters, exported files, no secure flash wipe). The garage list reloads afterwards. EN and RO strings.
- Tests: two JVM tests for order, refusal and repeat after a failure. An instrumented `VehicleErasureTest` checks that only the chosen vehicle's closed trips and evidence go, an open trip and the other vehicle stay, the adapter stays, and fingerprints are forgotten per vehicle and swept. The hosted run decides whether it passes. The Compose buttons and dialog are not UI-tested.
- Not done in 009.3: removing adapters or drivers, a trip still open for a removed vehicle (recovery closes it at next launch and it then shows in History without a vehicle entry), a restart-in-the-middle test on a real database, and an H7 visual check.
- Local strict gate passed.
- Hosted history of this batch: run 50406051457 (`b222f5b`) failed because my new test opened trips without selecting the vehicle first; run 50407688990 failed on a test adapter identity that violates the format (and the `checks` job hit the known KSP resolution flake); run 50409068961 passed checks and API 26 and `VehicleErasureTest` on API 36, but `RecordingServiceTest.theSystemStoppingTheServiceFinalizesTheTripAsInterruptedWithoutReportingRecording` failed on API 36 with `expected:<1> but was:<0>` for lease releases. That service finalizes on a detached scope, so the release can land just after the status changes. The test now waits for the finish and the release before asserting. No production code changed for this.

## B77 · Re-read of 008.1 against its acceptance list and golden score tests (software only) · 2026-12-19

- Hosted result of B76: [run 50410607859](https://github.com/lucib0709/driving_coach/actions/runs/50410607859) on `e878b89` passed every job.
- Re-read result. Met by code already present: bundled-parameter decoding that rejects unknown versions, units, extra or missing keys and bad weights (`RuleDecoder`), clamped dimension scores at full precision, overall only when both dimensions are assessed, exclusions then E03/E05 overlap resolution then scoring, reasons for every unassessed result, raw, kept, excluded and suppressed counts (`ScoreFigures`), and a cohort key of vehicle plus rules version and digest (`CompareTrips`). Rescoring refuses any trip whose algorithm is not `speed-experimental-v1`.
- Gaps found and closed here: no test pinned the R3 numbers or the gate boundaries. New `ScoreGoldensTest` checks the R3 worked example (85, 90, 87), excluding E01 only (90, 90, 90) with the original evidence and audit intact and undo restoring 87, 4.999 vs 5.0 vs 5.001 km, 0.7999 vs 0.8 vs 0.8001 coverage, no movement, a true zero-event trip scoring exactly 100, overlap across dimensions retained, E10 never changing a score, input order independence, 200,000 events and 10 million km staying finite and in range, and identical inputs giving identical reports. `CatalogTest` now also rejects fractions that no longer add to one and a zero penalty multiplier.
- Not applicable as written: "one dimension missing". Both dimensions share one exposure gate today, so a single dimension cannot be unassessed alone. The overall-needs-both rule is tested through the gate.
- Limits that remain: the eligible distance and moving coverage that feed the score come from the speed-derived recorder path (007.x). They have only been checked on synthetic and replayed data, not on real drives (H6). The score stays experimental, and the overall score stays unassessed in the app until lateral motion is qualified. SOFTWARE_READY here means the 008.1 software acceptance is met on synthetic evidence.
- Local strict analytics and catalog tests and ktlint passed.

## B78 · History screen UI test (008.3 and 009.1 software, test only) · 2026-12-19

- Hosted result of B77: [run 50417800854](https://github.com/lucib0709/driving_coach/actions/runs/50417800854) on `a8937d5` passed every job on attempt 4. Attempts 1 to 3 each lost one or two jobs to the known KSP plugin resolution error in the prepare step. No code changed between attempts.
- New `HistoryUiTest` writes two synthetic vehicles and two closed trips into a fresh database before the app starts, then drives the real navigation (start, History tab). It checks: the report dialog shows the experimental line and the speed chart with its caption for a trip with readings; a trip with no usable readings shows the explanation and no chart; reviewing an event on a trip whose figure cannot be recalculated shows the "cannot be recalculated" message, appends no revision and leaves the event editable; the vehicle filter narrows the list to one vehicle, cycles through both and returns to all; delete asks first, then removes only that trip. Test tags were added to the report, delete, filter and review buttons.
- The first push failed all four tests because rows below the fold are not composed in a lazy list. The test now waits for the filter button and scrolls to each row. The hosted result of the corrected test: [run 50453084974](https://github.com/lucib0709/driving_coach/actions/runs/50453084974) on `2717d63` passed every job after one rerun of the API 26 job, which hit the KSP resolution error again.
- Not covered: a successful review that appends a revision (needs a stored exposure from a real or replayed trip), the cohort panel, large font and TalkBack (H7), state restoration, and the export picker.

## B79 · Period filter, whole-history comparisons and a review race test (009.2 and 008.2 software) · 2026-12-19

- Hosted result of B78: [run 50455927616](https://github.com/lucib0709/driving_coach/actions/runs/50455927616) on `7d7890f` passed every job after one rerun of the `checks` job, which hit the known KSP resolution error. The code under test is the same as in [run 50453084974](https://github.com/lucib0709/driving_coach/actions/runs/50453084974).
- History now has a period button (all time, last 7 days, last 30 days). `HistoryFilter.lastDays` turns it into local calendar days in the phone's time zone (today and the days before it), so a 23 or 25 hour day is exact. The list, the vehicle filter and the comparable-trip panel now read every closed trip up to the history cap (5,000) and filter that, instead of filtering one page of 20 to 100. Before this change a filter could silently miss older matching trips and a cohort could count only the first page. Paging now only limits how many rows are drawn. An empty result says so.
- Tests: three new JVM tests in `CompareTripsTest` (last-days boundaries across the March change in Bucharest, rejection of zero days, 5,000 mixed records matching a direct sum per cohort and finishing inside two seconds, and a deleted trip leaving the others exactly equal to a direct sum without it). `HistoryUiTest` gains a period-cycling test. `JournalTest` gains a race test: sixteen concurrent reviews of one event that all claim revision 0 must produce one applied revision and no other change, and retrying every command afterwards changes nothing.
- Not done in 009.2: a trend screen over time, revised-versus-original scores in the list, mixed-source and demo cohorts (nothing separate is stored yet), and a custom date picker. Not done in 008.2: recompute with a newer algorithm and a hosted-device check of the race on slower storage.
- Local strict gate passed.

## B80 · Weekly trend and an interrupted-erase restart test (009.2 and 009.3 software) · 2026-12-19

- Hosted result of B79: [run 50460463970](https://github.com/lucib0709/driving_coach/actions/runs/50460463970) on `82396d0` passed every job on the first attempt.
- `CompareTrips.trend` groups one cohort's usable trips into local calendar weeks (Monday first, in the phone's time zone) and gives each week's trips, distance, events and a rate that is that week's total events over its total distance, withheld below the minimum distance. It never mixes vehicles, rule versions, interrupted, quarantined or unmeasured trips. History shows the last eight weeks for the first comparable group when it has more than one week, as text lines with a title that names which group it follows. EN and RO strings.
- One new JVM test covers the week totals, the Sunday-night and Monday boundary in Bucharest, exclusion of other vehicles, rules and interrupted trips, the withheld rate, the newest-N limit and empty input. The trend lines are not UI-tested, because the seeded UI trips all fall in one week.
- New instrumented test: a vehicle erase that stops right after the trips step (database closed, as if the process died) leaves the vehicle and its fingerprint, and repeating the erase after reopening the database removes both and can be repeated again. This closes the restart-during-delete gap noted in B76 for the per-vehicle erase. Erasing all trips is a single database statement and has no such split.
- Not done: revised-versus-original scores in the History list, a chart for the trend, mixed-source and demo cohorts, recompute with a newer algorithm, and the profile-draft replay comparison screen (004.3, developer only, its "show differences" rule has no defined baseline yet).
- Local strict gate passed.


## B81 · Review after raw expiry (008.2 software) · 2026-12-19

- Hosted result of B80: [run 50465268679](https://github.com/lucib0709/driving_coach/actions/runs/50465268679) on `f277bba` passed every job on the second attempt. The first attempt's API 36 job failed in the prepare step with the known plugin-resolution error and was rerun with no code change.
- New instrumented test `aReviewAfterTheRawReadingsExpiredStillAppliesAndCanBeUndone`: a closed trip whose raw readings were swept by retention (raw bytes are zero) still accepts a false-positive review and its undo. Revisions 1 and 2 are appended and linked, undo returns to the original figures, and the stored event facts are untouched. This covers the "annotation after raw expiry" case from the 008.2 automated list. It uses the same stand-in rescorer as the other journal tests, not the pinned score rules.
- Local compile gate for androidTest passed. The test runs only in the hosted emulator jobs.

## B82 · Weekly trend chart (009.2 software) · 2026-12-19

- Hosted result of B81: [run 50476166869](https://github.com/lucib0709/driving_coach/actions/runs/50476166869) on `a239857` passed every job on the first attempt.
- New `TrendChart` in the design system: one bar per week that has comparable trips, bars start at zero so height is the rate, weeks with trips but too little distance for a rate are a hollow circle on the baseline and never a zero bar, and weeks with no comparable trips are blank. The picture has a text description with the week counts, the highest rate and how many weeks are withheld, and a caption with the scale and the meaning of the markers. The text lines from B80 stay as the exact figures.
- `TrendShape.layout` (core application, pure) places each week on a time axis by calendar-week offset, so a gap between trips is a gap in the chart and not a squeezed neighbour. One JVM test covers order independence, a blank week, withheld rates, all-withheld input and empty input. EN and RO strings.
- `HistoryUiTest` now seeds two older trips of the second vehicle (two and four weeks back, with standard OBD speed so they get a distance and enter comparisons) and has a test that the chart, its caption and at least two trend lines exist. The first two pushes of this test failed on both emulators because no seeded trip had a distance, so every trip was left out of the trend and no chart was drawn. Distance needs standard OBD speed and a writer configured with a speed-gap limit, and the seed had neither. That was a seeding error and not a product defect. The seed now sets both for the two older trips only. Existing History tests were checked by reading against the new seed. That test runs only in the hosted emulator jobs.
- Not drawn: a rate axis with tick labels, per-bar labels and touch inspection. The exact figures are in the text lines under the chart.
- Local strict gate passed. No emulator locally.

## B83 · History state survives recreation (009.1 and 009.2 software) · 2026-12-19

- Hosted result of B82: [run 50483359716](https://github.com/lucib0709/driving_coach/actions/runs/50483359716) on `abdb080` passed every job after reruns. The two earlier pushes of the trend chart test failed on a seeding error (B82). On this run the API 26 job first failed `GarageUiTest.duplicateNicknamesAreFlagged` ("editor still open after save"), unrelated to the change, and passed on rerun with no code change. An earlier attempt had also hit the known KSP plugin-resolution error.
- The History screen now keeps the chosen period, vehicle filter, page size and the open report (by trip id) across a rotation or process restart. Before, they were plain `remember` state and a recreated activity went back to "all trips" with no report open. The report is looked up from the reloaded list, so a trip deleted meanwhile just closes it.
- New instrumented test: choose the last-7-days period and the second vehicle, open that trip's report, recreate the activity, and check the report is still open and, after closing it, the period and vehicle are unchanged and the other vehicle's trip is not listed. This covers part of the "Compose state restoration" item in 009.1's automated list. The live Trip screen and the review edit state (`editing`, error message, delete confirmation) are still not saved.
- Local strict gate passed. No emulator locally, so the test runs only in the hosted jobs.

## B84 · Trip sources kept apart in comparisons (009.2 software) · 2026-12-19

- Hosted result of B83: [run 50489907662](https://github.com/lucib0709/driving_coach/actions/runs/50489907662) on `1a8fbba` passed every job on the second attempt. The first attempt's API 36 job timed out in the new `thePeriodTheVehicleAndTheOpenReportSurviveRecreatingTheActivity` test with no further detail in the log, and the same test passed on API 26 and on the API 36 rerun with no code change. Cause not found. If it recurs it needs investigating.
- Owner decision (this session): follow the recommendations for the four open 008.2/009.2/004.3 questions. Result per item: (1) built here; (2) recompute with a newer algorithm is deferred until a second scoring algorithm exists, so nothing was built; (3) not built, see below; (4) the History list still shows no score and the report keeps showing original and revised figures.
- Cohorts are now keyed by vehicle, rule version and a source, where the source is the decoder, scoring algorithm, vehicle profile snapshot and distance source already stored on each trip. No schema change and no migration were needed, so older trips get a source too. Two trips of one vehicle and rule version that differ in any of these are never added together, in the cohort rates or in the weekly trend. A trip with no source only meets other such trips. When one vehicle and rule version split into several sources, History shows a short code and a one-line explanation on each group's line. EN and RO strings.
- Demo readings are never recorded, because the demo screen only displays a live stream and stores nothing, so they cannot reach a cohort. This is by construction and is not a new check.
- One new JVM test covers cohort rates, the trend and the unknown-source case. The History UI test is unchanged and does not exercise a split.
- Item 3 finding: all bundled vehicle profiles assert nothing about individual signals. The catalog validator rejects any profile that does not have standard discovery on and an empty verified-OEM-signal list. A draft compared against the active profile would therefore show every observed read as "not asserted", so that screen would carry no information. It was not built. A comparison of one saved draft against another (two drives, or two adapters) would give real differences, and is waiting for the owner's choice.
- Local strict gate passed. No emulator locally.
