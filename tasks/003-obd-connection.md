# 003-obd-connection — OBD core

Status: NOT_STARTED (seed; expand in master planning)
Dependencies: 001,002

## Scope
Implement typed read policy, Classic Bluetooth SPP adapter, ELM session/timeout/framing, standard PID discovery and decoders, adaptive poll scheduler, fake/replay adapter. Permission and connection UI.

## Acceptance
Supported/unsupported PIDs distinct; no unauthorized request crosses boundary; deterministic tests for fragmented/error/multi-ECU responses; stationary physical test pending if hardware unavailable.

## Planning checklist
Map applicable requirements/spec sections; list expected files, substeps, risks, automated and physical tests, commands, complexity and reasoning. Record actual verification in docs/implementation/EXECUTION_STATE.md. Follow AGENTS.md. Do not mark physical checks passed without evidence.
