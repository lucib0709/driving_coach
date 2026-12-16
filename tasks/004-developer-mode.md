# 004-developer-mode — Developer Mode

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 003

## Scope
Opt-in stationary inspector, live signals and actual rates, known approved standard read tests, bounded redacted trace, replay, export profile draft. Enhanced candidate reads gated until 013.

## Acceptance
Motion/unknown stationarity and active trip block probes; unsupported and malformed handled; no raw terminal; deterministic replay/export; draft unverified.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t004-1"></a>
## 004.1 Enforce parked diagnostic access

**Depends on** 003.4 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `N/StillnessMonitor.kt, config/diagnostics-v1.json, U/{StationaryGate,DiagnosticSession}.kt, D/MotionEvidence.kt, O/ProbeBudget.kt, P/DeveloperOptIn.kt, app/AppGraph.kt`

1. Keep off by default. Require settings consent, parked confirmation, current trusted speed and independent stillness per D05. Use only limited standard connection evidence before admission.
2. Acquire exclusive diagnostic lease, enforce bounded rate/count/time and maintain a fresh watchdog. Abort on motion, uncertainty, app background, trip request, identity change, disconnect or error budget.
3. Revoke before returning to normal connection, clear queues and reset confirmation. Require new explicit entry after cancellation.

**Acceptance** No probes under unknown, stale or conflicting evidence. Trip start and diagnostic work cannot share a live writer.

**Automated** `J R I A` — Virtual-time expiry, motion while queued, lock screen, opt-out, trip race, repeated errors, low speed resolution and no speed.<br>
**Physical** H2 H3<br>
**Risk** A stationary phone alone can travel at constant speed. Do not waive positive evidence.

<a id="t004-2"></a>
## 004.2 Expose inspector, live signals and known reads

**Depends on** 004.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `X/{InspectorScreen,LiveSignalsScreen,ReadTestScreen}.kt, U/RunKnownRead.kt, DS/{SignalValue,EvidenceChart}.kt`

1. Show selected vehicle, adapter firmware/transport, protocol, sanitized responders, bitmaps, latency and timeout counts.
2. Display semantic ID, unit, value, freshness, min/max, source, quality, actual Hz, gapped chart and masked preview. Differentiate missing states.
3. Offer only approved predefined standard reads with target, service, identifier, decoder, provenance and variant. Support one-shot or bounded default 1 Hz with adaptive cap and immediate stop. Reserve OEM for 013.

**Acceptance** Unsupported or invalid results visible without loops. No text-to-request path. Leaving the screen stops active tests.

**Automated** `J R I` — Compose states, invalid decoder, rapid taps, countdown expiry, disabled motion, negative response and localized accessible chart.<br>
**Physical** H3<br>
**Risk** A live screen can distract. Hide interactive detail immediately when gate closes.

<a id="t004-3"></a>
## 004.3 Bound, redact and replay diagnostic evidence

**Depends on** 004.1 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `D/DeveloperSessionRepository.kt, S/{PrivateTraceStore,Redactor,LocalDocumentWriter}.kt, O/TraceReplay.kt, U/ProfileDraftExporter.kt, X/{TraceScreen,DraftScreen}.kt`

1. Whitelist safe trace fields before buffering. Record relative timestamps, sanitized request keys, safe response fields, status, latency, normalized samples and loss markers. Pause, stop, expire, delete and enforce cap per D06.
2. Replay reconstructible safe frames offline without opening Bluetooth. Mark omitted sensitive payloads unreplayable. Preserve policy and timing semantics and show differences.
3. Annotate expected range, unit and observations. Export versioned unverified draft, optional sanitized fixture and JSON/CSV via explicit local SAF. Never import into registry.

**Acceptance** Two replays agree on retained fields. Logs bounded after restart. A successful response leaves verification unchanged.

**Automated** `J R I Q` — Inject identifier canaries, oversized traces, partial writes, path traversal, CSV formula text, cancelled picker, paused replay and tampered drafts.<br>
**Physical** H3 H7<br>
**Risk** Redaction after serialization leaks identifiers. Unknown binary fields must be dropped.

<a id="t004-4"></a>
## 004.4 Integrate the stationary workbench

**Depends on** 004.2 004.3 · **Complexity** S · **Reasoning** medium<br>
**Expected modules and files** `X/DeveloperNavigation.kt, P/SettingsScreen.kt, app/Navigation.kt, app/src/androidTest/DeveloperFlowTest.kt`

1. Wire settings to the guarded inspector, bounded tests, trace controls and draft workflow. Keep offline replay disconnected from active vehicle sessions.
2. Return to locked state on lifecycle loss. Clear stale live values and prevent deep links from bypassing the gate.

**Acceptance** From fresh launch the user can opt in, inspect, capture, replay, export and remove a test while parked. All entry routes respect the same guard.

**Automated** `J I R A` — Drive the full flow on synthetic transport, revoke during trace, attempt trip handoff and reopen via saved navigation.<br>
**Physical** H3<br>
**Risk** Separate screens can retain stale authority. Gate every action centrally.
