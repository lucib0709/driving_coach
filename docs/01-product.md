# Product requirements
## Scope
V1 is one self-contained Android APK, installable by sideloading, with no server, accounts, Internet, cloud sync or external analytics. All profiles, data collection, rules, scoring and reports work offline. Romanian and English UI proposed.
## P0 requirements
- Garage: multiple physical vehicles and local driver nicknames; select make, model, generation, year, engine, fuel and gearbox before connecting; allow unknown values.
- Bluetooth Classic ELM327 connection; discover supported signals, show actual rates and connection status; persist capability snapshot per trip.
- Start/end while parked; mandatory foreground-service recording while screen is locked/off, app is minimized or another app is active. Reconnect same verified vehicle within the active trip; persist gaps and recover interrupted trips.
- Opt-in Developer Mode: stationary diagnostics, live signal values/rates, authorized read-only candidate validation, redacted local log and profile draft export, replay. See 08-developer-mode.md.
- Collect speed, RPM, available accelerator/load, phone IMU and optional GNSS.
- Detect strong deceleration, rapid acceleration, acceleration followed by deceleration, speed oscillation, strong cornering and repeated deceleration clusters.
- Trip report: distance, duration, speeds, event counts/rates, timeline, evidence, coverage, experimental scores and coaching suggestions.
- Local history by vehicle/driver/date; trends, annotation of hazards/traffic/false positives, local CSV/JSON export, delete trips and data.
- Vehicle dashboard: coolant temperature, RPM, load, voltage when supported; optional parked read-only DTC snapshot.
## P1
Automatic trip suggestions/start (subject to Android policy), BLE/OBDLink, phone-only mode, fuel efficiency, avoidable idling, cold-engine load, sustained RPM, gear efficiency, warm-up/voltage/fuel trim trends, route replay with offline map packs if feasible.
## Research beyond V1
Enhanced OBD engine and verified OEM brake switch/pressure, steering angle, wheel speeds, gear, ABS/ESC, DPF, hybrid/EV SOC and power. OBDeleven requires authorized SDK/API. Traffic, grade, road limits and weather only with reliable context; no runtime network dependency in V1. Cloud/fleet/leaderboards explicitly out of scope.
## UX
First run: privacy → garage → car selector → adapter picker → permissions → connect/test → capability screen → mount/calibrate phone → ready.
Returning: select saved vehicle/driver, connect and confirm identity, start. Driving: no interaction required; persistent recording notification. End: report → evidence timeline → 1–3 actionable tips → history. Vehicle capability statuses: verified, unavailable, unknown.
## Interpretation
Strong braking can be necessary; no diagnosis of distraction, intent, fault or personality. Never discourage emergency braking. No ADAS or collision prediction claims. No incentives to drive fast. Evaluate changes on comparable routes.
