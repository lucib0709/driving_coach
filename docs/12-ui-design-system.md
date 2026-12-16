# UI design system (proposed baseline)
Native Material 3 / Jetpack Compose, clean utilitarian interface, light/dark/system theme, scalable text, consistent 4/8 dp spacing, 48 dp minimum touch targets, accessible contrast and semantic labels. Use system typography and restrained color; neutral statuses with icons/text, green connected, amber degraded, red stopped/error; never rely on color alone. No brand/logo decision yet. Romanian and English string resources; no hardcoded user-facing text. Localize units/numbers/dates, retain canonical units in data. Respect system font scale and TalkBack.
## Navigation
Top-level Garage, Trip, History, Settings; vehicle health accessible from Garage/Trip; Developer Mode opt-in in Settings, hidden by default. First run: offline/privacy explanation → select car → adapter and permissions → capability screen → mount/calibrate → ready. Provide clearly labeled replay/demo mode without hardware; never mix demo and real trips.
## Screens
- Garage: saved vehicles, model/year/engine/transmission selection, adapter pairing, capability summary; unknown and unverified labels.
- Connection: connecting/ready/degraded/error, actual rate and supported/missing/unknown signals; permission recovery instructions.
- Trip: parked start/stop, active recording duration/distance/source status, quality and battery/thermal warnings if relevant; no attention-demanding charts or coaching while moving. Persistent notification; backgrounding must not stop session.
- Report: distance/time, score or insufficient coverage, separate smoothness/anticipation, event counts per eligible distance, evidence timeline, chart, 1–3 context-neutral tips, annotation. Never label necessary braking as unsafe.
- History: filter by local driver/vehicle/date; trip detail and comparable trends, export/delete.
- Health: supported engine or EV signals, units, freshness, status, no diagnosis from one data point; parked DTC snapshot if supported.
- Developer: inspector, live charts/rates, approved read tests, trace/replay, profile draft. Disable interactive diagnostics on motion/unknown stationary state and active trip.
- Settings: language/theme, location opt-in, data retention/export/delete, developer opt-in, battery/background guidance.
## Components
VehicleCard, CapabilityChip, RecordingStatus, SignalValue, CoverageIndicator, ScoreCard, EventTimeline, EvidenceChart, Empty/Error/Loading/UnsupportedState, PermissionExplanation, DestructiveConfirmation. Preview with labeled fake data; state-driven UI and unidirectional event flow. Charts provide accessible textual summaries, missing gaps visible, no invented points. Offline route trace may use local geometry without online map tiles. Keep design implementation lean for Data Collector milestone; polish later.
