# 003-obd-connection — OBD core

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 001,002

## Scope
Implement typed read policy, Classic Bluetooth SPP adapter, ELM session/timeout/framing, standard PID discovery and decoders, adaptive poll scheduler, fake/replay adapter. Permission and connection UI.

## Acceptance
Supported/unsupported PIDs distinct; no unauthorized request crosses boundary; deterministic tests for fragmented/error/multi-ECU responses; stationary physical test pending if hardware unavailable.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t003-1"></a>
## 003.1 Guard every transport write and session lease

**Depends on** 002.3 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `D/{ReadIntent,Capability,SessionLease}.kt, U/SessionArbiter.kt, O/{DiagnosticReadPolicy,SignalRegistry,CheckedTransport,DiagnosticProtocol}.kt`

1. Define distinct setup, discovery, normal sample, parked diagnostic and later reviewed candidate intents. Map only code-owned definitions to immutable target, request and response contracts.
2. Enforce D05 at the final send boundary for all adapters and replay. Issue exclusive generation-scoped leases and recheck cancellation, mode, evidence, budget and identity before each write.
3. Hide raw writer behind internal checked implementation and restrict direct I/O mechanically. Serialize grant, revoke, handoff and close. Reject unknown requests before queueing and again on dequeue.

**Acceptance** Every emitted frame has one permitted purpose and session. Revoked or forged work produces zero bytes. Negative responses never expand authority.

**Automated** `J R A` — Fuzz identifiers, injected delimiters, unsupported targets, writes, raw CAN, security, routine, coding, session changes, forged profile, stop vs send and double ownership.<br>
**Physical** none<br>
**Risk** Checking only UI or enqueue time leaves a race and a bypass.

<a id="t003-2"></a>
## 003.2 Implement ELM framing and byte replay

**Depends on** 003.1 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `O/{ElmSession,PromptFramer,ElmResponse,ObdProtocol}.kt, T/{ScriptedByteChannel,ElmScenarios}.kt`

1. Implement reviewed adapter-local initialization and protocol reporting. Maintain one request in flight with bounded frame bytes, queue, prompt deadline and reset budget.
2. Handle split prompts, CR/LF, echo, searching, no data, stopped, timeout, malformed, negative, headers and multiple ECU replies. Separate messages by responder and reject ambiguous data.
3. Stamp send/receive, latency and estimated sample time. Drain or reset stale framing before next request. Feed synthetic bytes through identical policy, parser and decoder path.

**Acceptance** A corrupted or late response cannot satisfy the next request. Cancellation closes blocking reads. All results retain source or explicit unknown.

**Automated** `J R A` — Replay every split point, overflow, prompt loss, two responders, delayed duplicates, unsupported protocol and cancellation during read.<br>
**Physical** none<br>
**Risk** Clones vary in echo and addressing. Fail limited when responder isolation is impossible.

<a id="t003-3"></a>
## 003.3 Discover and schedule verified standard signals

**Depends on** 003.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `O/{StandardRegistry,BitmapDiscovery,PollScheduler,CapabilityResolver}.kt, D/CapabilitySnapshot.kt, S/CapabilityDao.kt, config/polling-v1.json`

1. Review documented standard sources and implement the entire docs/03 table per MASTER_PLAN. Follow only advertised bitmap continuations per ECU, validate lengths, units and plausibility before enabling.
2. Measure support, freshness, latency, throughput and actual rates. Keep timeout, invalid, temporarily unavailable and unsupported distinct. Use priority, bounded retry, backoff and bus anomaly stop.
3. Persist immutable versioned capability snapshots and revalidation deltas. Gate features by required signals and quality. Disable ICE scheduling on confirmed EV and limit unsupported legacy sessions.

**Acceptance** Unsupported reads leave rotation, a slow link preserves priority without invented rates, and protocol/profile/firmware changes invalidate prior assumptions.

**Automated** `J V R` — Golden bytes and bounds for every decoder, truncated bitmap, no continuation, disagreeing ECU, OBDonUDS only, slow clone, stale value, Spring and ICE.<br>
**Physical** H2<br>
**Risk** Bandwidth and unspecified semantics can silently corrupt attribution. Require primary evidence for conversions.

<a id="t003-4"></a>
## 003.4 Connect a paired Classic adapter and confirm identity

**Depends on** 003.3 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `O/{ClassicSocket,ElmTelemetrySource}.kt, U/{ConnectVehicle,VerifyIdentity}.kt, F/{AdapterPicker,ConnectionScreen}.kt, app/{PermissionHost,AppGraph}.kt, app/src/main/AndroidManifest.xml`

1. Use system pairing and bonded list per D04. Connect a selected ELM-compatible SPP socket off main with timeout and cancellation by close. Label unsupported transports including OBDeleven.
2. Obtain a temporary connection lease. Confirm returning vehicle, handle optional consented VIN comparison, parked mismatch resolution and unknown identity. Bind capabilities to current selection.
3. Show connecting, ready, degraded, error, actual rates, unavailable reasons and recovery. Hand off to calibration or terminate cleanly on background before capture. Route clearly labeled synthetic demo through the same use cases with isolated storage.

**Acceptance** Denied permission, disabled radio or missing adapter explain next action. No automatic alternate adapter. Reopening UI cannot duplicate polling.

**Automated** `J R I Q` — Emulate grant/denial/revoke, stale socket, connection timeout, wrong car, no VIN, picker cancellation, demo isolation and reconnect to ready.<br>
**Physical** H1 H2<br>
**Risk** An adapter address does not identify a car. Never persist it in logs.
