# 012-p1-features — P1 increments

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 011

## Scope
Plan and implement separately gated phone-only, BLE/OBDLink, automatic trip suggestions subject to Android policy, eco/idle/cold load, jerk, local route replay/offline map feasibility and other P1 items from docs. Break into independent tasks.

## Acceptance
Each feature separately tested, offline, capability-gated; no unsupported FGS behavior; no unlicensed map content; no claims without data.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t012-1"></a>
## 012.1 Extend the offline catalog and review draft imports

**Depends on** 011.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `C/{CatalogMigration,DraftReview}.kt, X/DraftReviewScreen.kt, vehicle-profiles/profile.schema.json, vehicle-profiles/*.json`

1. Version schema for optional market, variant and provenance. Migrate retained revisions and add only documented seed facts. Preserve old selections.
2. Validate bounded untrusted drafts offline in a separate review area. Compare observations without running instructions, issuing reads or changing trusted catalog.
3. Ship reviewed changes only in a rebuilt APK and retest affected variants.

**Acceptance** Old trips remain reproducible. Imported drafts cannot grant access. Each new claim has traceable validation.

**Automated** `V J R I Q` — Malicious import, huge file, unsupported schema, conflicting variants, rollback and retest impacted vehicles.<br>
**Physical** H2 H3<br>
**Risk** Imports are untrusted and may contain private vehicle metadata.

<a id="t012-2"></a>
## 012.2 Qualify BLE ELM and OBDLink transport

**Depends on** 011.1 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `O/{BleTransport,GattQueue,StnAdapter}.kt, F/AdapterPicker.kt, app/PermissionHost.kt, docs/adapters.md`

1. Review documented firmware, pairing, notification characteristics, MTU and permissions in an ADR. Separate BLE transport from STN command support and Classic variants.
2. Implement serialized GATT operations, fragmentation, cancellation and reconnection through the same checked writer. Permit only reviewed local setup.
3. Compare latency, dropped frames, speed/pedal throughput and screen-off reliability to Classic. Enable per tested combination only.

**Acceptance** Unsupported firmware is clearly limited. Verified pairs preserve transport policy, identity checks and lifecycle gates.

**Automated** `J R I A Q` — Simulate MTU splits, stale notifications, duplicate callbacks, revoked grants and changing firmware. Bench each supported adapter.<br>
**Physical** H1 H2 H4 H5 H9<br>
**Risk** BLE profiles and STN compatibility cannot be assumed from a brand.

<a id="t012-3"></a>
## 012.3 Add a legitimate phone-only mode

**Depends on** 011.1 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `U/PhoneOnlySession.kt, D/SourceMode.kt, B/ServiceTypePolicy.kt, Y/PhoneOnlySetup.kt, docs/phone-only.md`

1. Review permitted FGS type and grants by API. Prefer user-started, location-enabled GNSS trips where legitimate. Keep unsupported combinations disabled, never claim a connected device.
2. Create distinct snapshot, calibration path and eligibility for measured sources. No synthetic OBD, low-rate GNSS derivative or vehicle health. Isolate trends.
3. Test denial, loss, lifecycle and quality. Document device limits and fallback.

**Acceptance** Only supported lawful sessions start. Missing speed-dependent metrics stay unassessed. No automatic switch from P0 after disconnect.

**Automated** `J R I Q` — Permission matrix, synthetic no-OBD trips, GNSS loss, force-stop and repeat energy tests.<br>
**Physical** H1 H4 H5 H6 H9<br>
**Risk** An IMU-only service may lack a legitimate type or speed evidence.

<a id="t012-4"></a>
## 012.4 Evaluate trip suggestions and automatic start separately

**Depends on** 011.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `U/TripSuggestion.kt, P/AutomationSettings.kt, B/StartEligibility.kt, docs/automation-adr.md`

1. Prototype local opt-in suggestions from permitted visible readiness only. Debounce, suppress during motion and honor dismiss, force-stop and consent changes.
2. Document current OS rules, permission implications, false triggers, battery and parked identity requirements. Keep automatic start off unless separately approved and demonstrably compliant.
3. For an approved lawful path reuse coordinator, stop controls and revocation tests. Otherwise record explicit deferral.

**Acceptance** No disallowed background launch, silent capture or post-stop resurrection. Suggestion never demands action while moving.

**Automated** `J I Q A` — Duplicate connection, reboot, unknown vehicle, dismissed suggestion, API restriction and revoked consent.<br>
**Physical** H1 H5 H9<br>
**Risk** Automation changes the accepted user-start boundary. Requires a separate product decision.

<a id="t012-5"></a>
## 012.5 Implement verified fuel and coast metrics

**Depends on** 011.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `K/{FuelIntegrator,CoastIntervals}.kt, Y/EcoReport.kt, config/eco-v1.json`

1. Integrate verified L/h over valid time and divide by matching covered distance for L/100 km. Show observed coverage and prevent idle-only denominator errors.
2. Keep MAF-derived estimates disabled until vehicle-specific reference validation and label estimates. Require validated pedal and load for coast intervals.
3. Exclude electric-only vehicles and unknown assumptions. Add retrospective neutral explanation without recommending neutral coasting.

**Acceptance** Constant 6 L/h for 30 valid minutes over 50 km gives 3 L and 6 L/100 km. Gaps remove corresponding exposure.

**Automated** `J V R I` — Analytic integral, zero distance, unit mismatch, start-stop, hybrid unknown, EV and unverified estimate.<br>
**Physical** H2 H6 H9<br>
**Risk** Fuel type and engine strategy affect estimates.

<a id="t012-6"></a>
## 012.6 Add E06 filtered jerk

**Depends on** 011.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `K/JerkDetector.kt, config/jerk-v1.json, T/JerkGoldens.kt, Y/EventDetail.kt`

1. Define versioned derivative filter, delay, quality and hysteresis. Seed docs/04 magnitude and duration only in JSON. Reset on any gap or calibration loss.
2. Evaluate transient noise, impacts and direction. Add neutral evidence outside v1 scores only after independent validation.

**Acceptance** Sustained qualifying jerk emits once. Low-rate and noisy inputs remain unassessed.

**Automated** `J V R` — Boundary 5 m/s³ and 0.3 s, impulse, mount shift, sample jitter and independent labels.<br>
**Physical** H6 H9<br>
**Risk** Differentiation amplifies noise and uncertain sensor alignment.

<a id="t012-7"></a>
## 012.7 Measure E07 and engine efficiency context

**Depends on** 011.1 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `K/{IdleDetector,ColdLoadDetector,EngineEfficiency}.kt, config/engine-v1.json, Y/EcoReport.kt`

1. Implement E07 with ICE running evidence and speed threshold per docs/04, reset on stop-start or missing samples. Show elapsed idling without assuming avoidability.
2. Only activate E08, sustained RPM and gear advice with validated variant-specific limits, time windows and observed gear where needed. Keep missing definitions disabled.
3. Provide event evidence, contextual limitations and separate non-scoring report. Never infer intent or advise unsafe shifts.

**Acceptance** Known idle is distinguished from engine-off and EV. No generic cold threshold, guessed gear or silent score change.

**Automated** `V J R I` — 60 s at 1 km/h vs shorter, queue traffic, cold/warm boundaries, missing gear, start-stop, hybrid and EV.<br>
**Physical** H2 H6 H9<br>
**Risk** Vehicle-specific limits and operational context require independent evidence.

<a id="t012-8"></a>
## 012.8 Track longitudinal health trends

**Depends on** 011.1 · **Complexity** M · **Reasoning** medium<br>
**Expected modules and files** `U/HealthTrends.kt, S/HealthTrendDao.kt, G/HealthTrendsScreen.kt, S/schemas/`

1. Retain valid warm-up durations, comparable operating windows, ECU voltage and separate short/long fuel trims. Segment by source, vehicle and context.
2. Show trend coverage and evidence, no diagnosis or driving penalty. Include export, deletion and revision compatibility.

**Acceptance** Incompatible vehicles, supply sources and missing periods never blend. History survives raw expiry within retention policy.

**Automated** `J R I` — Cold vs warm start, sensor dropout, mixed sources, migration and deletion.<br>
**Physical** H2 H9<br>
**Risk** Temperature and load confound cross-trip comparisons.

<a id="t012-9"></a>
## 012.9 Replay routes and gate offline road context

**Depends on** 011.1 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `H/RouteReplay.kt, U/RoadContext.kt, K/SpeedLimitDetector.kt, docs/offline-context.md, config/context-v1.json`

1. Replay consented local GNSS geometry after trips with gaps, seeking and erase. No providers or online tiles. Assess rights, size, freshness and distribution before bundled offline map packs.
2. Only with licensed reliable local limits, validated map matching and speed uncertainty implement sustained E09 using docs/04. Reject junction ambiguity, parallel roads and stale context.
3. Keep traffic, grade and weather unassessed unless reliable time-aligned offline sources and rules are reviewed. Keep context outside v1 scoring.

**Acceptance** Geometry works offline without maps. No E09 on missing, stale or uncertain limits. Route retention follows explicit location consent.

**Automated** `J I V R Q` — Replay tunnels, split routes, 10 s boundary, contradictory limits, removed data, missing pack and network audit.<br>
**Physical** H7 H9<br>
**Risk** Location privacy, regional rules and content rights can block packs independently of geometry.
