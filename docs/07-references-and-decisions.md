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
