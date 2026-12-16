# 009-trip-dashboard-history — Reports and history

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 008

## Scope
Implement trip report, evidence charts/timeline, history filters, trends, annotations, local export and delete. Use design system, localized strings, accessible states.

## Acceptance
Reports match replay facts; export redacted by default; delete cascades; chart gaps and insufficient data visible; no UI direct DAO access.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t009-1"></a>
## 009.1 Finish Trip dashboard and evidence report

**Depends on** 008.3 · **Complexity** M · **Reasoning** medium<br>
**Expected modules and files** `Y/{TripScreen,ReportScreen,EventDetail,AnnotationDialog}.kt, DS/{CoverageIndicator,ScoreCard,EventTimeline,EvidenceChart}.kt`

1. Complete active status and parked controls, show only low-attention facts during capture. After finalization display report model, raw and normalized counts, evidence, coverage and experimental explanations.
2. Plot bounded, gap-aware min/max series with source and accessible text. Add optional consented local trace with no network tiles. Handle expired evidence explicitly.
3. Link event detail to annotation, exclusions and undo with recalculated explanations. Hide detailed review during motion.

**Acceptance** Synthetic trip can be stopped, reviewed and annotated in both languages. Missing points stay blank and unavailable scores explain why.

**Automated** `J R I` — Compose state restoration, chart edge gaps, insufficient coverage, large fonts, talkback descriptions, annotation and no live alerts.<br>
**Physical** H7<br>
**Risk** Downsampling can fabricate continuity or hide peaks. Preserve discontinuities.

<a id="t009-2"></a>
## 009.2 Query history and comparable statistics

**Depends on** 009.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `H/{HistoryScreen,TrendScreen}.kt, U/{QueryHistory,CompareTrips}.kt, S/HistoryDao.kt, S/schemas/`

1. Index driver, vehicle and UTC start, translate local date boundaries including timezone changes, page stable results and open trip detail.
2. Aggregate distance, time, weighted event rates and coverage by D09 comparable cohorts. Keep different contexts, source sets, versions and demo data separate.
3. Show sample counts, insufficient comparisons and revised vs original scores. Refresh after annotation or deletion.

**Acceptance** Filters return only requested rows. Exposure-weighted rates match a direct sum and incompatible trips never silently combine.

**Automated** `J R I` — DST, empty history, thousands of synthetic records, tied timestamps, mixed profiles/versions, low coverage and deleted trip.<br>
**Physical** none<br>
**Risk** Averages of trip rates and route mixing can mislead.

<a id="t009-3"></a>
## 009.3 Export and erase local trip data

**Depends on** 009.2 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `U/{ExportTrips,DeleteData}.kt, S/{ExportMapper,DeletionTransaction}.kt, H/DataActions.kt, app/DocumentHost.kt`

1. Reuse sanitized SAF writer with schema version, stable units, UTC, quality, gaps, audit and nullable scores. Offer scope preview, separate precise-location opt-in and explicit cancellation.
2. Implement guarded single trip, scoped and all-data removal including chunks, revisions without references, traces, drafts, caches, demo, selection and local keys where applicable. Stop capture explicitly before erasing active data.
3. Invalidate screens and pending exports, explain external copy limits and test interrupted operations.

**Acceptance** Default exports contain no sensitive identifiers or locations. Deletion leaves no accessible orphan rows, files or stale UI and preserves unrelated trips.

**Automated** `J I Q R` — CSV escaping and formula injection, Unicode, JSON parse, canary scan, partial provider failure, restart during delete, shared revision and active-session refusal.<br>
**Physical** H7<br>
**Risk** External copies cannot be recalled. Avoid promising secure flash erasure.
