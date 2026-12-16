# CI-only Android build and delivery (v0.6)

## Decision
The owner will not install Android Studio, JDK, Android SDK, Gradle or ADB locally. Hosted GitHub Actions is the authoritative build environment. A cloud coding agent may use its own environment or remote checks. Runtime APK remains completely offline. No local computer build is required, and no Play Store account is required for sideloading.

## Task 001 deliverables
- Gradle wrapper, pinned compatible SDK/JDK/AGP/Kotlin and dependencies, documented commands.
- .github/workflows/android-ci.yml on push, pull_request and workflow_dispatch; standard Linux hosted runner, least-privilege token, pinned action commits, bounded timeout, dependency caching without secrets.
- Build debug APK and run unit tests, lint, architecture checks and schema/config checks; emulator instrumentation where practical as a separate job. Upload APK only after applicable gates succeed; upload safe diagnostic reports on failure. No personal traces.
- Artifact name includes version and commit; include SHA-256 checksum and build metadata. Proposed retention 14 days. Record actual run URL and outcome. No automatic GitHub Releases publication.
- Separate trusted signing workflow/job for stable installable APKs (main or explicitly approved protected branch/manual dispatch). Never give signing secrets to fork PRs or execute untrusted PR code with them. Use environment approval as appropriate. Do not use pull_request_target to build untrusted changes.
- APK artifact normally downloaded as ZIP; include one universal APK where supported. Owner downloads in browser from Actions > successful run > Artifacts, extracts on phone, opens APK and authorizes installation from that source if prompted. Turn off unnecessary installation permission afterward.

## Signing and updates
Default debug keys on ephemeral CI runners may differ between runs. Such artifacts are suitable for initial disposable tests only, not a persistent installation. Before collecting valuable trips, use a persistent owner-controlled signing key and a stable applicationId, monotonically increasing versionCode, verified APK signature/certificate and safe Room migrations. A different signing certificate prevents in-place update under normal Android signing rules. Uninstalling deletes local app data; never recommend that as routine upgrade.
Generate a key once in an approved trusted environment; owner must retain a securely backed-up copy. Plan an explicit browser/cloud-only provisioning path before signing implementation (no exposure to public workflow output or artifacts). Store encoded keystore and passwords only in approved GitHub encrypted secrets, restrict access to trusted job, decode to temporary restricted file, clean it up and avoid logging. Do not place key, passwords or recoverable copies in Git, cache, artifact or public logs. Never rotate or regenerate a permanent key automatically. If signing secrets are unavailable, clearly label ephemeral debug artifacts and record stable signing as blocked. No signing setup without owner approval.

## Field verification
Phone-only sideloading and in-app Developer Mode, diagnostic status, local redacted exports and manual test checklist suffice for initial validation. Actual vehicle/adapter compatibility, screen-off endurance, OS battery policies and physical sensor behavior must be measured on phone and car; CI cannot establish them. User can share redacted exports with agent explicitly; never upload them to public repository by default. Local ADB is optional, not a requirement.

## Cost and security
Standard GitHub-hosted runners for public repositories are free for compute under current GitHub policy; storage, larger runners and future policy may differ. Use standard runners and bounded retention. This repository is public; do not assume artifacts are private. No APK distribution as a public release unless authorized.

References:
- https://docs.github.com/en/actions/concepts/billing-and-usage
- https://docs.github.com/en/actions/how-tos/manage-workflow-runs/download-workflow-artifacts
- https://developer.android.com/studio/publish/app-signing
