# Agent instructions — Driving Coach

Read this file, README.md, PLANS.md, docs/01–12, config/ and vehicle-profiles/ before changing code. Read the selected task and current implementation plan/state if present. Inspect actual repository and working tree; preserve user changes. These instructions apply to the entire repository unless a more specific AGENTS.md is present; nested rules must not weaken safety or offline constraints.

## Non-negotiable product constraints
- One native Android APK, entirely local at runtime; no backend, accounts, remote telemetry/config, analytics SDK, cloud sync, runtime Internet permission or sensitive cloud backup. Build-time dependency downloads are allowed.
- Kotlin, Compose, coroutines/Flow, Room/SQLite; modular hexagonal architecture with pure JVM domain/application/analytics. Choose compatible versions and pin them; validate with actual toolchain.
- Background and screen-off recording are P0. User-started foreground service owns capture, not UI. Respect Android restrictions and explicit stops. Never fabricate continuous recording.
- Vehicle access strictly read-only via typed, reviewed request allowlists at transport boundary; no arbitrary commands, scans, writes, security access, coding, actuation or gateway bypass. Developer Mode stationary-only, mutually exclusive with recording, fail closed. Unknown OEM definitions remain disabled. OBDeleven research only.
- Feature availability is determined by verified runtime capabilities and quality, not vehicle label. Missing is unknown, never zero. No unsupported safety claims or attribution of distraction/fault. Preserve rule/profile versions, provenance, coverage and gaps.
- No sensitive vehicle traces, VINs, addresses, tokens, signing keys or personal information in commits, fixtures, logs or CI artifacts. Repository is public.

## Architecture and quality
Follow docs/05 and docs/11. Domain owns entities, value objects and ports; application orchestrates use cases; analytics implements deterministic rule logic; infrastructure implements ports; UI observes state and invokes use cases; app is composition root. No UI -> DAO/Bluetooth/storage; no Android imports in JVM core; no cycles. Enforce module boundaries mechanically. Prefer small coherent modules, not speculative abstractions. Document unavoidable deviations as ADRs before proceeding; do not silently alter accepted product constraints.
Use versioned bundled JSON as source of truth; do not duplicate thresholds/profile data in source. No remote config. Validate schema and defaults; reject unsafe config. Keep DB migrations explicit, non-destructive; inject clocks/IDs/dispatchers as needed.
Tests are part of each task: unit, replay, integration and instrumentation as applicable. Never mark hardware/device tests as passed unless actually run. Synthetic data is labeled.

## Workflow
1. For initial planning, use PLANS.md and prompts/01-master-plan.md; plan every phase with traceability and dependencies. Save implementation plan and execution state; planning alone changes no production code.
2. Execute tasks in dependency order after user authorizes implementation. Work in small vertical slices, not a single mega-change. Read current plan and status at each resume. Update the execution state after each task, including files, commands/results, blockers, remaining work and next task. Avoid repeating finished work.
3. Before marking a task complete, run relevant tests/build/lint/architecture checks; run broader gates at milestones. Record exact commands and results. If prerequisites unavailable, implement/test independent components and mark affected items blocked; never invent outputs. Do not downgrade test failures to warnings or disable checks to pass.
4. Keep commits coherent. Do not push, merge, publish releases, deploy or perform destructive Git operations unless expressly authorized. Preserve unrelated work. If commits are requested, use descriptive messages and no secrets.
5. Escalate only consequential unresolved product/security/architecture decisions; make and document reversible implementation defaults. When a physical adapter/vehicle/phone is needed, produce exact instructions and evidence template, then continue with independent replay-based tasks. Do not claim actual on-road validation.
6. Final response for each run: completed scope, tests, limitations, next task and where state is recorded.

Definition of Done: acceptance criteria met, implementation and tests reviewed, boundaries checked, relevant checks pass, docs/state updated, no unsafe behavior or offline/privacy regression. A code-complete task with unrun required physical tests is pending verification, not done. No unsupported OEM signals or external integrations shall be implemented by guessing.

## CI-only build (owner requirement)
GitHub Actions on standard hosted Linux runners is the authoritative build/test environment; do not require the owner to install Android tooling or ADB. Local checks are optional if the agent environment already supports them. Inspect CI logs and record actual results; do not claim remote checks passed without run evidence. Implement CI in task 001, including build/test/lint/architecture/config checks, APK artifacts and manual dispatch. For installable updates, use stable application ID/versioning and a persistent owner-controlled signing key; never generate a new permanent key per run. Do not expose keys in this public repository, logs or artifacts. Untrusted PRs must never receive signing secrets. See docs/13-ci-only-build.md. The execution agent may push implementation branches only when expressly authorized; no automatic public release.
