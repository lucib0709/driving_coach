# 011-validation-release — MVP verification and APK

Status: NOT_STARTED (seed; expand in master planning)
Dependencies: 004,006,007,008,009,010

## Scope
Run all regression/build/lint/boundary checks, offline permission audit, emulator/physical test matrix, field validation per profile, benchmark energy/storage, debug and local release signing instructions, release checklist.

## Acceptance
APK installs; required device/vehicle tests honestly recorded; no signing secrets; software-ready vs field-verified status separate; do not publish without approval.

## Planning checklist
Map applicable requirements/spec sections; list expected files, substeps, risks, automated and physical tests, commands, complexity and reasoning. Record actual verification in docs/implementation/EXECUTION_STATE.md. Follow AGENTS.md. Do not mark physical checks passed without evidence.

## CI-only refinement (v0.6)
Build signed APK using trusted GitHub Actions workflow once owner-controlled signing secrets exist. Document browser download/unzip/install, versionCode and matching certificate checks, checksum, upgrade preserving trips, manual tests and local redacted diagnostics export. No ADB required. No publishing or key provisioning without explicit owner authorization.
