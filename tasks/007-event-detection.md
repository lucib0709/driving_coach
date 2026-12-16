# 007-event-detection — Detectors

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 006

## Scope
Implement E01–E05/E10 state machines with config validation, quality, hysteresis, event evidence and confounder-safe wording. Keep E06–E09 gated.

## Acceptance
Golden replay matches docs/04; deterministic results, threshold boundary/gap tests, no attribution of fault.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t007-1"></a>
## 007.1 Implement deterministic detector lifecycle

**Depends on** 006.3 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `D/{DrivingEvent,EventDetector}.kt, K/{DetectorEngine,ThresholdWindow,QualityGate}.kt, T/EventFixtures.kt`

1. Consume only validated immutable analytics-v1 settings pinned at start. Implement accept, finish and reset with monotonic intervals and per-detector eligibility.
2. Track pending, qualified, release, merge and rearm per D09. Flush qualified pending evidence on end without adding time. Invalidate partial windows on gaps.
3. Emit stable IDs, timings, peaks, speeds, sources, confidence, optional consented location, coverage and versions.

**Acceptance** No duplicate IDs or event spanning a disallowed interval. Reprocessing yields equivalent stored evidence.

**Automated** `J R V A` — Test equality and just below thresholds, merge/rearm edges, reset, invalid config, chunk boundaries and end-of-stream.<br>
**Physical** none<br>
**Risk** Sampling intervals and rounding can bias durations. Compare time without display rounding.

<a id="t007-2"></a>
## 007.2 Detect E01, E02 and E04

**Depends on** 007.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `K/{DecelerationDetector,AccelerationDetector,CorneringDetector}.kt, T/MotionGoldens.kt`

1. Apply signed longitudinal threshold, onset speed and high-intensity flag for E01. Use peak speed for E02. Apply absolute lateral acceleration, sustained speed and independent curvature evidence for E04.
2. Use release thresholds, common merge and rearm logic and quality-specific fallback. Retain signed peaks and confounder flags without attributing brake use.

**Acceptance** Matches the 25 Hz goldens and rejects impulses, orientation loss and lateral impacts without curvature. No fault classification.

**Automated** `J R V` — Matrix R1, hill, pothole, tight curve, regen, emergency annotation, mirrored turns and exactly-at-limit cases.<br>
**Physical** none<br>
**Risk** Transient bumps, grade and regenerative deceleration can resemble driver inputs.

<a id="t007-3"></a>
## 007.3 Detect E03, E05 and E10

**Depends on** 007.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `K/{SequenceDetector,OscillationDetector,ClusterDetector}.kt, T/SequenceGoldens.kt`

1. Track qualified acceleration, gain and end, transition deadline, qualifying deceleration and loss for E03. Emit once per completed pair.
2. Implement E05 alternating extrema and rolling complete cycles. Expire insufficient swings. Derive E10 from distinct finalized E01 IDs with a bounded deque.
3. Reset on invalid evidence. Expose constituent IDs and intervals for overlap and annotation handling.

**Acceptance** R2 cases match with stable order and no repeated cluster inflation. E10 is descriptive only.

**Automated** `J R V` — Window endpoint and expiry, noisy plateaus, overlapping sequences, duplicate E01, interrupted gap, stop-start and insufficient speed.<br>
**Physical** none<br>
**Risk** Counting half cycles or repeated rolling windows exaggerates events.

<a id="t007-4"></a>
## 007.4 Persist and replay event evidence

**Depends on** 007.3 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `U/AnalyzeTrip.kt, S/{EventDao,EventEntities}.kt, S/schemas/, app/AppGraph.kt, T/AnalysisReplay.kt`

1. Wire analytics through ports under service ownership. Save finalized events with checkpoint, maintain bounded pending state and recompute from committed segment on interruption before finalization.
2. Compare live and batch results, preserve input references and revisions after raw expiry. Keep E06–E09 disabled in MVP.

**Acceptance** Interrupted sessions recover once without duplicate evidence or events across loss. Summaries retain compact chart evidence.

**Automated** `J R I A` — Room migration, repeated recompute, checkpoint mid-sequence, version change, expired raw chunks and full golden suite.<br>
**Physical** H6<br>
**Risk** Replaying with current defaults can rewrite history. Pin exact inputs and algorithm ID.
