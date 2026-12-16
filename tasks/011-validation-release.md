# 011-validation-release — MVP verification and APK

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 004,006,007,008,009,010

## Scope
Run all regression/build/lint/boundary checks, offline permission audit, emulator/physical test matrix, field validation per profile, benchmark energy/storage, debug and protected GitHub Actions signing instructions for local installation, release checklist.

## Acceptance
APK installs; required device/vehicle tests honestly recorded; no signing secrets in repository, outputs or untrusted jobs; software-ready vs field-verified status separate; do not publish without approval.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t011-1"></a>
## 011.1 Qualify a software candidate

**Depends on** 010.3 004.4 006.3 007.4 008.3 009.3 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `docs/release/checklist.md, docs/release/compatibility.md, .github/workflows/android-ci.yml, app/build.gradle.kts`

1. Freeze versionCode/versionName, dependency locks and bundled versions. Run all clean gates and upgrade from previous synthetic database. Inspect manifest, packaged assets, backup rules and release dependencies.
2. Install debug build on clean offline emulators and replay the whole flow. Generate one unsigned release APK on Actions and capture hashes, versions and known limitations.
3. Review CI commands, migration and offline evidence. Correct regressions at origin and rerun. Record software status separately from qualification.

**Acceptance** Reproducible build procedure, successful emulated install and complete regression ledger with no unexplained failures. No release claims.

**Automated** `B A V J R I Q L` — Clean and cached builds, strict dependency verification, debug/release variant audit, API matrix and synthetic upgrade.<br>
**Physical** none<br>
**Risk** Debug success can hide release-only manifest, shrinking or asset errors.

<a id="t011-2"></a>
## 011.2 Generate a signed APK in protected GitHub Actions

**Depends on** 011.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `.github/workflows/sign-apk.yml, docs/release/actions-signing.md, docs/release/install.md, runner temporary staging and named artifact per L`

1. Implement L and D12 on trusted manual dispatch with authorized environment signing credentials and approved application identity. Verify alignment, signer fingerprint, package, SDK and version on the signed file. Never alter it after signing.
2. Test clean sideload and upgrade using disposable synthetic data, test owner download and phone-only install, retain previous approved package privately and explain migration/rollback constraints.
3. Record hash and install outcome without paths to secrets. If signing unavailable validate debug and unsigned steps independently and leave signed gate blocked.

**Acceptance** A single signed Actions APK installs, launches offline and updates same-key data. No publishing or secret changes.

**Automated** `L Q I` — Reject wrong certificate, altered APK and lower version on disposable devices. Verify package and inspect final permissions.<br>
**Physical** H8<br>
**Risk** Changing package name or losing signing identity breaks updates. Never uninstall user data as a workaround.

<a id="t011-3"></a>
## 011.3 Validate reference devices and all vehicle candidates

**Depends on** 011.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `docs/release/field-protocol.md, docs/release/compatibility.md, private measurement sheets per TEST_MATRIX`

1. Run TEST_MATRIX H on the signed candidate and compare with S2. Use one row per device, firmware, vehicle variant and configuration. Include all eight candidates and generic fallback.
2. Collect matched on/off benchmarks, fault recovery and natural lawful traces. Evaluate held-out labels per detector, include negative and limited cases and uncertainty.
3. Classify tested scope, unresolved failures, regressions and missing cells. Reproduce fixes via synthetic fixtures, rerun affected cells on new hash.

**Acceptance** Every required row has attributable pass or evidenced limited behavior consistent with specifications. Untested rows stay pending. Quantitative misses receive explicit review.

**Automated** `B R I Q L` — Repeat the physical matrix and R goldens. Check redaction before recording aggregate findings.<br>
**Physical** H1 H2 H3 H4 H5 H6 H7 H8<br>
**Risk** Scarce reference cars, thermal variation and biased labels cannot be solved by simulated passes.

<a id="t011-4"></a>
## 011.4 Close the MVP release gate

**Depends on** 011.3 · **Complexity** S · **Reasoning** high<br>
**Expected modules and files** `docs/release/{checklist,install,compatibility,known-limitations}.md, docs/implementation/EXECUTION_STATE.md`

1. Review exact signed hash against P0 trace rows, S2 evidence, Actions run IDs and results, independent label report and device exclusions. Separate measured capability from unsupported or untested claims.
2. Repeat offline install and smoke on final bytes. Document supported scope, permissions, retention, dongle warning, update and recovery path. Record Actions run, artifact name, digest and expiration. No GitHub Release.
3. Close only with complete evidence and resolved consequential misses. Keep distribution and key changes out of scope.

**Acceptance** All P0 gates passed for declared scope and repeatable signed local install. Otherwise report software-ready, pending field or blocked precisely.

**Automated** `A V J R I Q L` — Reconcile ledger to trace table, verify unchanged artifact hash, final smoke and secret scan.<br>
**Physical** H8<br>
**Risk** Evidence from earlier binaries may be stale. Retest changes before sign-off.

## CI-only refinement (v0.6)
Build signed APK using trusted GitHub Actions workflow once owner-controlled signing secrets exist. Document browser download/unzip/install, versionCode and matching certificate checks, checksum, upgrade preserving trips, manual tests and local redacted diagnostics export. No ADB required. No publishing or key provisioning without explicit owner authorization.
