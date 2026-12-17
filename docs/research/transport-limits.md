# Adapter and enhanced vehicle limits

Reviewed 2026-12-17. Vendor product compatibility describes the hardware transport. Driving Coach support depends on its own permission, lifecycle, protocol and physical validation.

| Adapter | Evidence | Driving Coach beta |
|---|---|---|
| Bonded Bluetooth Classic ELM-compatible | Standard read allowlist and validated legacy response framing | Implemented. Confirm firmware, rates and compatibility on the exact hardware. |
| OBDLink LX and MX+ | Vendor lists Bluetooth Classic and third-party Android compatibility. [Vendor FAQ](https://www.obdlink.com/faq/) · [Compatible apps](https://www.obdlink.com/compatible-apps/) | Candidates for the existing Classic transport. Confirm per-model firmware, throughput, suspend behavior and grants in H9 before listing them as supported. |
| OBDLink CX | Vendor specifies Bluetooth LE. [CX specifications](https://www.obdlink.com/products/obdlink-cx/) | Requires documented BLE service and characteristics, lifecycle integration and H9. |
| OBDLink EX and SX | Vendor documents USB and Android OTG requirements. [Vendor support](https://support.obdlink.com/support/solutions/articles/43000733076-troubleshoot-obdlink-issues-after-using-other-obd-apps) | Requires a separately approved USB transport, consent and hardware validation. |
| OBDeleven | [Authorization review](obdeleven.md) | No integration approved. |
| Wi-Fi adapters | Require a different network transport | Outside the offline beta. |

A vehicle definition describes the vehicle the driver selected. Enhanced permissions require independent protocol and ECU evidence. For each candidate in 013.3–013.7, keep separate records for market, powertrain, variant, ECU software version, source of the definition, redistribution terms and H10 verdict. The Spring profile disables combustion-only scheduling. Battery state, usable energy, temperature and net regeneration require separately validated definitions and should stay unavailable when any required measurement is missing.
