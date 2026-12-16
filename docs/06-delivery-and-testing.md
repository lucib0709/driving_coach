# Delivery and testing
## Vertical slices
S0 Android skeleton, ports, replay and JVM tests; build APK.
S1 Garage + ELM Classic handshake + capability screen; stationary real car connection.
S2 OBD/phone calibration, foreground recording, local storage and recovery.
S3 E01–E05/E10, quality-gated score and evidence report.
S4 history, local export/delete, basic health dashboard, localization and field validation.
S5 BLE, richer catalog, eco and offline road context.
S6 verified OEM signals; OBDeleven feasibility research. No backend planned for V1.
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
Field candidates Hyundai Santa Fe CM 2011 2.2 CRDi, Opel Astra K 2021 1.2 Turbo, Skoda Octavia IV 2020 2.0 TDI; not confirmed compatibility. Document actual engine, gearbox, ECU, adapter and rates. Normal lawful driving with secured phone; do not create dangerous maneuvers. Benchmark battery/storage/latency. Candidate precision >=90% and recall >=80% for E01–E03 high-quality traces against independent labels; not measured. Report uncertainty and false positives/hour.
