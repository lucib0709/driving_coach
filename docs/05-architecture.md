# Architecture — single offline APK
Native Kotlin, Jetpack Compose, coroutines/Flow, Room/SQLite, foreground service, Gradle Kotlin DSL, Hilt candidate. Min SDK 26 proposed; target SDK chosen at implementation. Modular monolith; pure JVM domain/application/analytics. No Spring backend, PostgreSQL, Docker, cloud, API service or account system. Bluetooth-only V1 omits INTERNET permission. No analytics SDK, remote maps, crash upload or remote config. All assets packaged in APK.
## Modules
- :app composition root, navigation, DI
- :feature:garage, :feature:connection, :feature:trip, :feature:history, :feature:developer UI/ViewModels
- :core:domain entities/value objects/ports (JVM)
- :core:application use cases (JVM)
- :core:analytics deterministic detectors/scoring (JVM)
- :data:vehiclecatalog bundled catalog/schema validation
- :data:obd session, scheduling, decoders, generic/enhanced protocol adapters, read policy and signal provenance
- :data:sensors IMU/GNSS
- :data:storage Room and telemetry chunks
- :platform:recording foreground service, session coordinator, bounded wake-lock and recovery
- :test:replay synthetic/anonymized fixtures
Dependencies: UI -> application -> domain; infrastructure and analytics implement ports. No Android/Room/Bluetooth/Compose dependencies in domain/application. No UI -> DAO/adapter. Map DTOs at boundaries.
## Ports
VehicleTelemetrySource: connect(config)->CapabilitySnapshot, samples Flow, status StateFlow, disconnect.
PhoneTelemetrySource: start/stop/samples.
VehicleProfileRepository: resolve(selection).
TripRepository: saveCheckpoint/complete/query/delete.
EventDetector: accept(FusedSample), finish, reset.
One session owns adapters and collectors; structured concurrency, bounded buffers, explicit drop counters. UI observes immutable summarized state. Replay deterministic; inject clocks/IDs.
## Pipeline
OBD + phone sensors → normalization/quality → calibration/fusion → event engine → score/report → Compose. Profile/capabilities configure collection. Raw telemetry and events stored locally.
## Data model
vehicle, vehicle_profile_revision, adapter, local_driver, capability_snapshot; trip (IDs, UTC/monotonic origin, status, profile/rule versions, distance source, coverage); telemetry_sample (sequence, timestamp, signal/source/ECU, value/unit, quality, latency); driving_event (type, interval, peaks, evidence, confidence, rule version, optional location); event_annotation (reason/override); trip_score (dimension, nullable value, eligible exposure, explanation/version).
Room for summaries/events, benchmark batched compact raw chunks; crash-safe transactional index/checkpoint, bounded storage. Proposed raw retention 30 days configurable; summaries until deletion. Explicit local CSV/JSON exports via Android Storage Access Framework; VIN/location opt-in. Disable sensitive cloud/device-transfer backup; no automatic exports.
## Android lifecycle
Bluetooth permissions by API level (12+ SCAN/CONNECT), optional precise location. Start foreground service from visible user action with connectedDevice and location type only when appropriate; notification and required permissions. No unrestricted background starts or guarantee after force stop; test OEM power policies. No background location by default. WorkManager only deferrable local maintenance.
## Safety/security
App-private storage, no sensitive logs; Keystore if additional encryption needed. Explicit shared-driver consent. Read-only allowlist; no writes, DTC clearing, actuation, raw CAN injection, security access, routine execution or ECU programming. Adapter-local known setup only. Stop on bus anomalies. No interaction while driving. Stationary/replay testing before road collection.

## New architectural contracts
RecordingSessionCoordinator owns active trip and its lifecycle; no ViewModel or Activity owns a transport. RecordingStatus exposes active/degraded/stopped, per-source quality and checkpoint age. DiagnosticReadPolicy validates typed requests and ECU allowlists before transport, including developer mode. DiagnosticSession and RecordingSession are mutually exclusive. DeveloperSessionRepository stores bounded redacted logs and candidate evidence in app-private storage; ProfileDraftExporter emits quarantined drafts, not automatically trusted profiles. SignalRegistry separates known candidate from verified profile binding. See 08–10 for detailed requirements.
