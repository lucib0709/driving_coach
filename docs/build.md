# Android test APK

## Download from a phone

Use a signed-in browser on GitHub. From **Actions → Android**, choose the successful **push** run for the reviewed branch and commit. The job summary lists the APK hash and signing type. Under **Artifacts**, download the ZIP beginning with `driving-coach-debug-`. Ignore the short-lived intermediate candidate. Extract the ZIP in Files, open `coach-debug.apk` and allow installation from that source only if trusted. Restore the installation setting afterward. No development tools, USB debugging or Play account are required. The ZIP also contains `SHA256SUMS` for the APK and `build-info.json`. The ZIP digest differs from the APK digest.

These test artifacts expire after 14 days. They are **disposable first installs** with an ephemeral debug certificate and package `ro.drivingcoach.debug`. A second runner may use another certificate. Do not collect valuable data on this installation, uninstall to fix a failed upgrade or rely on it for durable updates. This is an offline preview, with no live vehicle connection, permissions for sensors, diagnostic commands or trip recorder.

## Hosted checks

[Android CI](../.github/workflows/android-ci.yml) runs on pushes, pull requests and manual dispatch. The dispatch button becomes available once the workflow is on the default branch. Dispatch adds the full API matrix. PR binaries stay on disposable runners. Pushes and dispatches use clean download verification before publishing the owner-facing artifact. Use only a trusted SHA. Treat artifacts as public. No workflow creates a GitHub Release.

- The prepare action validates the Gradle 8.11.1 wrapper and distribution pins, provisions Java 21 and uses Android platform 36 and Build Tools 35.0.0. The catalog pins AGP, Kotlin, Compose and test dependencies. JVM bytecode targets Java 17.
- The checks job uses Python 3.12 and hash-locked build-only dependencies. It runs `python3 -m unittest discover -s tools -v` and `./gradlew --dependency-verification strict architectureCheck ktlintCheck validateProfiles validateAnalytics test replayTest` followed by `./gradlew lint :app:lintRelease`.
- The emulator jobs run `bash tools/emulator.sh 26 test` and the API 36 equivalent with networking disabled on the emulator. No owner-side emulator or SDK is needed.
- The build job runs `./gradlew clean :app:assembleDebug :app:assembleRelease` and repeats offline with `verifyOfflineApk verifyBundledAssets`. The release variant is unsigned and never offered for install. The produced debug file is `app/build/outputs/apk/debug/app-debug.apk`. Actions checks its signature and installs the exact delivered bytes on a fresh emulator.
- For release troubleshooting, match the commit and attempt to the workflow logs. Never upload user logs, databases or signing material. When changing dependencies, update the version catalog, regenerate locks and SHA-256 metadata on a controlled agent runner with `--write-locks --write-verification-metadata sha256` on the relevant build, test and lint tasks. Check the diff against upstream published checksums or independently obtained artifacts. Re-run strict checks from a fresh cache before trust. Never generate trust metadata during ordinary CI.

## Durable signing design, pending approval

The production ID is `ro.drivingcoach`. Use an increasing version code and a single owner-controlled certificate. The signing environment is deliberately unconfigured. No permanent key is generated during app builds.

1. With explicit owner approval, prepare a private, disposable cloud workspace controlled by the owner through a browser, separate from the public repo and Actions logs. Use the approved JDK key manager interactively there to create the persistent key once. Do not put credentials in the command line, terminal history or shared files. Verify and privately back up the encrypted keystore, alias and recovery credentials outside GitHub. Verify the backup and record the certificate SHA-256 independently before discarding the workspace.
2. Transfer the encoded keystore and passwords directly to encrypted environment secrets via an authorized private provisioning session, without printing them or creating artifacts. Restrict the environment to reviewed main revisions with reviewer approval. Never authorize a PR, unreviewed branch or arbitrary artifact input for signing.
3. Task 011.2 adds manual signing after the preceding gates. A separate protected job checks unsigned bytes from the same run and uses only trusted tools with short-lived restricted files. Verify the expected certificate fingerprint, manifest, version, SHA-256 and update behavior on synthetic data. Never cache or upload keys. Require separate authorization for public artifact exposure. See [the signing runbook](implementation/TEST_MATRIX.md) and [the CI decision](13-ci-only-build.md).
