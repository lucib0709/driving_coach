# 002-vehicle-catalog — Garage and catalog

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 001

## Scope
Package existing JSON catalog/schema as single source, validate profiles, implement local Garage/driver/adapter selection and persistence; generic fallback; unknown engine variants.

## Acceptance
All eight vehicle seeds plus generic selectable; schema validation rejects malformed entries; Room round trip and UI selection tests.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t002-1"></a>
## 002.1 Compile and validate bundled catalog and rules

**Depends on** 001.5 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `C/AssetLoader.kt, C/CatalogValidator.kt, C/RuleDecoder.kt, D/Profile.kt, D/RuleSet.kt, config/analytics.schema.json, build-logic/BundleAssets.kt`

1. Register deterministic generated assets from vehicle-profiles and config. Exclude schema from the profile list, include schemas in APK. Preserve revision and digest.
2. Validate Draft 2020-12 and rule shape at build time with local references only. Enforce IDs, uniqueness, units, finite ranges, threshold order, weights, feature and registry compatibility at runtime.
3. Build a typed resolver with confirmed ECU, exact variant, generation and generic precedence. Reject invalid data with visible status, keep safe generic discovery only if independently valid.

**Acceptance** Exactly eight distinct seeds plus generic initially load. Existing empty OEM lists grant nothing. Unsafe config yields unavailable analysis.

**Automated** `V J A` — Test shuffled files, duplicate IDs, wrong version/unit, unknown decoder, out-of-bounds weight, remote reference, unsafe service, corrupt generic and deterministic APK asset hashes.<br>
**Physical** none<br>
**Risk** Schema lacks market and binding metadata. Never infer them from notes or year.

<a id="t002-2"></a>
## 002.2 Persist the local garage and consent

**Depends on** 002.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `D/Garage.kt, D/GarageRepository.kt, S/{CoachDatabase,GarageEntities,GarageDao,RoomGarageRepository}.kt, S/schemas/, app/res/xml/{backup_rules,data_extraction_rules}.xml`

1. Separate catalog definitions from instance UUIDs, optional overrides and market. Store driver nickname and consent, local adapter ID and firmware separately. Keep sensitive identifiers out of display models.
2. Configure private Room, exported schema history, transactions, indexes and explicit migrations. Implement repositories for selection, revisions and driver separation.
3. Exclude records from transfer and backup, provide removal and revoke-consent path. Pin prior revisions when selection changes.

**Acceptance** Two instances of one model survive restart with independent drivers and nullable fields. Failed writes leave the previous consistent selection.

**Automated** `J I A` — Room round trip, rollback, migration from every previous schema when present, deletion, consent revoked and backup audit.<br>
**Physical** none<br>
**Risk** Mutable catalog references can change past trips. No destructive migration fallback.

<a id="t002-3"></a>
## 002.3 Complete Garage and first-run selection

**Depends on** 002.2 · **Complexity** M · **Reasoning** medium<br>
**Expected modules and files** `G/{GarageScreen,VehicleEditor,DriverPicker}.kt, DS/{VehicleCard,CapabilityChip}.kt, U/{SelectVehicle,ResolveProfile}.kt, app/Navigation.kt`

1. Show privacy and shared-driver consent before saving. Support add/edit/select, make, model, generation, year, engine/code, market, powertrain, gearbox, unknown values and saved adapter reference.
2. Display all seeds and generic, transition-year confirmation and Spring series note. Distinguish unverified profile, unknown capability and inapplicable powertrain.
3. Restore returning selection, require identity confirmation before connection handoff and invalidate stale summaries on change. Route to adapter setup.

**Acceptance** All nine choices are reachable and accessible. Unknown engine permits generic reads and no OEM promotion. Editing one vehicle leaves another unchanged.

**Automated** `J I V` — UI walk for each seed, unknown engine, locale change, cancellation, restart, duplicate nicknames, Spring and generic.<br>
**Physical** none<br>
**Risk** Misleading model labels can be interpreted as measured support.
