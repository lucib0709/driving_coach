# Vehicle profiles and compatibility
Separate VehicleDefinition (catalog ID, make/model/generation/market/year/engine code/fuel/gearbox/version), VehicleInstance (UUID, nickname, overrides, optional local VIN), AdapterInstance (transport, firmware, local identifier), CapabilitySnapshot (vehicle/adapter/protocol/ECU identity, timestamp, verified signals, rates and revision), and SignalDefinition (semantic ID, units, decoder, provenance, validity and freshness).
## Resolution
1. Select car; permit unknown engine/gearbox and generic fallback.
2. Resolve confirmed ECU variant > exact engine/market/model-year > generation > generic.
3. Merge only verified definitions; do not assume proprietary identifiers based on platform.
4. Discover protocol and standard support bitmaps (legacy Mode 01 0100, advertised continuation 0120/0140 etc.). Optional VIN via 0902; confirm mismatch while parked.
5. Probe declared readable signals conservatively; distinguish unsupported, timeout, malformed, temporarily unavailable and verified supported.
6. Gate features by runtime availability and quality. Recheck critical signals on reconnect; store immutable per-trip snapshot. Revalidate on ECU/adapter/profile changes.
## Adapters
| Adapter | Scope |
|---|---|
| ELM-compatible Classic Bluetooth SPP | MVP, generic OBD-II |
| Replay adapter | MVP, deterministic fixtures |
| BLE ELM / OBDLink STN | P1, verify GATT/firmware and throughput |
| Wi-Fi ELM | Later, separate network permission/design |
| OBDeleven | Research only; no authorized public integration verified |
No authentication bypass, arbitrary OEM probing or unsupported protocol assumptions.
## Feature gating
- Deceleration/acceleration: calibrated longitudinal IMU or sufficiently sampled speed derivative; brake switch/pedal optional.
- Accel/decel sequence: continuous longitudinal signal and speed.
- Cornering: calibrated lateral IMU, speed and curvature evidence; steering optional.
- Idle: speed and ICE RPM; stop-start state optional.
- Fuel efficiency: verified fuel rate or validated estimate, distance and coverage.
- Cold load: coolant and RPM/load, validated vehicle-specific limits.
- DPF/EV metrics: verified OEM signals only.
EV and OBDonUDS may lack legacy signals; show limited mode. Phone-only mode must have separate capability snapshot.
## Catalog
Bundle schema and starter profiles with APK. Examples are unverified catalog seeds; exact ECU/engine/gearbox must be confirmed. No downloaded catalog required. Updates only via APK in V1. Code-owned decoder registry and read allowlist; reject invalid profiles. Preserve historical revisions.

## VAG starter catalog
Skoda Octavia II (2008), Volkswagen Golf V (2009), Skoda Octavia IV (2020), Volkswagen Golf VIII (2020), Audi A4 B9 (2017, 2.0 TDI). Year is a seed selection value, not proof of model year, engine or ECU; in transition years (e.g. Golf V/VI and Golf VII/VIII) confirm actual generation. No shared ECU identifiers assumed. Older VAG and newer MQB-family variants may use different diagnostic protocols, ECU addresses, identifiers and access policies. Select actual engine code, gearbox, market and ECU part/software ID where known. Generic fallback always available if supported. Developer Mode can validate known candidates; a successful response alone does not verify semantics. See docs/08-developer-mode.md and docs/10-enhanced-obd.md.

## Electric vehicle starter catalog
Dacia Spring first generation, unveiled in 2020 and commercially available from 2021: use 2021 as the series-production catalog seed, not a confirmed individual vehicle year. Verify actual model year, motor/battery variant and ECU software. Legacy emissions PIDs may be unavailable on EVs; no assumption of standard OBD support. Show combustion-only features as not applicable; retain motion analytics when data quality permits. Candidate EV-specific signals require verified OEM bindings. See docs/10-enhanced-obd.md.
