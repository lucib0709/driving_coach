# Planning and execution contract

This is the seed roadmap, not a completed implementation plan. Specifications in docs/01–10 are authoritative product scope; docs/11–12 and AGENTS.md define engineering constraints. P0 is required for MVP. P1 and research are separately gated; completing the full *plan* is not permission to invent OEM support or implement cloud services.

## Required planning outputs
Create docs/implementation/MASTER_PLAN.md, TRACEABILITY.md, DECISIONS.md, TEST_MATRIX.md, and EXECUTION_STATE.md. Maintain these files throughout implementation. Expand tasks/ as needed without losing stable seed IDs. For every task include objective, dependencies, exact likely modules/files (provisional until bootstrapped), implementation steps, acceptance criteria, automated checks, manual hardware checks, risks, estimated complexity (S/M/L), and proposed reasoning effort. Trace every P0 requirement and each P1/research item to at least one task or explicit deferral/gate. Resolve contradictions in specs transparently; preserve P0 offline/safety/background constraints. Record decisions and rationale; distinguish accepted from proposed. Plan local Android SDK setup, reproducible Gradle commands, and CI for JVM/Android checks; pin compatible dependencies after verifying official docs and local tooling.

## Seed roadmap
| Phase | Tasks | Gate |
|---|---|---|
| 1 Foundation | 001 | Reproducible debug APK, tests, lint, dependency enforcement |
| 2 Garage | 002 | Bundled validated profiles, local persistence, selection |
| 3 OBD | 003 | Generic ELM/replay, capability discovery, read policy |
| 4 Developer Mode | 004 | Stationary approved reads, local trace/replay, export |
| 5 Recorder | 005–006 | Foreground service, calibration, persistence, reconnection; Data Collector milestone |
| 6 Analytics | 007–008 | Deterministic detectors, coverage-aware versioned scores |
| 7 User experience | 009–010 | History/report/health, settings, exports/delete, accessibility |
| 8 Validation & release | 011 | Offline signed APK build path, regression suite, device/car gates |
| 9 Incremental P1 | 012 | Phone-only, BLE/OBDLink, auto-trip suggestions, eco, offline route context, gated |
| 10 Enhanced/research | 013 | Verified OEM/EV bindings, OBDeleven feasibility; no guessed identifiers |

## Execution rules
After plan review/authorization, start the first unblocked task and continue in order within available execution budget. After each task, run scoped checks, update state and optionally commit only when authorized. Stop at a true blocker or user-required gate; work on independent tasks if safe. At a new session, read EXECUTION_STATE.md and git status/diff, then resume next unblocked task. A phase gate may have separate SOFTWARE_READY and FIELD_VERIFIED statuses; do not claim release-ready if required physical checks remain. Hardware-dependent tasks can be staged and replay-tested, but never silently waived. P1 work may proceed only after software gates for dependencies; release classification remains explicit.

State format per task: NOT_STARTED / IN_PROGRESS / SOFTWARE_READY / BLOCKED / FIELD_VERIFIED / DONE (DONE only when all required acceptance criteria verified). Record last completed task, current branch/commit if available, commands and evidence, blockers, decisions, next action. Use actual results, not estimates.

## Prompts
- prompts/01-master-plan.md — plan entire product, no implementation.
- prompts/02-execute-plan.md — execute approved plan, resume as needed.

## CI-only execution decision
GitHub Actions is sufficient for all build-tool-dependent verification; plan no owner-side JDK/SDK/Gradle/ADB setup. The execution agent needs authorized repository write access and access to Actions runs/logs; if absent, record a blocker. Build and validate on hosted runners, produce APK artifacts, and document phone-only sideloading/manual hardware tests. Use unsigned or ephemeral debug artifacts for untrusted PR validation only as appropriate; distinguish these from persistently signed installable test builds. Task 001 must deliver usable CI and the signing design, task 011 verify stable-key updates preserving local data. See docs/13-ci-only-build.md.
