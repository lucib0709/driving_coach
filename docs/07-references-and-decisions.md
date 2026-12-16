# Decisions and references
- ADR-01 Kotlin/Compose, pure JVM domain modules (proposed).
- ADR-02 Single APK, completely offline/local, no backend/login/cloud/runtime Internet (accepted product constraint).
- ADR-03 ELM Classic first, adapter SPI (proposed).
- ADR-04 Profile + runtime capabilities (required).
- ADR-05 Strict read-only allowlist (required).
- ADR-06 Explainable rules before ML (proposed).
- ADR-07 Versioned experimental thresholds and coverage-aware scoring (proposed).
- ADR-08 English engineering docs, Romanian/English UI (proposed).
## Open
Exact dongle and Android device; engine/ECU/market/gearbox; BLE support; offline map licensing and distribution; automatic trip detection feasibility; authorized OBDeleven SDK and licensing; empirical validation of all thresholds. Branding and Play distribution not decided. No hardware testing completed.
## References
- https://developer.android.com/develop/connectivity/bluetooth/bt-permissions
- https://developer.android.com/develop/background-work/services/fgs/service-types
- https://developer.android.com/develop/connectivity/bluetooth/ble/background
- https://developer.android.com/develop/sensors-and-location/sensors/sensors_motion
- https://developer.android.com/develop/connectivity/location
- https://obd2pid.com/pids (secondary; verify applicable SAE J1979/ISO 15031-5)
- https://obdeleven.com/obdeleven-vs-bimmercode
- https://obdeleven.com/en/obdeleven-explained-complete-buying-guide
References do not validate proprietary PID support or detection thresholds. No SDK implementation or legal audit yet.

## v0.3 decisions
- ADR-09 Background and screen-off capture required in MVP (accepted); start from visible app while parked, foreground service, ongoing notification, bounded CPU wake strategy and explicit gap handling. Auto-start of new trips remains later.
- ADR-10 Opt-in stationary Developer Mode required (accepted); typed allowlisted reads and local replay/drafts only. No raw terminal, arbitrary scanning, authentication bypass or ECU changes.
- ADR-11 Three capability levels (proposed); phone-only is P1, standard OBD is MVP, enhanced OBD engine and verified OEM data incremental; OBDLink/ELM-compatible adapters before proprietary OBDeleven.
- ADR-12 VAG seeds Octavia II 2008, Golf V 2009 and Golf VIII 2020 (accepted); engine/gearbox/ECU unspecified, no invented identifiers.
## Additional official Android references
- https://developer.android.com/develop/sensors-and-location/sensors/sensors_overview
- https://developer.android.com/reference/android/hardware/SensorManager
- https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- https://developer.android.com/develop/background-work/background-tasks/awake
- https://developer.android.com/about/versions/14/changes/fgs-types-required
- https://www.obdlink.com/developers/
Implementation and vehicle testing remain pending.

## v0.4 decisions
- ADR-13 Add Audi A4 B9 2017 2.0 TDI and Dacia Spring first-generation seeds. Spring was unveiled in 2020, with series model available in 2021; catalog uses 2021 and retains the 2020 launch note. Exact power variant, transmission and ECU are not asserted.
- ADR-14 EV-specific energy and regeneration analytics are conditional enhanced features; no combustion-only scoring for EVs.
- Official Dacia reference: https://www.dacia.ro/noutati/produs/noua-dacia-spring-revolutie-electrica.html (16 October 2020, orders announced for spring 2021). No hardware validation completed.
