# Software candidate checklist (011.1)

This checklist qualifies a **software** candidate only. It makes no release claim. Stable signing, field validation and the MVP gate (011.2 to 011.4) are separate and still open. Record each result in [the execution ledger](../implementation/EXECUTION_STATE.md) with the Actions run ID.

## Frozen inputs

| Item | Value | Where it is enforced |
|---|---|---|
| `applicationId`, `versionCode`, `versionName` | `ro.drivingcoach` (`.debug` suffix for debug), 1, `0.1.0` | `app/build.gradle.kts` |
| SDK levels | min 26, target 36, compile 36 | `app/build.gradle.kts` |
| Toolchain | Gradle 8.11.1, AGP 8.10.1, Kotlin 2.2.21, KSP 2.2.21-2.0.4, Room 2.7.2, Compose BOM 2025.06.01, JDK 21 | `gradle/libs.versions.toml`, wrapper |
| Dependencies | Strict per-module lockfiles and `gradle/verification-metadata.xml` | `--dependency-verification strict` in every CI command |
| Bundled data | 25 JSON files under `assets/config` and `assets/vehicle-profiles`, hash-checked against the repository | `verifyBundledAssets` |
| Database | Room schema versions 1 to 5 exported under `data/storage/schemas`, additive auto-migrations | `JournalTest`, schema export |

Change any of these only with a ledger entry. A change of `versionCode` also needs a plan for upgrading from the previous debug signature, which cannot update across different keys.

## Gates (all on GitHub Actions)

1. `checks`: Python policy and asset tests, ktlint, module-graph architecture check, profile and analytics schema validation, JVM unit and replay tests, debug and release lint.
2. `emulator` on API 26 and API 36: all connected tests. API 26 carries no offline proof (owner waiver, ledger B41). API 36 must pass the offline gate.
3. `build`: clean online debug and release assembly with the offline manifest audit (6 permissions, approved services only, no boot receiver) and bundled-asset audit.
4. `verify-download`: install and launch the exact downloaded ZIP on a clean emulator.

## Evidence to record per candidate

- Commit SHA, run ID and the artifact link.
- SHA-256 of `coach-debug.apk` and the unsigned release APK.
- `versionCode`, `versionName`, permission list and service list from the audit output.
- Number of connected tests per emulator and any rerun, with the reason.
- Known limitations, copied from [compatibility.md](compatibility.md). A candidate with an unexplained failure is not qualified.

## Not covered here

Physical checks H1 to H10, stable release signing (H8), device and vehicle compatibility claims and any enhanced or EV feature. See the [test matrix](../implementation/TEST_MATRIX.md).
