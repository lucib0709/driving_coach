# 001-project-bootstrap — Foundation

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: none

## Scope
Create reproducible native Android Gradle project, modules, Compose shell, DI choice, JVM tests, lint, architecture checks, GitHub Actions build and download instructions. Verify SDK/JDK/AGP compatibility. Pin dependencies. No runtime network permission.

## Acceptance
Debug APK builds; architecture checks reject forbidden dependencies; basic UI and JVM smoke test pass; actual commands documented.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t001-1"></a>
## 001.1 Pin the build and produce a first APK

**Depends on** - · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `.github/workflows/android-ci.yml, root settings.gradle.kts, build.gradle.kts, gradle.properties, gradle/libs.versions.toml, gradle/wrapper/*, gradlew*, gradle/verification-metadata.xml, **/gradle.lockfile, .gitignore, docs/build.md, app/build.gradle.kts, app/src/main/AndroidManifest.xml, app/MainActivity.kt`

1. Create the initial GitHub Actions workflow on a clean hosted Linux runner with pull_request, push and workflow_dispatch triggers. Provision SDK and JDK per B, D01 and D12. Bootstrap from a checksum-verified distribution, generate and verify wrapper including JAR. Restrict repositories centrally and fail project repositories.
2. Set identifiers, versions, JVM targets, Compose plugin, min/compile/target and single APK variants. Launch a localized placeholder activity, disable backups and declare no network access.
3. Resolve pins, inspect transitive dependencies/licenses, lock resolved classpaths, verify checksums independently. Ignore SDK paths, IDE state, signing, exports and build output. Document clean and cached runner builds. Upload a verified installable debug APK with checksum and commit metadata on successful trusted runs. Add J, A, I as each task creates them.

**Acceptance** A clean Actions runner can assemble and a warmed runner can rebuild offline. The owner can download an installable test APK from the run without local tools. A runner emulator opens the assembled APK. Record dependency graph, wrapper verification and debug APK path.

**Automated** `B` — Build twice including offline, inspect manifest and bad checksum rejection in a disposable copy.<br>
**Physical** none<br>
**Risk** A runner defaulting to incompatible Java, tooling drift and accidental debug permissions can invalidate the baseline.

<a id="t001-2"></a>
## 001.2 Enforce the module graph

**Depends on** 001.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `settings.gradle.kts, each module/build.gradle.kts, build-logic/{settings,build}.gradle.kts, build-logic/ArchitecturePlugin.kt, build-logic/ArchitecturePluginTest.kt, .editorconfig`

1. Register the modules and convention plugins from MASTER_PLAN. Encode allowed direct edges, production vs test classpaths and a deny-by-default external group list per layer.
2. Inspect declared and resolved dependencies across variants, detect cycles and leaking API types. Parse imports and qualified names for forbidden platform, DAO, file and transport access. Check contributed manifests and dependency versions.
3. Attach architectureCheck and pinned formatting check to check. Add Gradle TestKit builds for positive and forbidden edges and make violation messages name the path and rule.

**Acceptance** A legal graph passes and each negative fixture fails for the intended reason in CI. Zero suppressed violations.

**Automated** `B A` — Inject UI to DAO, core to Android, transitive adapter, fully qualified socket, cycle, dynamic version and leaked test replay dependency.<br>
**Physical** none<br>
**Risk** Import checks alone miss re-exports and aliasing. Restrict privileged APIs to specific adapters.

<a id="t001-3"></a>
## 001.3 Define ports and a deterministic replay harness

**Depends on** 001.2 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `D/Telemetry.kt, D/Ports.kt, D/Session.kt, U/ObserveSession.kt, T/VirtualClock.kt, T/ReplaySource.kt, T/src/main/resources/synthetic/README.md`

1. Define immutable typed IDs, units, monotonic ticks and UTC anchors, quality and sealed errors. Introduce the ports in MASTER_PLAN with minimal test implementations.
2. Inject clock, ID generator and dispatchers. Model connection and session states with bounded streams, explicit overflow gaps and structured cancellation.
3. Create a labeled synthetic timeline with scripted gaps and a virtual clock. Expose status to a sample use case and test stable ordering independent of scheduler speed.

**Acceptance** Plain JVM tests run without Android classes in core. Two runs produce identical IDs, times and missing-data states.

**Automated** `J A` — Cancel a slow subscriber, reverse adjacent timestamps, jump UTC and overflow a small queue. Verify no orphan job or zero substitution.<br>
**Physical** none<br>
**Risk** Unbounded flows and wall-clock intervals make later replay irreproducible.

<a id="t001-4"></a>
## 001.4 Build the accessible offline shell

**Depends on** 001.3 · **Complexity** M · **Reasoning** medium<br>
**Expected modules and files** `app/AppGraph.kt, app/MainActivity.kt, app/Navigation.kt, DS/{Theme,Tokens,States,PermissionExplanation,DestructiveConfirmation}.kt, app and DS res/values{,-ro}/strings.xml`

1. Wire constructor injection in the application graph and lifecycle-aware immutable screen state. Give Garage, Trip, History and Settings stable destinations and restore selection.
2. Implement system/light/dark Material 3 themes, typography, spacing, status and state components per D10. Add localized privacy entry and placeholders with accessible labels.
3. Create explicitly synthetic previews and a demo entry with separate state. Test semantic traversal, Back and recreation.

**Acceptance** Shell launches offline in English and Romanian. No sensitive or debug content on first launch and no privileged feature dependency.

**Automated** `J I A` — Compose smoke, theme changes, large text, empty/loading/error/unsupported content, string key parity and rotation.<br>
**Physical** none<br>
**Risk** A preview or sample fixture must never populate the real garage.

<a id="t001-5"></a>
## 001.5 Make clean verification mandatory in CI

**Depends on** 001.4 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `.github/workflows/android-ci.yml, build-logic/OfflineAudit.kt, docs/build.md, app/src/androidTest/SmokeTest.kt`

1. Pin reviewed action SHAs, JDK and SDK packages. Use read-only contents, clean jobs without credentials, dependency verification and timeouts.
2. Expand the 001.1 workflow per TEST_MATRIX, including manual dispatch. Split JVM, Android and emulator lanes. Inspect artifacts and merged permissions for both variants with strict exceptions per D04.
3. Prove a synthetic offline launch and add negative audit fixtures. Document runner emulator setup, browser reruns, redacted failure summaries and expansion of V/R as suites land.

**Acceptance** GitHub Actions workflows pass on the target SHA after authorized submission. Download and emulator-install the resulting artifact in a clean verification job. CI cannot ignore failing tests or changed dependency metadata.

**Automated** `B A J I Q` — Simulate forbidden transitive INTERNET, backup opt-in and exported internal service. Run emulator smoke on API 26 and 36.<br>
**Physical** none<br>
**Risk** Missing KVM or a host-only SDK can hide red jobs. Record unrun lanes explicitly.

## CI-only refinement (v0.6)
Deliver working GitHub-hosted CI for push, PR and workflow_dispatch; pin compatible toolchain and action revisions, compile/test/lint/architecture/schema checks, upload debug APK and evidence. No owner-side Android SDK installation. Design trusted-branch persistent signing workflow and owner-controlled one-time key setup; do not commit keys or expose them to PRs. Verify actual CI run if authorized to push and inspect runs. Initial ephemeral debug APK is allowed only as clearly labeled first-install/test artifact.
