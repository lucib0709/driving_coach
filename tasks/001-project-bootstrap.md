# 001-project-bootstrap — Foundation

Status: NOT_STARTED (seed; expand in master planning)
Dependencies: none

## Scope
Create reproducible native Android Gradle project, modules, Compose shell, DI choice, JVM tests, lint, architecture checks, local build docs and CI. Verify SDK/JDK/AGP compatibility. Pin dependencies. No runtime network permission.

## Acceptance
Debug APK builds; architecture checks reject forbidden dependencies; basic UI and JVM smoke test pass; actual commands documented.

## Planning checklist
Map applicable requirements/spec sections; list expected files, substeps, risks, automated and physical tests, commands, complexity and reasoning. Record actual verification in docs/implementation/EXECUTION_STATE.md. Follow AGENTS.md. Do not mark physical checks passed without evidence.

## CI-only refinement (v0.6)
Deliver working GitHub-hosted CI for push, PR and workflow_dispatch; pin compatible toolchain and action revisions, compile/test/lint/architecture/schema checks, upload debug APK and evidence. No owner-side Android SDK installation. Design trusted-branch persistent signing workflow and owner-controlled one-time key setup; do not commit keys or expose them to PRs. Verify actual CI run if authorized to push and inspect runs. Initial ephemeral debug APK is allowed only as clearly labeled first-install/test artifact.
