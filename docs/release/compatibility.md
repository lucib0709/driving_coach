# Compatibility and known limitations

Status of the current beta line. "Verified" means checked on a GitHub-hosted Android emulator or by JVM tests. No physical device, adapter or vehicle has been tested yet.

## Platform

| Area | Status |
|---|---|
| Android 8.0 (API 26) | Emulator suite passes. No offline proof (waived by owner, ledger B41). |
| Android 16 (API 36) | Emulator suite passes with the offline gate. |
| Android 9 to 15 | Not run. Supported by the minimum SDK but unverified. |
| Physical phones | None tested. Screen-off, app-switch, vendor battery policies and wake-lock need (H1, H4, H5) are open. |
| Language | English and Romanian. Locale parity is checked for every feature module. A locale-change UI test is still open. |

## Adapters and vehicles

| Area | Status |
|---|---|
| Bluetooth Classic ELM-compatible adapters | Software path built and replay tested. No real adapter run (H1, H2). |
| BLE, USB, OBDLink-specific transport | Not supported. Gated (012.2). |
| Standard OBD-II reads | Allowlisted reads only. Support is discovered per vehicle at setup. |
| Reconnect | Needs a matching private VIN fingerprint plus protocol, firmware and speed responder. Behavior with real adapters is unverified. |
| Fault codes | Bundled synthetic replay only. Live parked fault-code reads are off: a default-off Developer Mode switch exists, but entry is refused until bench stillness calibration is supplied, and no live diagnostic request is connected in this build. |
| Enhanced OEM and EV signals | Not enabled. Each needs reviewed variant evidence (H10). |

## Analysis

| Area | Status |
|---|---|
| Events | Speed-derived E01, E02, E03, E05, E10 with experimental thresholds. E04 and phone-derived motion stay off until a mounted-phone calibration is validated (H6). |
| Source fusion | Deterministic engine. A default-off Developer Mode switch runs it in shadow on OBD speed and stores a separate distance and coverage figure for comparison. It never changes events, scores or the primary distance. GNSS is not fed: no speed-accuracy signal is recorded yet. |
| Scoring | Experimental anticipation report only. The overall score stays unassessed until lateral motion is qualified. |
| Distance | Observed OBD speed only, never bridged over gaps. |

## Distribution

The APK carries a temporary debug signature. A later build signed with a different key cannot update an installed one. There is no stable signing, no store listing and no release claim.
