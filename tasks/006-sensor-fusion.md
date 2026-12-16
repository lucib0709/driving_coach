# 006-sensor-fusion — Sensor calibration and fusion

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 005

## Scope
Implement stationary gravity/vehicle axes calibration, speed smoothing, GNSS optional, timestamps, quality gates, orientation invalidation, bounded fusion and replay fixtures; Data Collector export usable.

## Acceptance
Calibrated motion and invalidation tested; no interpolation across gaps; location denial works; data collector APK and real-data collection instructions.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t006-1"></a>
## 006.1 Calibrate the vehicle frame

**Depends on** 005.6 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `K/{GravityEstimator,AxisCalibration,MountMonitor}.kt, D/Calibration.kt, U/CalibrateMount.kt, Y/CalibrationScreen.kt`

1. Provide secure-mount instructions and parked gravity/bias window. Reject handling, high variance and insufficient samples. Persist a versioned segment calibration state.
2. Align forward using ordinary straight movement and reliable speed change or GNSS course evidence without prompting while moving. Derive lateral axis and verify signs per D08.
3. Detect mount shifts, orientation jumps, impacts and poor alignment. Invalidate immediately and require parked recalibration. Allow speed-only fallback.

**Acceptance** No calibrated claim at standstill from gravity alone. Movement disables affected metrics until validated again.

**Automated** `J R I` — Synthetic rotations, reversed mount, flat phone, drift, pothole, hill, vibration, remount and insufficient straight motion.<br>
**Physical** H6<br>
**Risk** Gravity alone cannot establish yaw. Low confidence must propagate.

<a id="t006-2"></a>
## 006.2 Fuse sources and measure exposure

**Depends on** 006.1 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `K/{TimeAligner,SpeedFilter,FusionEngine,ExposureAccumulator}.kt, D/{FusedSample,Exposure}.kt, U/RecordingSessionCoordinator.kt, config/fusion-v1.json`

1. Apply D08 monotonic ordering, unit conversion, quality windows, smoothing and derivative. Select one source per interval with provenance and no double counting.
2. Compute calibrated longitudinal and lateral motion, curvature support, speed, distance, moving time, confidence and missingness. Keep low-rate speed summary-only where necessary.
3. Reset windows on gaps, source change, mount invalidation or reboot. Persist enough evidence to reproduce decisions. Version and validate new parameters through V.

**Acceptance** Replaying the same data at different delivery speeds gives identical results. Distance is nonnegative, gaps and confidence survive storage.

**Automated** `J R` — Compare known integrals, quantized speed, irregular sampling, missing yaw, GNSS disagreement, speed thresholds, latency spikes and source switch.<br>
**Physical** H6<br>
**Risk** Smoothing can shift event boundaries. Validate delay and do not bridge missing intervals.

<a id="t006-3"></a>
## 006.3 Qualify the internal Data Collector APK

**Depends on** 006.2 004.4 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `Y/CollectorSummary.kt, B/SessionMetrics.kt, U/{ExportCollectorSession,EraseCollectorSession}.kt, app/Navigation.kt, docs/data-collector.md, app/src/androidTest/CollectorFlowTest.kt`

1. Connect the entire first-run and returning path to mount, ready, capture, stop and coverage summary. Verify real Developer Mode exclusion and demo isolation.
2. Add explicit local export of redacted time series, source timing, calibration, gaps and versions using 004.3. Show on-device source counts, gaps, CPU, timing, checkpoint, battery, thermal and storage metrics for H4. Provide a parked delete action for collector data with cascade, private evidence guidance and field instructions using only the app and phone controls.
3. Generate the Data Collector APK in Actions, verify the downloaded artifact and install from the phone browser, run S2 field matrix and record separate gate states before promoting S3.

**Acceptance** An offline collector works without analytics or location, exposes measurable data quality and survives required disruptions. S2 field evidence required for promotion.

**Automated** `B A V J R I Q` — Replay full journey, export round trip, redaction scan, restart and deletion.<br>
**Physical** H1 H2 H3 H4 H5 H6 H7<br>
**Risk** Do not treat an emulator or synthetic trace as screen-off field evidence.
