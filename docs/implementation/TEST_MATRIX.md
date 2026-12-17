# Verification and APK runbook

All commands below are **future GitHub Actions runner commands**. No Gradle tasks, workflows, tests or APK exist yet. The owner does not install development tools. See [D01 and D12](DECISIONS.md) for pins, distribution and signing controls. Every task's Automated codes expand here. Execute the named negative and positive cases in that task as well. A field code is an additional obligation. Record PASS, FAIL, BLOCKED or NOT RUN per environment and evidence ID. A skip, missing suite, empty task or unbooted emulator is never a pass.

## Browser-only path for the owner

1. After implementation and authorized submission, open the repository's **Actions → Android → Run workflow**, select the reviewed branch and run. Alternatively open an existing successful trusted push run. Match the commit and check the summary for all required jobs, version, application ID, signer type, APK SHA-256, artifact name and expiry. Never install a fork/PR binary as a trusted build.
2. On the phone, signed into GitHub in the browser, open that run's **Artifacts** and download `driving-coach-debug-<sha>-<run-id>-<attempt>` or the approved `driving-coach-release-<versionCode>-<sha>-<run-id>-<attempt>`. Use the Files app to extract the archive and open its single APK. Only allow installation from the chosen source if trusted, then restore the setting. The verified APK hash is distinct from the artifact archive digest.
3. For stable upgrades use the protected **Sign APK** dispatch for reviewed main, with the controls in L. Install over the matching signed package. On certificate conflict stop and preserve data. Never assume disposable debug keys support upgrades. Keep an authorized private copy before temporary artifacts expire. A new run needs new evidence for its bytes.
4. Switch off data and Wi-Fi, enable Bluetooth, launch the installed app and follow H. Internet is needed for GitHub access only. No account, external service, emulator, PC connection or developer options are required by the app. No auto-publication to a release channel.

## Actions job contract

- 001.1 creates `.github/workflows/android-ci.yml` with name Android. Use `pull_request` for untrusted checks, `push` for reviewed main and `workflow_dispatch` for reruns and full matrix. Never use pull_request_target to run PR code. Manual workflows must first be present on the default branch. Submission and remote execution require appropriate authorization. Use a pull request or push event during initial bootstrap when authorized.
- Run on GitHub-hosted `ubuntu-24.04` with pinned reviewed full action SHAs, `contents: read`, no persisted checkout credentials, no signing environment and no untrusted cache writes to trusted jobs. Set finite timeouts, cancel superseded PR runs and preserve independent test results without continue-on-error. Use clean caches at milestones. Record runner image, exact source SHA, run URL, attempt, JDK/SDK revisions, lock digest and asset versions. Do not upload workspaces, credentials, raw logs, screen captures, private databases or field records.
- Build the workflow in order. **bootstrap/build** B from 001.1 → **boundaries** A from 001.2 and **unit** J from 001.3 → **emulator** install smoke from 001.1 and I instrumentation from 001.4 and **audit** Q by 001.5. Attach V in 002.1 and R with first scripted replay, expanding as features land. Use clean jobs checking out the same SHA. Each required job fails on absent expected tests or metadata drift. L unsigned starts by 011.1.
- Use API 26 and 36 emulator smoke for every PR and trusted build. From 001.1 run `adb install "$APK"` then `adb shell am start -W -n ro.drivingcoach.debug/ro.drivingcoach.MainActivity` and verify the resumed activity. For untrusted PRs assemble and smoke-test inside the same disposable job. Run the full API matrix on milestone dispatch and before signing. Require all applicable jobs green for the same SHA. Verify exact APK bytes on a fresh emulator by downloading the build job's named, hashed output. Do not substitute a rebuilt APK. Separate instrumentation against the same revision from install smoke on the delivered bytes.
- Restrict inter-job artifacts to safe files with explicit paths, distinct names, short retention and missing-file errors. Stage trusted binaries as `candidate-<sha>-<run-id>-<attempt>`, never install an incomplete run. Final trusted artifact job after all gates copies only one verified APK, `SHA256SUMS` and sanitized `build-info.json` to the owner-facing name above. Use 7-day retention within repository limits. Run summary links the artifact, digest, commit and results. No install artifact on untrusted PRs. Verify failure branches with intentionally failing fixtures.

### B · Provision and build

Provision JDK 21 with reviewed setup-java, Android command-line tools from the hosted image or verified official archive, configure ANDROID_HOME and PATH, ensure licenses accepted under the authorized build environment. Capture `sdkmanager --list_installed`. Pin or verify recorded package revisions and review drift. Provision only on the runner.

```bash
set -euo pipefail
java -version
sdkmanager "platform-tools" "platforms;android-36" "build-tools;35.0.0"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/build-tools/35.0.0:$PATH"
sdkmanager --list_installed
```

For the initial wrapper only, download Gradle 8.11.1 bin ZIP on the runner from services.gradle.org, verify SHA-256 against D01 before extracting, run the verified binary's `gradle wrapper --gradle-version 8.11.1 --distribution-type bin --gradle-distribution-sha256-sum f397b287023acdba1e9f6fc5ea72d22dd63669d59ed4a289a29b1a76eee151c6` in a minimal temporary project. Verify wrapper JAR against official checksums. Copy wrapper files into the project. During controlled dependency onboarding generate locks and verification metadata for all used configurations, including build logic, tests and release. Inspect new hashes against independent publisher evidence. Have the implementing agent retrieve only reviewed wrapper and metadata outputs via Actions and include them in version control when authorized. No automated workflow write access. Repeat on a clean runner with committed inputs before accepting bootstrap. Subsequent runs validate wrapper first and never regenerate trust metadata automatically.

```bash
./gradlew --version
./gradlew --no-daemon --dependency-verification strict clean :app:assembleDebug
./gradlew --offline --dependency-verification strict clean :app:assembleDebug
./gradlew :app:dependencies --configuration debugRuntimeClasspath
apksigner verify --verbose --print-certs app/build/outputs/apk/debug/app-debug.apk
sha256sum app/build/outputs/apk/debug/app-debug.apk
```

### A · Enforce architecture and style

`./gradlew -p build-logic test` and `./gradlew architectureCheck ktlintCheck lint`. Create the named aggregate tasks in 001.2. Include plugin TestKit positive and forbidden builds, resolved edge and import checks, cycle detection, dynamic dependency rejection and lint across Android modules. Validate action syntax with a pinned runner linter before relying on remote triggers. Prove a failing check prevents artifact promotion.

### V · Validate assets

`./gradlew validateProfiles validateAnalytics verifyBundledAssets`. 002.1 registers these including schema checks for future config. Verify Draft 2020-12 locally resolved schemas, closed properties, valid units, references, powertrains, revision changes, rule invariants, no unsafe overrides, unique IDs and deterministic source-to-APK content hashes. Exercise corrupted files on disposable copies. Verify all nine initial selections, unverified variants and fallback. Require reviewed manifest adjustments for additions.

### J · Unit and integration

`./gradlew test testDebugUnitTest` after the respective JVM and Android modules exist. For targeted rerun use e.g. `./gradlew :core:analytics:test --tests '*Score*'`. Test pure logic with virtual clocks, injected IDs and seeded randomized inputs. Exercise mapping, cancellation, bounded memory, ordering, timeout, errors, cleanup and repeated start/stop. Check behavioral outputs. Track counts per suite, require nonempty expected results. No reliance on a network service or physical Bluetooth for these tests.

### R · Replay suite

`./gradlew replayTest` aggregates consumer test suites created with the first T harness. Synthetic labeled inputs contain format and config versions, monotonic ticks, expected quality, responder aliases and exact outputs. No personal traces. Compare one-shot, chunked, interleaved, accelerated and crash/recovered runs. Require no negative distance, duplicate IDs, swallowed cancellation, events spanning invalid gaps, scores outside [0,100] or unauthorized bytes. Reproduce policy and production decoders on fake streams. Include unsupported bitmap, multi-ECU, echo, corrupt frame, negative reply, slow ELM, loss, reordered timestamps, missing permissions, reconnect and swapped-car scripts.

| Vector | Input | Oracle |
|---|---|---|
| R1 | Calibrated 25 Hz, 40 km/h onset, −3.5 m/s² for 0.8 s vs 0.2 s | One E01 vs none. Test −3 threshold, 10 km/h onset, 0.5 s, high at −4.5, release −2 and merge/rearm edges |
| R1 | +2.5 m/s² ≥0.7 s with peak ≥10 km/h. Absolute lateral 3 m/s² ≥0.7 s at ≥15 km/h both directions | One E02 and E04 respectively on qualified input. No E04 without curvature. Release values 1.5 and 2, valid merge ≤0.5 s, rearm after 1 s. Use exact timestamps for fractional boundaries |
| R1 | Steady speed, ordinary stop, hill, pothole, tight curve, phone moved, GPS loss, speed quantization, latency, vibration, regen and stop-start | Retain only supported motion evidence. No pedal inference. IMU below 20 Hz or gap >250 ms invalid. Speed derivative below 2 Hz or gap >1 s invalid. Check equality and speed-only fallback |
| R2 | +2 m/s² for 1.2 s and 8 km/h gain, transition within 3 s, −2.5 m/s² for 1 s and loss ≥5 km/h | Exactly one E03. Repeat at 5 s inclusive and beyond 5 s none. Check each JSON duration, delta and intensity just inside/outside |
| R2 | Six alternating 8 km/h swings in 60 s vs five, expired or discontinuous swings. Three E01 in 300 s | One E05 only for complete cycles. One E10 at cluster threshold, no extra penalty. Test expiry, duplicates and gaps |
| R3 | 10 eligible km, full coverage, E01, E02, E04 once each, one E03 overlapping one E05 | Smoothness 85, anticipation 90, overall 87. Excluding E01 only gives 90/90/90. Original evidence and audit remain |
| R3 | 4.999 vs 5 km, 79.99% vs 80%, no movement, one dimension missing, true zero events with sufficient evidence | Below either minimum unassessed. Overall absent if one dimension unassessed. Eligible zero events score 100. Overlap across dimensions retained |
| R4 | Spring first with no legacy/BMS support. Later verified synthetic +12 kW for 10 min, then −6 kW verified recovery for 5 min over 10 valid km with documented step boundaries | MVP unknown battery metrics and no ICE features. S6 gross 2 kWh, recovered 0.5, net 1.5 and 15 kWh/100 km. Reverse sign convention, split charging and invalid windows, no friction inference |

### I · Hosted emulator instrumentation

Use an isolated matrix job per API 26, 28, 30, 31, 33, 34, 35 and 36. Verify KVM access and image availability. Use the matching SDK system image, e.g. `system-images;android-36;google_apis;x86_64`. Record exact image revision and boot timeout. If an image is unavailable choose a documented equivalent at that API or mark the cell blocked. Never replace a failed row with a different API silently.

```bash
sdkmanager "emulator" "$IMAGE"
avdmanager create avd --force --name coach --package "$IMAGE" --device pixel </dev/null
emulator -avd coach -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect &
timeout 180 adb wait-for-device
timeout 240 bash -c 'until adb shell getprop sys.boot_completed | grep -q 1; do sleep 2; done'
adb shell svc wifi disable
adb shell svc data disable
./gradlew connectedDebugAndroidTest
```

Check boot and network state explicitly, shut down disposable emulator on exit. Test Room schema upgrades from each supported version, crash/rollback, SAF redaction and deletion, Compose semantics, EN/RO, permissions and lifecycle with injected ports. Exercise visible start, notification denial and stop, background-start denial, destroyed Activity, storage failure, permission revocation and stale checkpoint. Use separate disposable runs for process termination, `adb shell am force-stop ro.drivingcoach.debug` and on 33+ `adb shell cmd activity stop-app ro.drivingcoach.debug`. Assert no resurrection, gap on explicit resume and no stale recording. Never expose a production crash trigger.

### Q · Offline and public-data audit

Create `./gradlew verifyOfflineApk` in 001.5. Run on both merged manifests and final packaged APKs via `apkanalyzer manifest print "$APK"`, `apkanalyzer manifest permissions "$APK"` and `unzip -Z1 "$APK"`. Fail unexpected permissions including INTERNET or network libraries, missing backup exclusions, exported internal components, remote endpoints, sensitive fixtures, keys or missing assets. Inspect dependency reports and verify runtime behavior with external connectivity disabled, checking per-app network counters for zero traffic when available. Run a second synthetic test with connectivity available and inspect app UID traffic, distinguishing OS traffic. Exercise restore and transfer exclusions with disposable synthetic data. Scan staged outputs and test logs for canaries before upload. Never publish real field evidence.

### L · Release and signing in Actions

011.1 runs `./gradlew clean :app:assembleRelease :app:lintRelease` with strict verification, Q on unsigned APK and clean debug install. No release secret required. From 011.2 create `.github/workflows/sign-apk.yml` named Sign APK. Allow only manual dispatch for authorized reviewed main SHA. Require approved increasing versionCode, known application ID and expected signer fingerprint. Reject arbitrary refs, externally supplied artifact URLs or PR artifacts.

1. Re-run the full unprivileged matrix on the exact commit. Build one universal unsigned APK at `app/build/outputs/apk/release/app-release-unsigned.apk`. Compute SHA-256, retain digest as job output, transfer only that binary within the same run. No splits, bundle or runtime downloads.
2. A fresh protected environment job verifies expected branch, SHA, job success, digest, package, version and Q. Use reviewed pinned actions and official tools only. No project checkout, repo scripts, Gradle, external caches or PR input in the signing job. Inject a pre-authorized small encoded keystore and passwords only into the signing step, protected by environment reviewers and branch restrictions. Disable shell tracing. Keep all key material in restricted temporary files and remove on exit including failure. Never print secrets or use literal passwords on command lines.
3. Runner commands below assume `UNSIGNED` and `SIGNED` are fixed runner-owned paths, signing inputs supplied by that environment. Validate certificate digest against independently approved fingerprint and fail on mismatch. Follow [apksigner ordering](https://developer.android.com/tools/apksigner).

```bash
set -euo pipefail
set +x
umask 077
private_dir="$(mktemp -d)"
trap 'rm -f "$private_dir/key.jks" "$private_dir/aligned.apk"; rmdir "$private_dir"' EXIT
printf '%s' "$KEYSTORE_B64" | base64 --decode > "$private_dir/key.jks"
zipalign -f -P 16 4 "$UNSIGNED" "$private_dir/aligned.apk"
apksigner sign --ks "$private_dir/key.jks" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass env:KS_PASS --key-pass env:KEY_PASS --v4-signing-enabled false \
  --out "$SIGNED" "$private_dir/aligned.apk"
zipalign -c -P 16 4 "$SIGNED"
apksigner verify --verbose --print-certs "$SIGNED"
sha256sum "$SIGNED"
```

4. A separate clean, secret-free emulator job verifies digest and signer again, runs Q, `adb install "$SIGNED"` then `adb shell am start -W -n ro.drivingcoach/.MainActivity` and an offline smoke using UI automation. Validate update in a fresh emulator with the previous approved same-key APK, synthetic history and `adb install -r "$SIGNED"`. For first release produce a lower-version signed rehearsal from a reviewed baseline in the same protected process. Test invalid certificate and downgrade on disposable installs. Verify data survives. No destructive downgrade fallback.
5. On success promote the exact tested bytes to the named artifact with checksums and safe summary. Record workflow URL, build ID, expiry, SHA, version, install proof and pending physical rows. Missing key, review or permission blocks production signing only. Debug delivery and unsigned qualification remain independent. Publication requires separate explicit authorization.
## Physical field protocol

Use the downloaded APK and ordinary phone controls only. Never require adb on the owner's device. Record the private template below per run. Start with synthetic replay and stationary bench. Use a secured phone, informed driver, legally permitted normal operation and an observer for notes. Park before setup, troubleshooting, stop or review. Never induce danger, provoke ABS/ESC, simulate faults on public roads or ask the driver to interact while moving. Perform interruptions on a bench or safely parked. No interactive Developer Mode while driving. Record unavailable cells as pending.

Reference rows cover physical API 26–27, 28–30, 31–33, 34+ and target API 36, prioritizing current phones. Record exact OS and OEM battery policy. Include a restrictive OEM device where available. Run H1/H4/H5 per phone and supported adapter, H2 per vehicle/adapter/variant, H3 per applicable diagnostic combination, H6 per motion setup, H7/H8 per supported release device. No blanket claims across untested combinations.

| ID | Procedure | Required observation |
|---|---|---|
| H1 | Fresh phone install. Pair through Android settings. Try disabled radio, grant, deny, revoke and restore Nearby Devices where applicable. Deny location, then test approximate, precise and disabled provider. Deny notifications on 33+, then grant. Visit Home and return | Clear recovery, no illicit prompts or start. OBD still possible without GNSS. Actual recording indicator only with live owner, visible stop path even after denial |
| H2 | Park, select each profile below, confirm unknown fields, connect approved Classic adapter, observe protocol, support bitmaps, actual rates and missing signals for 5 min. Repeat generic. Test wrong selection via synthetic identity conflict. Read parked DTC only where authorized | Distinct responders and support states, no repeated unsupported reads, no label-based enhancement. Unsupported protocol or limited EV mode honestly reported. Store private variant evidence |
| H3 | Confirm default off and blocked active trip. Park, establish positive evidence, opt in and confirm. Inspect one supported signal, try unsupported and invalid fixtures, bounded polling, pause, replay twice, export draft, erase. Simulate motion and stale evidence using a controlled bench source | No probe when stale, moving or recording. Immediate cancellation, no unsafe frame, no raw terminal. Cap and redaction hold. Draft remains unverified. Never try a forbidden command on live hardware |
| H4 | Run matched baseline and disruption protocol below using collector metrics. Repeat against signed candidate | Same live session and durable sequence when uninterrupted. Explain every degraded interval. Measure rates and resource costs |
| H5 | During a stationary recording turn Bluetooth off for 30 s then restore. Test weak identity and mismatch on a controlled fixture. Repeat beyond timeout, revoke grants, use notification stop, Android Active apps Stop where available, Settings Force stop and reboot on separate runs. Use test device storage pressure and normal thermal constraints | Backoff and same-car verification, valid remaining data only, explicit gaps, last checkpoint survives, no restarts after stop. Return via launcher to interrupted summary. Resume explicitly or start fresh. No lock or listener after stop. Use Actions fault injection for unavailable conditions, mark untested physical cells |
| H6 | Validate gravity at rest, ordinary straight alignment on lawful drive, remount only parked, compare independent labels and report quality. Try location off and on separately. Use held-out evaluation below | Correct axes, confidence loss on shift, no cross-gap events. Low-quality detectors unassessed. No fabricated emergency cases |
| H7 | Use both languages, TalkBack, large font, dark/light and offline first run → Garage → trip → report → correction → history → health → local export and erase. Inspect CSV/JSON in local viewer, deny remote destination, reopen after retention expiry and deletion | No clipped control, color-only status, live demand, sensitive default fields or dangling history. Demo and real records isolated. No upload |
| H8 | Follow browser path on the exact candidate, open offline, verify in-app version and stored synthetic trip after same-key update. Repeat clean install on a separate disposable profile | One APK, successful offline launch, update without data loss and verified artifact identity in Actions. Keep previous private backup of approved installer only |
| H9 | Repeat impacted H1–H8 for each enabled P1 change. Compare against standard mode, run negative grants, hardware absence, traffic confounds, disabled automation and missing map rights | Independent feature flag and fallback. No new runtime network or illegal start, no regression or unlabeled estimate |
| H10 | For each proposed binding check D11 evidence and authorization first. Compare stationary measurements with independent authorized reference and documented tolerances. Only then allow separately approved passive observations in ordinary use. Test negative replies and changed firmware on a bench | Explicit review per ECU and adapter, exact semantics, rate and uncertainty, no silent promotion. Missing prerequisites mean disabled. Never attempt security escalation or forced interventions |

### H4 matched trials and metrics

1. Save build ID, session alias, battery level, temperature, OS settings, charge state, mount, selected inputs, firmware and declared target rates. Disable app network access by design. Use the same scripted stationary bench feed or labeled deterministic replay for paired runs. Repeat with actual OBD on the physical reference setup. Replay alone cannot validate a radio.
2. Run screen-on baseline for 60 min, then a separate 60 min with screen locked and off, then 30 min switching between offline navigation, music and Driving Coach. Start and stop parked. Compare notification and returned UI with durable session and source sequence counts. Do not keep the screen awake to pass.
3. Repeat timed trials with battery saver, lock/unlock, task swipe, Bluetooth interruption and permission revocation in separate controlled runs. Record exact intervention times and distinguish expected interruptions from unexplained loss. Record OEM restrictions and thermal degradation. No deliberate overheating or blanket exemption. A stopped service must never display active recording.
4. Use the on-device collector summary and private sanitized export. Report measured valid samples per elapsed second, valid/expected count by available source, p50/p95 latency, gaps and lengths, overflow, checkpoint age, process CPU time per elapsed time, battery percentage points/hour, thermal status and battery temperature when exposed, stored MB/hour and recovery duration. Record unavailable counters explicitly. Compute expected samples from predeclared schedule and matched baseline, never choose it from degraded output. Report total and eligible time separately.
5. Candidate targets ≥95% expected samples per available source, no unexplained gap >5 s, durable checkpoints ≤5 s during healthy operation. Apply stricter detector gates independently. Same-session continuity and truthful degradation are required. Investigate misses, document evidence and withhold affected sign-off pending fix or explicit target decision.

### H6 label review

Use consented, privately stored, independently labeled high-quality intervals. Record reference method and clock alignment. Freeze rules before evaluation, split development and held-out trips by session and vehicle, include ordinary negatives and confounders. Match one-to-one same-type intervals with a predeclared tolerance (proposed overlap/union ≥0.5, highest overlap first). Report TP/FP/FN, precision TP/(TP+FP), recall TP/(TP+FN), false positives per eligible hour, eligible fraction, counts by vehicle and uncertainty intervals using resampled trips. Zero denominators or insufficient labels mean inconclusive. Candidate E01–E03 targets are ≥90% precision and ≥80% recall per detector. Never manufacture maneuvers for labels. Review uncertainty and misses before any performance claim. Revalidate on rule changes.

### Private evidence template

```text
Run alias / task / H code / date / observer consent confirmed
Actions URL / source SHA / APK hash / version / profile+rule digests
Device model / OS API / OEM policy / grants / screen and power setup
Vehicle seed / confirmed generation-year-market / engine or motor / gearbox
ECU part and software variant (no serial) / adapter type and firmware / protocol
Mode (synthetic, bench, physical) / independent reference / approved reads
Steps and elapsed intervention times / expected / observed / session continuity
Source, target Hz, actual Hz, valid and expected counts, coverage, latency p50/p95
Gaps and reasons / checkpoint age / resume delay / battery / CPU / MB per h / thermal
Labels and uncertainty / privacy check / PASS, FAIL, BLOCKED or NOT RUN
Issue, affected claim, retry condition, private evidence reference and reviewer
```

Keep the filled sheet and traces private, outside Git and CI. Only sanitized aggregates, anonymous evidence IDs, limitations and verdicts belong in execution state.

### 005.1 journal regression protocol

Run the coordinator suite with `./gradlew :core:application:test`. Run `JournalTest` as part of the existing Actions API 26 and 36 connected suites. Each test opens a populated version 1 database from the frozen schema and checks migration before recording synthetic data. Abort after each checkpoint, raw, gap, event and cursor write, retry, close and reopen. Check sequence, identity, counts and missing distance. Damage a middle chunk and verify repeated recovery hides later evidence. Exercise overflow, retention, reserve refusal and a SQLite page ceiling. Replay 6,000 observations in 15 batches within 60 seconds and verify bounded bytes and the recovered count. Transaction aborts and database reopens simulate crash boundaries. Process death, storage pressure during real capture and H5 remain separate device checks.

### 003.4 paired Classic setup

Run the Android library host tests via `./gradlew :data:obd:test`. ElmTelemetrySourceTest exercises a real blocking worker with a close latch, virtual timeout and stale-socket cleanup, exclusivity, optional identifier gating, conflicting and missing identity, continuation filtering, measured rates, EV filtering and a synthetic missing sample. Android instrumentation exercises synthetic permission denial, grant and revocation against real Room selection revisions, exit from the picker without connecting, and the complete demo through Compose. These checks do not prove radio behavior.

For H1 and H2 install the verified debug APK on a test phone. Pair a known Classic ELM-compatible device in Android Settings. Park, add and select the correct garage vehicle, confirm identity and open adapter setup. Verify the denied and disabled paths, then enable Bluetooth and grant Nearby devices access if requested. Confirm that duplicate or unsupported choices cannot connect. Select the intended adapter and confirm parked status with VIN unchecked. Observe the protocol, measured rates, unavailable reasons and limited coverage for five minutes. Leave setup, rotate, press Home, revoke permission and unplug the adapter in separate trials. Require explicit selection again and no surviving setup poller. Where consent exists, separately exercise first fingerprint enrollment and matching on the same vehicle. Use a synthetic identity mismatch only. Record API level, adapter family, profile key, result, aggregate rates and failure category privately. Omit addresses, device names, identifier bytes and fingerprints.

### Live beta handoff and explicit resume

With the [beta installation guide](../release/BETA.md), park and complete standard setup on the original bonded adapter. Leave setup and use Trip. Try a start without parked confirmation, a missing adapter, and a known working adapter. Expect only the last case, with a measured zero-speed check, to open the journal. During separate parked trials stop from the notification, unplug the adapter, turn Bluetooth off, revoke its permission, and let the process be reclaimed while screen off. Confirm lifecycle termination and an interrupted journal after unexpected loss. Try explicit resume on the original vehicle and attempt a synthetic protocol, firmware or responder mismatch. Check preserved older summaries, a new interrupted interval, and no restart from a stale notification. Run H4/H6 with the exact installed APK to measure sensor rates and loss.

### Optional GPS and beta reports

Check a trip with GPS unchecked, approximate permission, precise permission with GPS disabled and precise permission with GPS enabled. The first three paths must continue OBD recording without new positions. Toggle GPS off and revoke location during separate trips. Verify that no new position is written after loss of access, and export a summary to on-device primary storage to confirm positions, VINs and adapter identifiers are omitted. Test recorded, interrupted and resumed trips separately. Check that anticipation stays unassessed on incomplete or unsupported evidence and that the app presents no overall score from speed data alone. Verify a shorter retention choice clears older raw data and leaves the date, distance and outcome in History.
