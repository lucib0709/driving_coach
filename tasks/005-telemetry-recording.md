# 005-telemetry-recording — Background recorder

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 003

## Scope
Implement user-started FGS, permissions/notification, session coordinator, bounded wake strategy, sensor lifecycle, quality, reconnect same vehicle, checkpoint/recovery and raw storage.

## Acceptance
UI-independent recording, gaps on loss, no false recording state, release resources; instrumentation/replay pass; required physical screen-off and app-switch tests documented.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t005-1"></a>
## 005.1 Journal raw telemetry and recover checkpoints

**Depends on** 003.4 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `config/storage-v1.json, D/{Trip,TripRepository,Gap}.kt, S/{TripEntities,TripDao,ChunkCodec,CheckpointWriter,RecoveryReader}.kt, S/schemas/`

1. Implement MASTER_PLAN storage model and migrations. Batch sequence-ordered samples in bounded Room BLOB chunks, checksum and transactionally commit index, event delta, counters, coverage and cursor.
2. Flush at most five seconds apart under normal load and on transitions. Bound queue and disk, expose checkpoint age, explicit overflow gaps and failure status.
3. On launch verify last safe cursor, deduplicate retries, quarantine corrupt tail and expose interrupted record. Preserve revision, adapter and segment identity.

**Acceptance** A crash before or after commit yields one coherent prefix. No lost span becomes measured distance. Storage exhaustion terminates safely.

**Automated** `J I R` — Kill between transaction stages, duplicate batch, migrate populated DB, corrupt chunk, fill disk, benchmark sustained target rate.<br>
**Physical** H5<br>
**Risk** Long transactions contend with UI. Profile bounded batches and reserve room for terminal state.

<a id="t005-2"></a>
## 005.2 Coordinate single-owner trip lifecycle

**Depends on** 005.1 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `U/{RecordingSessionCoordinator,RecordingStatus,SessionRecovery}.kt, D/RecordingControl.kt, T/SessionScripts.kt`

1. Implement MASTER_PLAN transition table under the 003.1 arbiter. Atomically claim the ready session only after user start, snapshot revisions and initialize durable segment before publishing recording.
2. Collect available sources in one structured scope with bounded channels, watermarks and per-source quality. Expose read-only status, checkpoint age and elapsed time. Supply optional analysis port until 007.
3. Serialize stop, error, pause of sources and finalization. Flush once, close resources in finally and recover an interrupted prefix only on explicit action.

**Acceptance** Idempotent stop and repeated UI attach create one trip and one poller. No live owner means no recording state.

**Automated** `J R A` — Concurrent start, stale lease, cancellation, one source failure, writer failure, double stop and process relaunch.<br>
**Physical** none<br>
**Risk** A durable active flag is not proof of capture.

<a id="t005-3"></a>
## 005.3 Run capture in a foreground service

**Depends on** 005.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `config/recording-v1.json, B/{RecordingForegroundService,RecordingNotification,WakeController,ServiceControl}.kt, app/src/main/AndroidManifest.xml, Y/TripScreen.kt, DS/RecordingStatus.kt`

1. Implement D04 launch checks and immediate promotion from visible parked action. Start coordinator inside service. Bind UI to status only. Use non-sticky service, private immutable intents, stable channel and no boot receiver.
2. Show duration, distance when available, source health, battery/thermal degradation, return and stop actions. Explain denial. Hide interactive details while driving. Warn about dongle drain after stop.
3. Evaluate wake-up/batching then watchdog-bounded partial lock per D04. Handle launch denial, task swipe, service destruction and all exit paths. Reconcile interrupted records on next launch.

**Acceptance** UI recreation, Home and lock leave service in control. Failed promotion cannot report active capture. Explicit stops release every resource.

**Automated** `J I Q A` — Instrumentation with fake streams, permission matrix, stale PendingIntent, notification stop, service exception, wake expiry and missing callback.<br>
**Physical** H1 H4 H5<br>
**Risk** FGS survival varies by OS. No blanket exemptions or reliance on onDestroy.

<a id="t005-4"></a>
## 005.4 Reconnect only to the same verified vehicle

**Depends on** 005.3 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `U/{ReconnectPolicy,ResumeTrip}.kt, B/ServiceControl.kt, Y/RecoveryScreen.kt, O/ElmTelemetrySource.kt`

1. Record first lost interval per source, reset affected consumers, keep valid remaining streams while legally allowed. Back off with D07 schedule and injected jitter against the original bonded adapter only.
2. Reapply policy, compare identity, protocol and critical capabilities. Append a fresh snapshot segment on success. Block mismatches, offer parked confirmation for insufficient identity and preserve old trip if switching.
3. Handle stop during retries, revocation, timeout and ignition uncertainty. Present interrupted summary, explicit same-trip resume with gap or new trip. Never auto-resurrect.

**Acceptance** Temporary loss stays in the same trip only when identity is sufficiently verified. Forced stop cannot restart from stale callbacks.

**Automated** `J R I` — Replay radio off/on, wrong ECU, swapped dongle/car, changed firmware, weak identity, timeout, reboot clock reset and repeated resume.<br>
**Physical** H2 H4 H5<br>
**Risk** Repeated retry after user stop or unsupported FGS continuation risks privacy and energy.

<a id="t005-5"></a>
## 005.5 Acquire time-aligned phone streams

**Depends on** 005.3 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `N/{AndroidPhoneTelemetrySource,SensorClock,GnssStream}.kt, D/PhoneTelemetrySource.kt, B/RecordingForegroundService.kt, app/PermissionHost.kt`

1. Register available accelerometer, gyro and rotation vector on bounded background callbacks targeting 25–50 Hz. Collect platform GNSS position, speed, bearing and accuracy at 1 Hz only after opt-in.
2. Map elapsed timestamps to segment time, tag hardware accuracy, batching, lag, missing sensors and mock data. Track measured rate, gap and thermal counters.
3. Adapt to unavailable sensors and permission loss, stop subscriptions on every exit. Keep OBD independent of optional location.

**Acceptance** GNSS denial leaves no location rows and OBD continues. Sensor absence or throttling appears as unavailable or degraded.

**Automated** `J R I Q` — Inject duplicate and late callbacks, approximate-only permission, GPS loss, pause, revoke and service stop. Verify unregister.<br>
**Physical** H1 H4 H6<br>
**Risk** Callback arrival time can distort fusion. Platform throttling requires measured rates.

<a id="t005-6"></a>
## 005.6 Verify recorder integration and exclusion

**Depends on** 005.4 005.5 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `app/AppGraph.kt, app/src/androidTest/RecordingLifecycleTest.kt, T/RecorderReplay.kt`

1. Join reconnect, sensors and storage with service-scoped dependencies. Test a competing diagnostic lease via the common arbiter even before workbench integration.
2. Run long virtual capture and rotation/restart scenarios. Measure queues and checkpoint cadence and surface source loss through UI and notification.

**Acceptance** No duplicate listener, stream, lease or trip after repeated attach. Gap markers survive recovery and no polling after stop.

**Automated** `J R I A Q` — Simulate 90 minutes, saver throttling, full disk, backpressure, permission loss and simultaneous stop/reconnect.<br>
**Physical** H4 H5<br>
**Risk** A healthy UI can mask stalled storage. Assert persisted sequences independently.
