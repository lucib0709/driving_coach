# Delivery and testing
## Vertical slices
S0 Android skeleton, ports, replay and JVM tests; build APK.
S1 Garage + ELM Classic handshake + capability screen + stationary Developer Mode MVP (standard reads, rates, redacted trace/replay/export).
S2 OBD/phone calibration, background/screen-off recording, reconnection, local storage and recovery; release gate before S3.
S3 E01–E05/E10, quality-gated score and evidence report.
S4 history, local export/delete, basic health dashboard, localization and field validation.
S5 BLE, richer catalog, eco and offline road context.
S6 verified OEM signals and Developer Mode candidate validation; OBDeleven feasibility research. No backend planned for V1.
## Acceptance
- Unknown engine falls back to generic; conflicting VIN requires parked confirmation.
- Unsupported PIDs not repeatedly polled; timeout/degraded status visible, no fake zeros.
- Calibrated 25 Hz trace -3.5 m/s² for 0.8 s at 40 km/h yields one E01; 0.2 s impulse yields none.
- +2 m/s² for 1.2 s, gain 8 km/h, then within 3 s -2.5 m/s² for 1 s, loss >=5 km/h yields E03; outside 5 s none.
- Phone movement invalidates IMU; score absent below 5 eligible km or 80% coverage.
- Hazard annotation preserves evidence and audit trail.
- Location denied still permits OBD; GNSS-dependent results unassessed.
- Process termination recovers checkpoint with gaps; deletion cascades to samples/events/annotations.
- Invalid profiles/unknown decoders/write services rejected; unsupported proprietary adapter clearly labeled.
- Fresh install, vehicle selection, connection, recording, scoring, history and export all work with Internet unavailable (Bluetooth enabled); no INTERNET permission, no traffic to external services; APK includes profiles/config.
- Screen-off recording, permission revocation, disconnect and battery restrictions tested. No claim of recording when service fails.
## Tests
Unit decoding, fragmentation, multi-ECU, units, clock/order, calibration, hysteresis, score/missingness. Property tests nonnegative distance, bounded score, no duplicate IDs, no events across invalid gaps. Golden replay steady speed, normal stop, hard deceleration, oscillation, hill, pothole, tight curve, phone moved, GPS loss, ELM latency/drop, stop-start and regen. Room migration and export/delete integration.
Field candidates Hyundai Santa Fe CM 2011 2.2 CRDi, Opel Astra K 2021 1.2 Turbo, Skoda Octavia IV 2020 2.0 TDI, Skoda Octavia II 2008, Volkswagen Golf V 2009, Volkswagen Golf VIII 2020, Audi A4 B9 2017 2.0 TDI, Dacia Spring first generation (2021 series model, presented 2020); not confirmed compatibility. Document actual engine, gearbox, ECU, adapter and rates. Normal lawful driving with secured phone; do not create dangerous maneuvers. Benchmark battery/storage/latency. Candidate precision >=90% and recall >=80% for E01–E03 high-quality traces against independent labels; not measured. Report uncertainty and false positives/hour.

## Additional P0 release gates
- On supported physical Android phones, a 60-minute screen-off trip and a 30-minute trip switching between navigation/music and Driving Coach keep the same session, with continuous storage and measured coverage. Repeat with battery saver, lock/unlock, task swipe, Bluetooth interruption and permission revocation; record device/OS settings and degradation rather than claim universal reliability.
- Compare screen-on/off rates using identical replay or stationary bench input; report gaps, latency, CPU, battery %/hour, storage MB/hour, temperature. Candidate target >=95% expected samples per available source with no unexplained gap >5 s on reference devices; detector-specific quality gates still apply.
- When OS stops the app/force stop/reboot, previous checkpoints survive; app never reports recording without a live service. No automatic reboot/force-stop resurrection.
- Developer Mode cannot run during trip, when motion is detected or stationary state cannot be established; fail closed. Read allowlist enforced at transport boundary; arbitrary hex, write/actuation/security services and unknown ECU targets rejected even with crafted input. Mock negative responses, unsupported identifiers, timeouts and logging caps.
- Catalog displays all five VAG seeds distinctly; unknown engines use generic discovery; no OEM feature enabled from generation/year alone. Validate separately per ECU variant.
- All new features work offline. No Internet permission, accounts, remote log upload or runtime profile downloads.

## EV acceptance candidates
Spring profile is selectable; no ICE idle/RPM/fuel-rate/cold-engine penalties for an electric vehicle. Missing BMS signals are unknown, not zero. Replay propulsion and regenerative braking with documented sign convention; friction braking cannot be inferred from deceleration alone. Enable EV consumption, SOC and charging metrics only with verified data and sufficient coverage. Test limited OBD availability without fake values. These are future implementation tests, not measured compatibility.

## CI-only build acceptance
Owner needs only browser access to GitHub and an Android phone. Task 001 configures hosted CI, workflow dispatch, checks and debug APK artifact; verify a real successful run. Add a separately gated trusted-branch signing job using owner-managed secrets when provisioned. Artifact includes commit/version and checksum; no sensitive logs. Verify APK install from phone and update signed with same certificate preserving Room data. Record physical tests via in-app diagnostics/export, not mandatory ADB. Do not claim APK generation until workflow actually succeeds.
