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
| Database | Room schema versions 1 to 7 exported under `data/storage/schemas`, chained auto-migrations | `MigrationTest` (every version to current), `JournalTest` (v1 with a populated file), schema export |

Change any of these only with a ledger entry. A change of `versionCode` also needs a plan for upgrading from the previous debug signature, which cannot update across different keys.

## Gates (all on GitHub Actions)

1. `checks`: Python policy and asset tests, ktlint, module-graph architecture check, profile and analytics schema validation, JVM unit and replay tests, debug and release lint.
2. `emulator` on API 26 and API 36: all connected tests. API 26 carries no offline proof (owner waiver, ledger B41). API 36 must pass the offline gate.
3. `build`: clean online debug and release assembly with the offline manifest audit (6 permissions, approved services only, no boot receiver) and bundled-asset audit.
4. `verify-download`: install and launch the exact downloaded ZIP on a clean emulator.

## Evidence to record per candidate

- Commit SHA, run ID and the artifact link.
- SHA-256 of `coach-debug.apk` (`SHA256SUMS`) and of the unsigned release APK (`build-info.json`, `unsignedRelease`). The release APK is hashed as evidence only. It is not signed, not installable and not part of the delivered files.
- `versionCode`, `versionName`, permission list and service list from the audit output.
- Number of connected tests per emulator and any rerun, with the reason.
- Known limitations, copied from [compatibility.md](compatibility.md). A candidate with an unexplained failure is not qualified.

## Reproduce the build

No Android tools are needed on the owner's machine. Push the commit to the implementation branch and open the run in GitHub Actions. Every gate above runs from the committed workflow and `tools/` scripts. To repeat a gate on a workstation, use JDK 21 and the Android SDK with `./gradlew --dependency-verification strict` and the tasks the `checks` job lists. The `build` job builds twice, once online and once with `--offline`, and fails if the second build changes any tracked file. Two runs of the same commit should report the same versions, permissions and bundled assets. APK bytes are not claimed to be bit-identical, because the debug signature is temporary.

## Upgrade evidence

`MigrationTest` creates a database from the exported SQL of every earlier schema version, adds one synthetic row to each table without foreign keys, opens it with the current code and checks the version, the kept rows, the current table set and foreign keys. `JournalTest` repeats this for a populated v1 file and exercises recovery. Both use synthetic data only. Neither replaces an upgrade test between two signed releases (011.2).

## Not covered here

Physical checks H1 to H10, stable release signing (H8), device and vehicle compatibility claims and any enhanced or EV feature. See the [test matrix](../implementation/TEST_MATRIX.md).
