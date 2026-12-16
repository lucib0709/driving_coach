# Telemetry and trip lifecycle
## Standard legacy OBD-II candidate signals
All availability and rates verified at runtime. Shared adapter bandwidth is limited.
| Signal | PID | Unit | Target Hz |
|---|---|---|---|
| vehicle.speed | 010D | km/h | 2–5 |
| engine.rpm | 010C | rpm | 1–3 |
| engine.load | 0104 | % | 1 |
| coolant | 0105 | °C | 0.2 |
| throttle | 0111 | % | 1–2 |
| accelerator pedal D/E/F | 0149/014A/014B | % | 1–3 |
| MAF | 0110 | g/s | 0.5–1 |
| MAP | 010B | kPa absolute | 0.5–1 |
| intake temp | 010F | °C | 0.2 |
| fuel level | 012F | % | 0.1 |
| ECU voltage | 0142 | V | 0.2 |
| oil temp | 015C | °C | 0.2 |
| fuel rate | 015E | L/h | 0.5–1 |
| fuel trims | 0106/0107 | % | 0.2 |
Throttle is not pedal position. Brake, gear, steering, ABS and DPF not universally available. Adapter voltage is not battery health. DTC reads parked only.
## Phone sensors
IMU/rotation vector 25–50 Hz target; optional GNSS position/speed/bearing/accuracy at 1 Hz. No online map lookup. Location denial does not prevent OBD recording.
Mount phone securely; estimate gravity while stationary and align forward direction with normal straight movement and speed/GNSS evidence. Invalidate after movement. Reject vertical impacts, handling and poor orientation. Grade and vibration are confounders.
Use monotonic times for analysis, UTC for display/export. Record request/response timestamps and latency; midpoint is an estimate, not ECU timestamp. Convert speed to m/s before derivative; smooth quantized speed and avoid interpolation across gaps. Prefer calibrated IMU for transients.
## Polling
One command in flight; speed/pedal > RPM > slow thermals. Adapt rates to measured throughput. Handle fragmentation, echo, prompt, multiple ECUs, timeout and error; bounded buffers, backoff and cancellation. Explicit source identity. Read allowlist only.
## Lifecycle
IDLE → CONNECTING → READY → RECORDING ↔ DEGRADED → FINALIZING → COMPLETED.
Manual parked start/end in MVP; user-started foreground service, UI independent. Continue with valid remaining sources on disconnect; mark gaps. Checkpoint periodically; recover after process termination without fabricated data. Never reconnect silently to another car. Stop polling at trip end; warn about dongle battery drain.
## Quality gates (experimental)
IMU calibrated >=20 Hz, gap <=250 ms; speed-derived events >=2 Hz, gap <=1 s and stable estimates. Low-rate speed useful for summaries only. Record source, confidence, evidence, rule version and coverage; insufficient data means unassessed.

## Background capture (P0)
The recording service owns the single polling loop, IMU/GNSS registration, fusion, detector and checkpoint writers independently of Activity/ViewModel lifecycle. Screen-off and navigation/music use must not stop them. Track per-source last sample, actual Hz, timeout/gap counters and battery/thermal status; no event spans an invalid gap. After adapter loss, use bounded backoff (candidate 1/2/4/8/15/30 s with jitter) while trip remains active; confirm same adapter and compatible vehicle identity, rediscover critical signals, reset detectors and mark gap. If identity cannot be verified sufficiently, require parked confirmation. See 09-background-recording.md.
