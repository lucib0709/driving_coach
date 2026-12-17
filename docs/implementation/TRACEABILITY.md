# Requirements and evidence map

Read each row left to right from source to implementation and mandatory evidence. Numeric sources refer to the numbered specifications under `docs/`. The detail and pass conditions live in the linked task, with command codes and H protocols in [TEST_MATRIX](TEST_MATRIX.md). Every row also inherits [AGENTS.md](../../AGENTS.md), [PLANS.md](../../PLANS.md), [README](../../README.md), 05 and 11. The [ledger](EXECUTION_STATE.md) owns status. A mapping is not a test result.

## Product acceptance index

| Source obligation | Required children | Principal proof |
|---|---|---|
| Owner direction, GitHub Actions sufficient for all automation, APK generation and owner download without local tooling | 001.1, 001.5, 006.3, 011.1–011.4 | D12, B A V J R I Q L, browser path H8 |
| 01, 05, 06, 11 single offline sideload, no network, accounts, remote assets, external analytics, cloud or sensitive transfer | 001.1–001.5, 002.2, 009.3, 010.2, 011.1–011.4 | A Q L H7 H8, both variants and upgrades |
| 01, 02, 06, 07 selection, local drivers, all seeds, fallback, VIN mismatch, legacy-limited vehicles | 002.1–002.3, 003.3–003.4, 005.4, 010.1 | V R I H2, individual vehicle rows below |
| 02, 03, 05, 08, 10 transport policy, all standard signals, actual rates, unsupported adapters | 003.1–003.4, 010.1, 013.1–013.2, 013.10 | A J R H2 H3, zero forbidden bytes |
| 01, 05, 06, 08 five stationary workbench screens, fail-closed, redaction, replay, untrusted draft | 004.1–004.4, 006.3, 012.1, 013.2 | J R I Q H3 H7 H10 |
| 01, 03, 05, 06, 09 screen off, notification, wake, ownership, battery, reconnect, crash and user stops | 005.1–005.6, 006.3, 011.3 | J R I H1 H4 H5 including timed trials |
| 02, 03, 04, 06 optional GNSS, IMU, axis confidence, gap resets, source quality | 005.5, 006.1–006.3 | R H4 H6, no GNSS requirement for OBD |
| 01, 04, 06, analytics-v1 all P0 events, versioning, eligibility, scoring, hazard audit, comparable trends | 007.1–007.4, 008.1–008.3, 009.1–009.2 | V R1–R3 I H6 H7 |
| 01, 04, 05, 06, 12 dashboard, report, history, health, DTC, export, retention, privacy, deletion | 009.1–009.3, 010.1–010.3 | R I Q H2 H3 H7 |
| 01, 07, 12 onboarding, return, demo, accessibility, English and Romanian, safe coaching | 001.4, 002.3, 003.4, 004.4, 005.3, 006.3, 008.3, 009.1, 010.3 | I H1 H7 |
| 02, 04, 06, 07, 10 Spring P0 selectability, no ICE scoring, limited OBD, unknown BMS, no inferred friction | 002.3, 003.3, 007.2, 008.3, 010.1, 011.3 | R1 R4 H2 H6, positive energy metrics only in S6 |
| 06, 11 regression, safe collection, classification, field benchmarks and Actions signing | 001.5, 006.3, 011.1–011.4 | B A V J R I Q L H1–H8 |
| 01–04, 06–10 later features, E06–E09 and enhanced candidates | 012.1–012.9, 013.1–013.10 | Individual rows below, H9/H10 plus applicable MVP regressions |
| 07 ADR-01 through ADR-14, 11 decisions, workflow and unknowns | 001.1, 001.2, 006.3, 011.4, 012.4, 012.9, 013.10 | [Decision register](DECISIONS.md), state review after every task |

Cloud, fleet, leaderboard, runtime maps/downloads and server work are excluded. Wi-Fi is deferred to a separate network design outside V1. Branding and Play distribution have no release dependency. No automatic start, identifier guessing or proprietary SDK work is implied by a research row.

## Work units

| Requirement | Docs | Deliverable | Task | Checks | Field |
|---|---|---|---|---|---|
| P0-001.1 | 05 11 | Android setup, dependency integrity and reproducible sideload build | [001.1](../../tasks/001-project-bootstrap.md#t001-1) | B | none |
| P0-001.2 | 05 11 | Hexagonal boundaries, automated negative tests and style | [001.2](../../tasks/001-project-bootstrap.md#t001-2) | B A | none |
| P0-001.3 | 03 05 11 | Pure core contracts, cancellation and synthetic test doubles | [001.3](../../tasks/001-project-bootstrap.md#t001-3) | J A | none |
| P0-001.4 | 01 12 | Navigation, theme, language, accessible states and dependency injection | [001.4](../../tasks/001-project-bootstrap.md#t001-4) | J I A | none |
| P0-001.5 | 06 11 | CI, smoke, offline audit and build documentation | [001.5](../../tasks/001-project-bootstrap.md#t001-5) | B A J I Q | none |
| P0-002.1 | 02 03 04 05 11 | Nine profiles, schema and analytics single source of truth | [002.1](../../tasks/002-vehicle-catalog.md#t002-1) | V J A | none |
| P0-002.2 | 01 02 05 11 | Physical vehicles, driver and adapter instances, immutable profile revisions | [002.2](../../tasks/002-vehicle-catalog.md#t002-2) | J I A | none |
| P0-002.3 | 01 02 12 | Garage UX, unknown variants, generic fallback and Spring applicability | [002.3](../../tasks/002-vehicle-catalog.md#t002-3) | J I V | none |
| P0-003.1 | 02 05 08 10 11 | Typed read policy, adapter SPI, fail-closed ownership and safe bootstrap | [003.1](../../tasks/003-obd-connection.md#t003-1) | J R A | none |
| P0-003.2 | 02 03 05 06 | ELM session, fragmentation, protocol detection, errors and replay parity | [003.2](../../tasks/003-obd-connection.md#t003-2) | J R A | none |
| P0-003.3 | 02 03 06 10 | Standard PID inventory, adaptive polling, actual rates and per-trip capabilities | [003.3](../../tasks/003-obd-connection.md#t003-3) | J V R | H2 |
| P0-003.4 | 01 02 03 09 12 | Bluetooth SPP permissions, connection screen, safe identity and demo | [003.4](../../tasks/003-obd-connection.md#t003-4) | J R I Q | H1 H2 |
| P0-004.1 | 05 08 09 | Opt-in, stationary evidence, mutual exclusion and cancellation | [004.1](../../tasks/004-developer-mode.md#t004-1) | J R I A | H2 H3 |
| P0-004.2 | 08 12 | Connection Inspector, Live Signals and Known Read Tests | [004.2](../../tasks/004-developer-mode.md#t004-2) | J R I | H3 |
| P0-004.3 | 05 08 11 | Local trace control, replay and quarantined profile drafts | [004.3](../../tasks/004-developer-mode.md#t004-3) | J R I Q | H3 H7 |
| P0-004.4 | 06 08 12 | End-to-end Developer Mode and isolation | [004.4](../../tasks/004-developer-mode.md#t004-4) | J I R A | H3 |
| P0-005.1 | 03 05 09 11 | Bounded private storage, atomic checkpoint, explicit gaps and recovery | [005.1](../../tasks/005-telemetry-recording.md#t005-1) | J I R | H5 |
| P0-005.2 | 03 05 09 | Session state, quality, stop semantics and resource cleanup | [005.2](../../tasks/005-telemetry-recording.md#t005-2) | J R A | none |
| P0-005.3 | 01 05 09 12 | Visible start, screen-off capture, notification, wake and lifecycle | [005.3](../../tasks/005-telemetry-recording.md#t005-3) | J I Q A | H1 H4 H5 |
| P0-005.4 | 02 03 09 | Bounded reconnect, ignition loss, user stop and interrupted-session UX | [005.4](../../tasks/005-telemetry-recording.md#t005-4) | J R I | H2 H4 H5 |
| P0-005.5 | 03 05 09 | IMU, rotation vector, optional GNSS and phone quality | [005.5](../../tasks/005-telemetry-recording.md#t005-5) | J R I Q | H1 H4 H6 |
| P0-005.6 | 06 09 11 | Concurrent sources, resource bounds and Data Collector prerequisites | [005.6](../../tasks/005-telemetry-recording.md#t005-6) | J R I A Q | H4 H5 |
| P0-006.1 | 02 03 06 12 | Gravity, orientation, alignment confidence and invalidation | [006.1](../../tasks/006-sensor-fusion.md#t006-1) | J R I | H6 |
| P0-006.2 | 02 03 04 05 | Filtering, confidence, valid distance, source selection and coverage | [006.2](../../tasks/006-sensor-fusion.md#t006-2) | J R | H6 |
| P0-006.3 | 06 08 09 12 | S2 release gate, collection guide and sanitized real-data workflow | [006.3](../../tasks/006-sensor-fusion.md#t006-3) | B A V J R I Q | H1 H2 H3 H4 H5 H6 H7 |
| P0-007.1 | 03 04 05 11 | Versioned thresholds, continuous windows, evidence and reset | [007.1](../../tasks/007-event-detection.md#t007-1) | J R V A | none |
| P0-007.2 | 02 03 04 06 | Strong deceleration, rapid acceleration and strong cornering | [007.2](../../tasks/007-event-detection.md#t007-2) | J R V | none |
| P0-007.3 | 03 04 06 | Acceleration sequences, oscillations and deceleration clusters | [007.3](../../tasks/007-event-detection.md#t007-3) | J R V | none |
| P0-007.4 | 04 05 06 | Service-to-report pipeline, recovery parity and neutral evidence | [007.4](../../tasks/007-event-detection.md#t007-4) | J R I A | H6 |
| P0-008.1 | 03 04 06 | Configurable experimental scoring, overlap and missingness | [008.1](../../tasks/008-driving-score.md#t008-1) | J V R | none |
| P0-008.2 | 01 04 05 06 | Hazards, traffic, corrections, score revisions and immutable evidence | [008.2](../../tasks/008-driving-score.md#t008-2) | J R I | none |
| P0-008.3 | 01 04 12 | Retrospective coaching, comparable scores and safe language | [008.3](../../tasks/008-driving-score.md#t008-3) | J R A | none |
| P0-009.1 | 01 04 12 | Parked controls, accessible report, timeline, charts and annotation | [009.1](../../tasks/009-trip-dashboard-history.md#t009-1) | J R I | H7 |
| P0-009.2 | 01 04 05 12 | Vehicle, local driver and date filters, history and trends | [009.2](../../tasks/009-trip-dashboard-history.md#t009-2) | J R I | none |
| P0-009.3 | 01 05 06 11 12 | Explicit private CSV/JSON export, revocation and cascading deletion | [009.3](../../tasks/009-trip-dashboard-history.md#t009-3) | J I Q R | H7 |
| P0-010.1 | 01 02 03 04 05 12 | Health, freshness, powertrain applicability and optional fault codes | [010.1](../../tasks/010-vehicle-health-settings.md#t010-1) | J R I Q | H2 H3 |
| P0-010.2 | 01 05 08 09 11 12 | Local preferences, retention, permissions, theme and language | [010.2](../../tasks/010-vehicle-health-settings.md#t010-2) | J I Q | H7 |
| P0-010.3 | 01 06 11 12 | All screens, safe copy, accessibility, offline demo and end-to-end UX | [010.3](../../tasks/010-vehicle-health-settings.md#t010-3) | J I A Q | H7 |
| P0-011.1 | 05 06 11 | Full regression, privacy, reproducible unsigned and debug builds | [011.1](../../tasks/011-validation-release.md#t011-1) | B A V J R I Q L | none |
| P0-011.2 | 01 05 06 11 | Local signing, install verification, upgrade and rollback limits | [011.2](../../tasks/011-validation-release.md#t011-2) | L Q I | H8 |
| P0-011.3 | 02 03 06 08 09 10 | Physical reliability, compatibility, benchmarks and independent labels | [011.3](../../tasks/011-validation-release.md#t011-3) | B R I Q L | H1 H2 H3 H4 H5 H6 H7 H8 |
| P0-011.4 | 01 06 07 11 | Final evidence, release classification and handover | [011.4](../../tasks/011-validation-release.md#t011-4) | A V J R I Q L | H8 |
| S5-012.1 | 02 06 08 | S5 richer catalog, quarantined offline review and APK updates | [012.1](../../tasks/012-p1-features.md#t012-1) | V J R I Q | H2 H3 |
| S5-012.2 | 01 02 06 10 | BLE GATT, STN adapter support and throughput | [012.2](../../tasks/012-p1-features.md#t012-2) | J R I A Q | H1 H2 H4 H5 H9 |
| S5-012.3 | 01 02 09 10 | Level 1 phone-only capability snapshot and lawful foreground capture | [012.3](../../tasks/012-p1-features.md#t012-3) | J R I Q | H1 H4 H5 H6 H9 |
| S5-012.4 | 01 07 09 | Android-policy-gated suggestions, optional automation and stop respect | [012.4](../../tasks/012-p1-features.md#t012-4) | J I Q A | H1 H5 H9 |
| S5-012.5 | 01 02 04 06 | Fuel integration, estimates, coverage and conditional coast | [012.5](../../tasks/012-p1-features.md#t012-5) | J V R I | H2 H6 H9 |
| S5-012.6 | 04 06 | Experimental jerk with validated filtering | [012.6](../../tasks/012-p1-features.md#t012-6) | J V R | H6 H9 |
| S5-012.7 | 01 02 04 | Extended idle, E08 cold load, sustained RPM and gear efficiency | [012.7](../../tasks/012-p1-features.md#t012-7) | V J R I | H2 H6 H9 |
| S5-012.8 | 01 04 | Warm-up, voltage and fuel trim history | [012.8](../../tasks/012-p1-features.md#t012-8) | J R I | H2 H9 |
| S5-012.9 | 01 04 06 07 12 | Offline geometry, map licensing, E09, traffic, grade and weather research | [012.9](../../tasks/012-p1-features.md#t012-9) | J I V R Q | H7 H9 |
| S6-013.1 | 02 05 08 10 | Level 3 read-only UDS or legacy SPI and authorization | [013.1](../../tasks/013-enhanced-oem.md#t013-1) | J V R A Q | H10 |
| S6-013.2 | 02 08 10 | Candidate read review, stationary evidence and dynamic validation | [013.2](../../tasks/013-enhanced-oem.md#t013-2) | J V R I A | H3 H10 |
| S6-013.3 | 02 07 10 | Octavia II 2008 and Golf V 2009 legacy variants | [013.3](../../tasks/013-enhanced-oem.md#t013-3) | V J R | H2 H10 |
| S6-013.4 | 02 07 10 | Octavia IV 2020 and Golf VIII 2020 gateways | [013.4](../../tasks/013-enhanced-oem.md#t013-4) | V J R | H2 H10 |
| S6-013.5 | 02 07 10 | 2017 2.0 TDI variant, DPF and ACC prerequisites | [013.5](../../tasks/013-enhanced-oem.md#t013-5) | V J R | H2 H10 |
| S6-013.6 | 01 02 06 10 | Santa Fe CM 2011 2.2 CRDi and Astra K 2021 1.2 Turbo | [013.6](../../tasks/013-enhanced-oem.md#t013-6) | V J R | H2 H10 |
| S6-013.7 | 02 04 06 07 10 | Spring I series 2021, Renault/Dacia family and conditional hybrid bindings | [013.7](../../tasks/013-enhanced-oem.md#t013-7) | V J R I | H2 H10 |
| S6-013.8 | 04 06 10 | Signed integration, gross/net consumption, SOC, charging and SOH | [013.8](../../tasks/013-enhanced-oem.md#t013-8) | J R V I | H6 H10 |
| S6-013.9 | 04 10 | Pedal, brake, steering, yaw, wheel, ABS/ESC, gear, DPF, ACC and radar context | [013.9](../../tasks/013-enhanced-oem.md#t013-9) | J R V I | H6 H10 |
| S6-013.10 | 02 07 10 | Research disposition for proprietary adapters and Wi-Fi | [013.10](../../tasks/013-enhanced-oem.md#t013-10) | Q A | none |
## Vehicle trace rows

All rows require 002.1–002.3, 003.3–003.4, 005.4, 010.1 and 011.3 with V, R, I and H2. Initial support is unverified. No OEM definition is supplied. Exercise unknown variants, selection, runtime discovery, reconnection and limited behavior independently. Cross-variant negative fixtures must reject every other seed. A verified unsupported or limited result is useful evidence and grants no enhanced capability. An absent vehicle is untested.

| Bundled JSON stem | Specific checks | Extra gated work |
|---|---|---|
| generic-obd2 | No year, powertrain or ECU assumed. Fallback on every reachable adapter | Standard reads only |
| hyundai-santa-fe-cm-2011-22-crdi | Confirm diesel variant, engine code and transmission | 013.6, 013.9 |
| opel-astra-k-2021-12-turbo | Confirm petrol variant and market | 013.6, 013.9 |
| skoda-octavia-ii-2008 | Unknown engine, separate legacy evidence | 013.3, 013.9 |
| volkswagen-golf-v-2009 | Confirm V versus VI transition and actual variant | 013.3, 013.9 |
| skoda-octavia-iv-2020-20-tdi | Confirm variant, gateway limits and market | 013.4, 013.9 |
| volkswagen-golf-viii-2020 | Confirm VII versus VIII transition, no shared identifiers | 013.4, 013.9 |
| audi-a4-b9-2017-20-tdi | Separate power/gearbox variant and software | 013.5, 013.9 |
| dacia-spring-i-2021 | 2020 introduction, 2021 series seed. Motor, battery, ECU unknown. No ICE, test missing legacy signals | 013.7, 013.8, 013.9 |

## Repeatable plan consistency check

From repository root, run the following Python 3 block as part of the future Actions documentation check. It requires only the standard library. The ID order itself proves acyclicity when every edge points backward. The release ancestry check catches orphaned MVP tasks. Review semantic coverage against docs/01–12 separately.
```python
from pathlib import Path
import json, re
p = Path("docs/implementation")
read = lambda file: file.read_text(encoding="utf-8")
index = read(Path("tasks/README.md"))
trace = read(p / "TRACEABILITY.md")
state = read(p / "EXECUTION_STATE.md")
matrix = read(p / "TEST_MATRIX.md")
files = sorted(Path("tasks").glob("[0-9]*.md"))
assert [f.name[:3] for f in files] == [f"{i:03}" for i in range(1,14)]
codes = set(re.findall(r"^### ([A-Z]) ·", matrix, re.M))
hardware = set(re.findall(r"^\| (H\d+) \|", matrix, re.M))
seen, ancestors, docs = {}, {}, set()
for file in files:
    text = read(file)
    seed = file.name[:3]
    assert re.search(r"^Dependencies: .+", text, re.M)
    blocks = re.split(r"^## (?=\d{3}\.\d+ )", text, flags=re.M)[1:]
    assert blocks
    for block in blocks:
        task, title = block.splitlines()[0].split(" ", 1)
        assert task[:3] == seed and task not in seen
        deps, size, effort = re.search(
            r"\*\*Depends on\*\* (.+?) · \*\*Complexity\*\* ([SML]) · \*\*Reasoning\*\* (medium|high)", block
        ).groups()
        direct = [] if deps == "-" else deps.split()
        assert set(direct) <= seen.keys(), (task, direct)
        ancestors[task] = set(direct).union(*(ancestors[x] for x in direct))
        assert direct or task == "001.1"
        assert all(re.search(r"\*\*" + k + r"\*\* .+", block)
                   for k in ("Expected modules and files", "Acceptance", "Risk"))
        assert re.search(r"^1\. .+\n2\. .+", block, re.M)
        checks = re.search(r"\*\*Automated\*\* `([A-Z ]+)` — .+", block).group(1)
        field = re.search(r"\*\*Physical\*\* ([^<\n]+)", block).group(1)
        assert set(checks.split()) <= codes
        assert field == "none" or set(field.split()) <= hardware
        link = file.name + "#t" + task.replace(".", "-")
        assert f"| [{task}]({link}) | {title} | {deps} | {size} {effort} | {field} |" in index
        label = "P0" if int(seed) <= 11 else "S5" if seed == "012" else "S6"
        rows = [r for r in trace.splitlines() if r.startswith(f"| {label}-{task} |")]
        assert len(rows) == 1 and rows[0].endswith(
            f"| [{task}](../../tasks/{link}) | {checks} | {field} |")
        docs.update(rows[0].split("|")[2].split())
        assert len([r for r in state.splitlines() if r.startswith(f"| {task} |")
                    and f"| {field} |" in r]) == 1
        seen[task] = direct
assert list(seen) == re.findall(r"^\| \[(\d{3}\.\d+)\]", index, re.M)
assert list(seen) == re.findall(r"^\| (?:P0|S5|S6)-(\d{3}\.\d+) ", trace, re.M)
assert list(seen) == re.findall(r"^\| (\d{3}\.\d+) \|", state, re.M)
assert docs == {f"{i:02}" for i in range(1,13)}
for task in seen:
    if task < "012":
        assert task == "011.4" or task in ancestors["011.4"]
    else:
        assert "011.1" in ancestors[task]
for file in files + [Path("tasks/README.md"), *p.glob("*.md")]:
    prose = re.sub(r"```.*?```", "", read(file), flags=re.S)
    for ref in re.findall(r"\[[^\]\n]*\]\(([^)\n]+)\)", prose):
        if ref.startswith("https://"):
            continue
        path, _, anchor = ref.partition("#")
        target = file.parent / path
        assert target.is_file() and (not anchor or f'id="{anchor}"' in read(target)), ref
profiles = [f for f in Path("vehicle-profiles").glob("*.json") if f.name != "profile.schema.json"]
assert len(profiles) == 9
for file in profiles:
    assert json.loads(read(file))["id"] == file.stem and f"| {file.stem} |" in trace
print(len(seen), "tasks,", sum(map(len, seen.values())), "edges, plan checks passed")
```

## Beta execution evidence

| Requirements | Implemented path | Evidence and remaining conditions |
|---|---|---|
| P0-003.3, P0-003.4, P0-005.2, P0-005.3 | Standard discovery, bonded setup, exclusive foreground capture and crash-safe journal | B51–B58. Live compatibility and screen-off behavior require H1–H5. |
| P0-005.4, P0-005.5 | Interrupted-trip summary, explicit parked resume, raw phone motion and optional GPS | B58–B59. Unattended reconnect requires positive vehicle identity under approved policy. H2, H4–H6 are open. |
| P0-006.2, P0-007.4, P0-008.1, P0-008.3 | Quality-gated speed estimates, recorded event evidence and conservative anticipation report | B58–B59. Mount calibration, lateral coverage, complete scores, annotations and physical labels remain open. |
| P0-004.2–004.4, P0-010.1 | Synthetic replay and standard stored-code decoding, historic health availability | B59. D05 admission, active read workbench, live trace validation and H3 remain open. |
| P0-009.1–009.3, P0-010.2 | Trip history, private summaries, local CSV, closed-trip deletion, configurable raw retention and persisted theme | B58–B59. Full reporting, comparable score statistics and H7 remain open. |
| P0-011, P1-012, P1-013 | Actions beta APK, conservative standard EV applicability and disabled unreviewed enhanced reads | Stable signed release, field qualification, enhanced definitions, ECU/variant evidence and adapter compatibility are separate gates. |
