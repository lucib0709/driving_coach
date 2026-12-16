# 010-vehicle-health-settings — Health and settings

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 003,009

## Scope
Implement supported health dashboard, parked DTC snapshot if supported, retention, locale/theme, privacy and permission guidance; combustion/EV applicability.

## Acceptance
Unknown vs unsupported vs stale distinct; no ICE-only penalties on EV; retention/delete tested; no diagnostics during driving.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t010-1"></a>
## 010.1 Show supported health and parked DTC snapshots

**Depends on** 009.3 003.4 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `G/HealthScreen.kt, U/{ObserveHealth,ReadParkedDtc}.kt, O/StandardDtcDecoder.kt, S/HealthDao.kt, S/schemas/`

1. Expose Garage and Trip links to last valid RPM, coolant, load, ECU voltage and other supported signals with source, time, unit and status. Reuse normal telemetry without new driving probes.
2. Distinguish unknown, stale, unavailable and inapplicable. Show EV limited mode and reserve enhanced cards for verified bindings.
3. Implement optional supported standard stored-code snapshot behind parked diagnostic lease, explicit request, reviewed read and local history. No clearing, remediation claims or interactive diagnostics while moving.

**Acceptance** An EV receives no ICE advice. Unknown voltage or one reading cannot produce a diagnosis. Unsupported DTC capability returns a reason.

**Automated** `J R I Q` — Replay supported/unsupported/malformed and multi-ECU codes, stale cache, movement and active-trip cancellation, no extra polling.<br>
**Physical** H2 H3<br>
**Risk** Adapter supply voltage and ECU voltage are different measurements.

<a id="t010-2"></a>
## 010.2 Finish settings, privacy and retention

**Depends on** 010.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `P/{SettingsScreen,PrivacyScreen,BackgroundHelp}.kt, U/ApplyRetention.kt, S/{SettingsRepository,RetentionStore}.kt, app/LocaleController.kt`

1. Persist language, theme, location consent, developer opt-in and retention. Link scope-specific export/delete, shared driver consent, permissions and device-specific power guidance.
2. Apply D06 policy on launch, finalization and before recording. Protect active data, purge expired raw and trace chunks, retain summary facts and surface quota limits.
3. Recheck grants on return from system settings and invalidate revoked capabilities. Make settings changes safe during an active session.

**Acceptance** Preferences survive restart, expiry removes intended private data and no setting enables network or unreviewed reads.

**Automated** `J I Q` — Fake time and clock rollback, active trip, raw expiry, low disk, retention change, consent revoke, settings return and no-backup paths.<br>
**Physical** H7<br>
**Risk** Deleting raw data may break later audit. Retain minimal evidence and declare limits.

<a id="t010-3"></a>
## 010.3 Audit the complete bilingual journey

**Depends on** 010.2 · **Complexity** M · **Reasoning** medium<br>
**Expected modules and files** `all UI res/values{,-ro}/{strings,plurals}.xml, DS/Theme.kt, app/src/androidTest/{JourneyTest,AccessibilityTest}.kt, docs/ux-checklist.md`

1. Audit onboarding through return, parked start, notification, degraded status, report, history, health and settings. Verify demo is labeled and isolated through export and deletion.
2. Localize all messages, errors, plurals, units, dates and notifications. Review neutral coaching and recovery text in both languages.
3. Check focus, touch targets, contrast, TalkBack, large text, light/dark, landscape, loading, unsupported and process restoration.

**Acceptance** No hardcoded user-facing text, clipped primary actions, color-only states or interaction required while moving. Entire P0 journey usable offline.

**Automated** `J I A Q` — Automate locale/key parity and semantic assertions, rotate and switch locales mid-trip, run manual accessibility walkthrough.<br>
**Physical** H7<br>
**Risk** Generated error strings and notification channels can bypass localization.
