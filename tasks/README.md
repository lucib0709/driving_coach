# Implementation backlog

Start with the [master plan](../docs/implementation/MASTER_PLAN.md) and [execution ledger](../docs/implementation/EXECUTION_STATE.md). Seed IDs are rollups. Child IDs below are the work units in one valid topological order. A dash means no prerequisites. The seed 011 software gate is 011.1. Field closure is 011.4. S5 and S6 are separate opt-in increments after that software gate. Use the [test matrix](../docs/implementation/TEST_MATRIX.md) to expand each check code.

- [001-project-bootstrap — Foundation](001-project-bootstrap.md) — depends on none
- [002-vehicle-catalog — Garage and catalog](002-vehicle-catalog.md) — depends on 001
- [003-obd-connection — OBD core](003-obd-connection.md) — depends on 001,002
- [004-developer-mode — Developer Mode](004-developer-mode.md) — depends on 003
- [005-telemetry-recording — Background recorder](005-telemetry-recording.md) — depends on 003
- [006-sensor-fusion — Sensor calibration and fusion](006-sensor-fusion.md) — depends on 005
- [007-event-detection — Detectors](007-event-detection.md) — depends on 006
- [008-driving-score — Scoring](008-driving-score.md) — depends on 007
- [009-trip-dashboard-history — Reports and history](009-trip-dashboard-history.md) — depends on 008
- [010-vehicle-health-settings — Health and settings](010-vehicle-health-settings.md) — depends on 003,009
- [011-validation-release — MVP verification and APK](011-validation-release.md) — depends on 004,006,007,008,009,010
- [012-p1-features — P1 increments](012-p1-features.md) — depends on 011
- [013-enhanced-oem — Enhanced OEM and EV](013-enhanced-oem.md) — depends on 003,004,011

| Task | Objective | Direct dependencies | Size and effort | Physical |
|---|---|---|---|---|
| [001.1](001-project-bootstrap.md#t001-1) | Pin the build and produce a first APK | - | M high | none |
| [001.2](001-project-bootstrap.md#t001-2) | Enforce the module graph | 001.1 | M high | none |
| [001.3](001-project-bootstrap.md#t001-3) | Define ports and a deterministic replay harness | 001.2 | M high | none |
| [001.4](001-project-bootstrap.md#t001-4) | Build the accessible offline shell | 001.3 | M medium | none |
| [001.5](001-project-bootstrap.md#t001-5) | Make clean verification mandatory in CI | 001.4 | M high | none |
| [002.1](002-vehicle-catalog.md#t002-1) | Compile and validate bundled catalog and rules | 001.5 | M high | none |
| [002.2](002-vehicle-catalog.md#t002-2) | Persist the local garage and consent | 002.1 | M high | none |
| [002.3](002-vehicle-catalog.md#t002-3) | Complete Garage and first-run selection | 002.2 | M medium | none |
| [003.1](003-obd-connection.md#t003-1) | Guard every transport write and session lease | 002.3 | L high | none |
| [003.2](003-obd-connection.md#t003-2) | Implement ELM framing and byte replay | 003.1 | L high | none |
| [003.3](003-obd-connection.md#t003-3) | Discover and schedule verified standard signals | 003.2 | L high | H2 |
| [003.4](003-obd-connection.md#t003-4) | Connect a paired Classic adapter and confirm identity | 003.3 | L high | H1 H2 |
| [004.1](004-developer-mode.md#t004-1) | Enforce parked diagnostic access | 003.4 | L high | H2 H3 |
| [004.2](004-developer-mode.md#t004-2) | Expose inspector, live signals and known reads | 004.1 | M high | H3 |
| [004.3](004-developer-mode.md#t004-3) | Bound, redact and replay diagnostic evidence | 004.1 | L high | H3 H7 |
| [004.4](004-developer-mode.md#t004-4) | Integrate the stationary workbench | 004.2 004.3 | S medium | H3 |
| [005.1](005-telemetry-recording.md#t005-1) | Journal raw telemetry and recover checkpoints | 003.4 | L high | H5 |
| [005.2](005-telemetry-recording.md#t005-2) | Coordinate single-owner trip lifecycle | 005.1 | L high | none |
| [005.3](005-telemetry-recording.md#t005-3) | Run capture in a foreground service | 005.2 | L high | H1 H4 H5 |
| [005.4](005-telemetry-recording.md#t005-4) | Reconnect only to the same verified vehicle | 005.3 | L high | H2 H4 H5 |
| [005.5](005-telemetry-recording.md#t005-5) | Acquire time-aligned phone streams | 005.3 | M high | H1 H4 H6 |
| [005.6](005-telemetry-recording.md#t005-6) | Verify recorder integration and exclusion | 005.4 005.5 | M high | H4 H5 |
| [006.1](006-sensor-fusion.md#t006-1) | Calibrate the vehicle frame | 005.6 | L high | H6 |
| [006.2](006-sensor-fusion.md#t006-2) | Fuse sources and measure exposure | 006.1 | L high | H6 |
| [006.3](006-sensor-fusion.md#t006-3) | Qualify the internal Data Collector APK | 006.2 004.4 | M high | H1 H2 H3 H4 H5 H6 H7 |
| [007.1](007-event-detection.md#t007-1) | Implement deterministic detector lifecycle | 006.3 | M high | none |
| [007.2](007-event-detection.md#t007-2) | Detect E01, E02 and E04 | 007.1 | M high | none |
| [007.3](007-event-detection.md#t007-3) | Detect E03, E05 and E10 | 007.2 | L high | none |
| [007.4](007-event-detection.md#t007-4) | Persist and replay event evidence | 007.3 | M high | H6 |
| [008.1](008-driving-score.md#t008-1) | Calculate eligible exposure and dimension scores | 007.4 | L high | none |
| [008.2](008-driving-score.md#t008-2) | Audit annotations and recomputation | 008.1 | M high | none |
| [008.3](008-driving-score.md#t008-3) | Produce explainable report models | 008.2 | M medium | none |
| [009.1](009-trip-dashboard-history.md#t009-1) | Finish Trip dashboard and evidence report | 008.3 | M medium | H7 |
| [009.2](009-trip-dashboard-history.md#t009-2) | Query history and comparable statistics | 009.1 | M high | none |
| [009.3](009-trip-dashboard-history.md#t009-3) | Export and erase local trip data | 009.2 | L high | H7 |
| [010.1](010-vehicle-health-settings.md#t010-1) | Show supported health and parked DTC snapshots | 009.3 003.4 | M high | H2 H3 |
| [010.2](010-vehicle-health-settings.md#t010-2) | Finish settings, privacy and retention | 010.1 | M high | H7 |
| [010.3](010-vehicle-health-settings.md#t010-3) | Audit the complete bilingual journey | 010.2 | M medium | H7 |
| [011.1](011-validation-release.md#t011-1) | Qualify a software candidate | 010.3 004.4 006.3 007.4 008.3 009.3 | M high | none |
| [011.2](011-validation-release.md#t011-2) | Generate a signed APK in protected GitHub Actions | 011.1 | M high | H8 |
| [011.3](011-validation-release.md#t011-3) | Validate reference devices and all vehicle candidates | 011.2 | L high | H1 H2 H3 H4 H5 H6 H7 H8 |
| [011.4](011-validation-release.md#t011-4) | Close the MVP release gate | 011.3 | S high | H8 |
| [012.1](012-p1-features.md#t012-1) | Extend the offline catalog and review draft imports | 011.1 | M high | H2 H3 |
| [012.2](012-p1-features.md#t012-2) | Qualify BLE ELM and OBDLink transport | 011.1 | L high | H1 H2 H4 H5 H9 |
| [012.3](012-p1-features.md#t012-3) | Add a legitimate phone-only mode | 011.1 | L high | H1 H4 H5 H6 H9 |
| [012.4](012-p1-features.md#t012-4) | Evaluate trip suggestions and automatic start separately | 011.1 | M high | H1 H5 H9 |
| [012.5](012-p1-features.md#t012-5) | Implement verified fuel and coast metrics | 011.1 | M high | H2 H6 H9 |
| [012.6](012-p1-features.md#t012-6) | Add E06 filtered jerk | 011.1 | M high | H6 H9 |
| [012.7](012-p1-features.md#t012-7) | Measure E07 and engine efficiency context | 011.1 | L high | H2 H6 H9 |
| [012.8](012-p1-features.md#t012-8) | Track longitudinal health trends | 011.1 | M medium | H2 H9 |
| [012.9](012-p1-features.md#t012-9) | Replay routes and gate offline road context | 011.1 | L high | H7 H9 |
| [013.1](013-enhanced-oem.md#t013-1) | Introduce reviewed enhanced protocols and registry | 011.1 003.4 004.4 | L high | H10 |
| [013.2](013-enhanced-oem.md#t013-2) | Validate approved candidates without automatic promotion | 013.1 | L high | H3 H10 |
| [013.3](013-enhanced-oem.md#t013-3) | Qualify older VAG variants individually | 013.2 | L high | H2 H10 |
| [013.4](013-enhanced-oem.md#t013-4) | Qualify newer VAG variants individually | 013.2 | L high | H2 H10 |
| [013.5](013-enhanced-oem.md#t013-5) | Qualify Audi A4 B9 separately | 013.2 | L high | H2 H10 |
| [013.6](013-enhanced-oem.md#t013-6) | Qualify Hyundai and Opel independently | 013.2 | L high | H2 H10 |
| [013.7](013-enhanced-oem.md#t013-7) | Qualify Spring and other electrified variants | 013.2 | L high | H2 H10 |
| [013.8](013-enhanced-oem.md#t013-8) | Report EV energy, regeneration and health | 013.7 | L high | H6 H10 |
| [013.9](013-enhanced-oem.md#t013-9) | Add verified driving and health context | 013.2 | L high | H6 H10 |
| [013.10](013-enhanced-oem.md#t013-10) | Evaluate OBDeleven authorization only | 011.1 | S high | none |
