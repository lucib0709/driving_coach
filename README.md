# Driving Coach

Status: specification draft v0.6 | 2026-12-16

Native Android driving coach using read-only OBD-II and phone sensors to explain driving patterns, efficiency and vehicle health. **V1 is a single self-contained APK, entirely local and offline.** No server, backend, cloud, account, login, telemetry uploads, or runtime Internet dependency. All data, vehicle profiles, rules, analytics and reports reside on the device. The first implementation slice is an offline catalog and UI preview. Recording, diagnostics and scoring are pending.

## Documentation

| File | Purpose |
|---|---|
| [Product](docs/01-product.md) | Vision, scope, features and user flows |
| [Vehicle profiles](docs/02-vehicle-profiles.md) | Vehicle selection, capability discovery and adapters |
| [Telemetry](docs/03-telemetry.md) | Signals, collection, calibration and session lifecycle |
| [Analytics](docs/04-driving-analytics.md) | Detection rules, scoring and feedback |
| [Architecture](docs/05-architecture.md) | Android architecture, storage and privacy |
| [Delivery and testing](docs/06-delivery-and-testing.md) | Vertical slices and acceptance criteria |
| [Decisions and references](docs/07-references-and-decisions.md) | ADRs, assumptions, sources |
| [Developer Mode](docs/08-developer-mode.md) | Stationary signal exploration, logging and profile validation |
| [Background recording](docs/09-background-recording.md) | Screen-off reliability, lifecycle, reconnect and power |
| [Enhanced OBD](docs/10-enhanced-obd.md) | Capability levels and VAG/EV validation roadmap |
| [Vehicle profile schema](vehicle-profiles/profile.schema.json) | Machine-readable starter profiles |
| [Analytics configuration](config/analytics-v1.json) | Experimental versioned defaults |

## Build and installation

GitHub Actions is the primary and sufficient Android build environment. No Android Studio, local JDK, SDK, Gradle or ADB installation is required for the owner. Use hosted CI to build/test and download the signed APK to a physical Android phone. See [CI-only build and signing](docs/13-ci-only-build.md). See [build checks and phone installation](docs/build.md) for the disposable debug APK workflow and stable signing plan.

## Implementation workflow

- [AGENTS.md](AGENTS.md): mandatory agent and engineering rules.
- [PLANS.md](PLANS.md): full roadmap and execution contract.
- [Coding standards](docs/11-coding-standards.md) and [UI design system](docs/12-ui-design-system.md).
- [Implementation backlog](tasks/README.md): 61 work units under 13 seed tasks.
- [Master planning prompt](prompts/01-master-plan.md) then [execution prompt](prompts/02-execute-plan.md). See the [approved plan](docs/implementation/MASTER_PLAN.md) and [execution ledger](docs/implementation/EXECUTION_STATE.md).

## Principles

- Vehicle selection identifies candidate signals; actual capability discovery enables features.
- Missing data is never zero and must not penalize the driver.
- Detect observable patterns, not mental states or fault. Necessary emergency braking is not bad driving.
- Fuse calibrated phone IMU, OBD and optional GNSS with explicit confidence.
- Strictly read-only vehicle access; no coding, actuator control, DTC clearing, security bypass or arbitrary requests.
- No interaction required while driving; retrospective coaching. Background and screen-off recording are mandatory P0 requirements.
- Developer Mode is local, opt-in and stationary-only; it cannot bypass the read allowlist.
- No runtime network permission for the Bluetooth-only MVP. No cloud backup of sensitive records. Explicit local exports only.
- Profile and rule updates ship with APK releases; optional offline map data can be evaluated after MVP.

Engineering documentation is in English; Romanian and English are proposed UI languages. The initial adapter is ELM-compatible Bluetooth Classic. OBDeleven is research only pending an authorized integration.

