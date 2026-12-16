# 008-driving-score — Scoring

Status is tracked in [execution state](../docs/implementation/EXECUTION_STATE.md).<br>
Dependencies: 007

## Scope
Implement eligibility, exposure, versioned smoothness/anticipation/overall scores, overlap handling, annotation and audit trail.

## Acceptance
Missingness unassessed; bounds and coverage tested; re-scoring deterministic; experimental label; no unsafe feedback.

## Execution

The seed dependencies above apply to the software gate. Follow the child edges below. Use the [module key and gates](../docs/implementation/MASTER_PLAN.md), [check commands and physical protocols](../docs/implementation/TEST_MATRIX.md), [decisions](../docs/implementation/DECISIONS.md) and [requirement rows](../docs/implementation/TRACEABILITY.md). Include matching test files and localized resources per the module key. Physical “none” means no additional device run for this child. Required field evidence can be collected at the integration gate.

<a id="t008-1"></a>
## 008.1 Calculate eligible exposure and dimension scores

**Depends on** 007.4 · **Complexity** L · **Reasoning** high<br>
**Expected modules and files** `D/{ScorePolicy,TripScore}.kt, K/{ExposureIntersection,OverlapResolver,ScoreV1}.kt, T/ScoreGoldens.kt`

1. Select reviewed algorithm by version and validated bundled parameters. Intersect valid moving intervals per constituent set and accumulate eligible distance and coverage per D09.
2. Apply the configured E01/E02/E04 and E03/E05 weights, resolve within-dimension overlap and compute clamped scores, overall only with both. Keep full precision until presentation.
3. Expose raw counts, exclusions, exposure, reasons, formula version and comparable cohort fingerprint. Reject invalid or unknown algorithms.

**Acceptance** R3 numeric examples pass. Absent evidence never becomes a perfect score, penalty or redistributed weight.

**Automated** `J V R` — Just below, equal and above gates, no movement, one missing detector, E10, cross-dimension overlap, event order, altered valid config, extreme counts and determinism.<br>
**Physical** none<br>
**Risk** Optimistic denominators can penalize a partially observed trip. Never divide by unknown distance.

<a id="t008-2"></a>
## 008.2 Audit annotations and recomputation

**Depends on** 008.1 · **Complexity** M · **Reasoning** high<br>
**Expected modules and files** `U/{AnnotateEvent,RecalculateScore}.kt, S/{AnnotationDao,ScoreDao,ScoreRevision}.kt, S/schemas/`

1. Store immutable original score and event facts. Append local reason, affected event IDs, explicit exclusion or undo, time and revision.
2. Recompute only affected coaching metrics using original config, stored exposures and overlap decisions. Atomically append audit with before/after and link to superseded revision.
3. Protect concurrent edits and preserve raw counts. If evidence for a new algorithm is insufficient return unavailable without changing history.

**Acceptance** Hazard correction changes only intended coaching counts and can be reversed. Reapplying one command is idempotent.

**Automated** `J R I` — Annotation after raw expiry, traffic context only, false positive, tied overlap, simultaneous edit, migration, rollback and undo.<br>
**Physical** none<br>
**Risk** Editing event rows directly destroys comparability.

<a id="t008-3"></a>
## 008.3 Produce explainable report models

**Depends on** 008.2 · **Complexity** M · **Reasoning** medium<br>
**Expected modules and files** `U/{BuildTripReport,SelectTips}.kt, D/ReportFacts.kt, T/ReportGoldens.kt`

1. Compute elapsed, moving time, observed distance, valid speed summaries, raw and per-exposure rates, coverage and score explanations. Separate insufficient, unsupported and degraded.
2. Rank one to three supported neutral observations or give a data-quality explanation when unassessed. Return localized message keys and facts, never live coaching.
3. Mark experimental status, brake ambiguity and context limits. Define deterministic ordering and comparison keys.

**Acceptance** Reports agree with stored facts, cite relevant evidence and cannot label intent, safety, fault or reward speed.

**Automated** `J R A` — Golden high/low coverage, zero events, EV regen, emergency maneuvers, annotation, locale-independent calculations and forbidden phrase review.<br>
**Physical** none<br>
**Risk** Coaching copy can imply causality even when the signal is valid.
