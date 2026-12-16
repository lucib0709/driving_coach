# Seed backlog

Expand these tasks during master planning. Stable IDs are dependency anchors; split large tasks into child IDs rather than silently dropping scope.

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
