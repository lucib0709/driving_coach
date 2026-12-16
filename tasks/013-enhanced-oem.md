# 013-enhanced-oem — Enhanced OEM and EV

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 003,004,011

## Scope
Implement reviewed enhanced protocol/read registry and candidate validation workflow; separate older/newer VAG, Audi, Hyundai, Opel and Spring; verified signals, EV energy/regen and DPF/ACC context. OBDeleven authorized SDK feasibility only.

## Acceptance
No guessed IDs, unsupported firmware or bypass; evidence per ECU and adapter, valid rates/semantics, unknown fallback; no integration if no authorized SDK. Research blocker does not block generic release.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t013-1"></a>
## 013.1 Introduce reviewed enhanced protocols and registry

**Depends on** 011.1 003.4 004.4 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `O/{EnhancedProtocol,BindingRegistry,VariantMatcher}.kt, D/BindingEvidence.kt, C/BindingValidator.kt, config/bindings.schema.json`

1. Extend the protocol SPI for reviewed ECU-specific addressing, safe bounded reassembly and strict response validation. Start with empty production registry and synthetic test doubles.
2. Require D11 binding metadata and code-reviewed requests at the shared boundary. Enforce exact ECU/firmware, purpose and rate. Deny missing rights, gateway refusal, unsafe setup or unsupported transport.
3. Share scheduler and backoff with standard reads. Invalidate verified use on changed variant and preserve generic behavior.

**Acceptance** No reachable proprietary request without authority and exact match. Enhanced traffic cannot starve priority standard data.

**Automated** `J V R A Q` — Simulate negative replies, malformed multi-frame, target collision, version mismatch, byte-count-only match, budget contention and forbidden escalation.<br>
**Physical** H10<br>
**Risk** Legacy VAG and secured gateways may be inaccessible even on working ELM.

<a id="t013-2"></a>
## 013.2 Validate approved candidates without automatic promotion

**Depends on** 013.1 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `X/CandidateReview.kt, U/ValidateBinding.kt, O/SignalRegistry.kt, docs/binding-review.md`

1. Expose reviewed test-only candidates with source, target, applicability and decoder. Use 004 controls and independent reference under stationary gate.
2. Only separately authorized passive capture may collect dynamic evidence. Quarantine from normal features and scoring. Review semantics, units, range, firmware, rate, errors and cancellation.
3. Record independent approval and versioned APK change for verified binding, retest runtime quality and support revocation.

**Acceptance** A plausible response alone cannot enable a feature. Denied conditions stop reads and leave generic discovery intact.

**Automated** `J V R I A` — Forged draft, wrong sign, stale ECU, absent independent reference, motion cancel, firmware update and revoked approval.<br>
**Physical** H3 H10<br>
**Risk** Stationary tests cannot prove all dynamic semantics.

<a id="t013-3"></a>
## 013.3 Qualify older VAG variants individually

**Depends on** 013.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `docs/variants/{octavia-ii,golf-v}.md, O/LegacyVariantBindings.kt, T/LegacyVariantReplay.kt`

1. Create distinct records and H10 runs for each seed. Confirm generation, engine, market, gearbox, ECU, actual protocol and compatible adapter. Establish whether legacy read transport is authorized.
2. Prioritize brake switch/pressure, steering and ABS/ESC. Add only reviewed variant mappings and calibrated reference fixtures. Record unsupported fallback per vehicle.

**Acceptance** One variant never unlocks the other. Inaccessible ECUs stay disabled and documented.

**Automated** `V J R` — Replay cross-profile rejection, unsupported legacy protocol, quality loss and independent per-variant observations.<br>
**Physical** H2 H10<br>
**Risk** Transition years and legacy transport limitations invalidate platform-level assumptions.

<a id="t013-4"></a>
## 013.4 Qualify newer VAG variants individually

**Depends on** 013.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `docs/variants/{octavia-iv,golf-viii}.md, O/NewerVariantBindings.kt, T/NewerVariantReplay.kt`

1. Record separate engine, gearbox, software, gateway and read-rights matrices. Verify reachable approved routes without session escalation.
2. Prioritize brake, steering, wheel and ABS/ESC signals, then gear, torque and ACC where equipped. Repeat H10 independently and ship only reviewed bindings.

**Acceptance** A denied gateway stays unavailable. No shared identifiers by platform and no accidental cross-match.

**Automated** `V J R` — Replay locked gateway, software change, missing equipment, partial data and regression to standard-only.<br>
**Physical** H2 H10<br>
**Risk** Similar model years do not imply shared ECU semantics.

<a id="t013-5"></a>
## 013.5 Qualify Audi A4 B9 separately

**Depends on** 013.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `docs/variants/audi-a4-b9.md, O/AudiBindings.kt, T/AudiReplay.kt`

1. Confirm power variant, transmission, software, equipment and adapter. Verify brake, steering, ABS/ESC, gear and requested torque independently of other VAG profiles.
2. Review DPF differential pressure, soot load, regeneration and optional ACC definitions. Record evidence and condition-specific limitations per binding.

**Acceptance** Only exact validated variants show data. No reuse based on diesel label or other VAG records.

**Automated** `V J R` — Wrong power variant, missing ACC, scaling mismatch, DPF unavailable and independent observations.<br>
**Physical** H2 H10<br>
**Risk** DPF state and sensor interpretation vary by operating condition.

<a id="t013-6"></a>
## 013.6 Qualify Hyundai and Opel independently

**Depends on** 013.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `docs/variants/{santa-fe-cm,astra-k}.md, O/{HyundaiBindings,OpelBindings}.kt, T/NonVagReplay.kt`

1. Run two separate H10 records for exact powertrain, software and protocol. Establish documented access and independent brake, accelerator, steering and wheel evidence where available.
2. Test diesel DPF only where applicable, and gearbox, torque or assistance context only with verified equipment. Keep unsupported entries empty.

**Acceptance** Evidence and registry entries are isolated by manufacturer and variant. Standard fallback remains available where supported.

**Automated** `V J R` — Cross-make negative fixture, missing equipment, wrong market, insufficient rate and two independent field rows.<br>
**Physical** H2 H10<br>
**Risk** No supplied OEM definitions exist for either manufacturer.

<a id="t013-7"></a>
## 013.7 Qualify Spring and other electrified variants

**Depends on** 013.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `docs/variants/spring-i.md, O/ElectricBindings.kt, T/ElectricReplay.kt, G/ElectricCapabilities.kt`

1. Confirm actual model year, motor, battery, ECU, firmware and charging equipment. Verify SOC, reported SOH, pack V/A/temperature, motor and regenerative power, charging, DC energy counters, accelerator, brake switch, speed and range separately.
2. Document reference boundary, sign, auxiliary inclusion, plausible range, rate, resets and independent comparisons. Keep unverified values unknown and ICE-only rules inapplicable.
3. Require new variant evidence for hybrids and separate combustion-running state. Never issue high-voltage control requests.

**Acceptance** Weak legacy support yields limited mode. Each available battery metric has verified semantics, identity and coverage.

**Automated** `V J R I` — Reversed current, charging vs regen, counter reset, absent BMS, mismatched capacity, variant swap and generic fallback.<br>
**Physical** H2 H10<br>
**Risk** Motor power and battery power are not interchangeable.

<a id="t013-8"></a>
## 013.8 Report EV energy, regeneration and health

**Depends on** 013.7 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `K/EnergyIntegrator.kt, U/ElectricReport.kt, G/BatteryHealth.kt, Y/EnergyCard.kt, config/energy-v1.json`

1. Normalize verified power to D11 convention. Integrate positive draw and verified recovery separately on aligned intervals. Split sign changes, charging and loss. Compare counters without double counting.
2. Compute net kWh/100 km only with matching eligible distance and validated coverage. Report gross, recovered, auxiliary boundary, SOC, temperature, range, charging and ECU-reported SOH separately.
3. Retain neutral motion events. Keep health and regeneration out of v1 scoring and exclude ICE features on EVs.

**Acceptance** R4 known integral and sign reversal pass. Deceleration alone never proves friction braking, recovery or aggression.

**Automated** `J R V I` — Zero distance, missing sign, accessory load, interrupted charge, negative net, stale SOC, hybrid mixed operation and reference meter comparison.<br>
**Physical** H6 H10<br>
**Risk** Wrong sign or battery boundary reverses energy conclusions.

<a id="t013-9"></a>
## 013.9 Add verified driving and health context

**Depends on** 013.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `K/EnhancedContext.kt, U/ContextEvidence.kt, Y/ContextDetails.kt, G/Aftertreatment.kt, config/context-bindings.json`

1. Define per-feature required signals, quality, latency, confidence, fallback and evidence. Require the corresponding verified 013.3–013.7 binding before each real activation. Preserve generic analysis unchanged.
2. Correlate brake switch/pressure, accelerator, steering angle/rate, yaw/lateral, wheel speeds, intervention, gear and requested torque only for aligned intervals. Show DPF trends separately.
3. Gate ACC and radar relative speed/distance behind rights, equipment, validation and context. No tailgating classification, fault inference, live ADAS or enhanced score mixing.

**Acceptance** Dropping any required signal removes only affected context. Generic scores are byte-equivalent for unchanged generic inputs.

**Automated** `J R V I` — Brake vs coasting, regen, ABS/ESC, wheel mismatch, DPF gap, missing radar, stale ACC and negative semantic controls.<br>
**Physical** H6 H10<br>
**Risk** A correlated signal can still be semantically wrong. Preserve ambiguity.

<a id="t013-10"></a>
## 013.10 Evaluate OBDeleven authorization only

**Depends on** 011.1 · **Complexity** S · **Reasoning** high<br>
**Expected modules and files** `docs/research/obdeleven.md, docs/research/transport-limits.md`

1. Review official SDK/API availability, licensing, redistribution, offline operation, authentication, required permissions and policy enforcement. Record dated sources, unknowns and evidence needed.
2. Document no-go when public authority or compatibility is absent. Any future integration requires a separate authorized review. Keep Wi-Fi deferred outside the network-free APK.

**Acceptance** A documented feasibility decision adds no SDK, protocol guesses, permissions or transport claims. Generic release unaffected.

**Automated** `Q A` — Inspect dependency and manifest diffs, unsupported-adapter label test and review evidence checklist. No device probing.<br>
**Physical** none<br>
**Risk** Marketing material is insufficient authority.
