# Driving analytics
Experimental starting thresholds, not safety standards. Signed acceleration in vehicle frame, quality-gated continuous windows. Neutral classifications; strong deceleration is not necessarily pedal braking or bad driving.
| ID | Event | Candidate trigger |
|---|---|---|
| E01 | Strong deceleration | <= -3 m/s² for >=0.5 s, onset speed >=10 km/h; high intensity <= -4.5 |
| E02 | Rapid acceleration | >=2.5 m/s² for >=0.7 s, peak speed >=10 km/h |
| E03 | Acceleration then deceleration | >=1.5 m/s² for >=0.7 s and gain >=5 km/h, then within 5 s <=-2 m/s² for >=0.5 s and loss >=5 km/h |
| E04 | Strong cornering | abs(lateral acceleration)>=3 m/s² for >=0.7 s, speed>=15 km/h and curvature evidence |
| E05 | Speed oscillation | >=3 completed alternating cycles of >=8 km/h within 60 s |
| E06 | Abrupt jerk | abs(filtered jerk)>=5 m/s³ for >=0.3 s (P1) |
| E07 | Extended idle | ICE RPM>0 and speed<=1 km/h for >=60 s (P1) |
| E08 | Cold-engine load | vehicle-validated temperature/load duration (P1) |
| E09 | Speed limit exceedance | reliable offline road limit and speed with uncertainty, sustained >=10 s (later) |
| E10 | Deceleration cluster | >=3 E01 events in rolling 5 min; no extra scoring penalty |
E01/E02/E04 use hysteresis, candidate merge gap <=0.5 s and rearm after 1 s recovery; E03 sequence state machine, E05 reset on invalid gap/window expiry. Preserve peaks, duration, speeds, evidence, sources, confidence, rule version. No inference of tailgating, distraction or fault from speed alone. Regen, engine braking, grade, traffic and hazards are confounders. Manual annotations preserve original evidence and recalculate affected scores with audit trail.
## Score
For eligible distance D in km: R=sum(weight_i * count_i)*10/D; score=clamp(100-5*R,0,100).
Smoothness: E01/E02/E04 weight 1 each. Anticipation: E03 weight 2, E05 weight 1; overlapping E03/E05 window count once at higher weight. Overall 60% smoothness +40% anticipation only when both eligible. Cross-dimension overlap is intentional and needs validation. Require >=5 eligible km and >=80% moving-time coverage for all constituent detectors. No missing-data penalties. Exclude annotated necessary maneuvers only from affected coaching metrics. No rankings or safety guarantees. Compare like contexts, detector sets and versions.
## Eco and health
Integrate verified fuel rate over valid time; L/100 km with distance and comparable coverage. MAF estimates require validation and clear labels. Coast detection conditional on pedal/load; never recommend neutral coasting. Gear/RPM/cold load advice vehicle-specific. Warm-up, voltage, fuel trims, DPF and EV energy are health metrics, not penalties.
## Reports
Summary, coverage, events per 10/100 km, raw counts, timeline, optional GNSS trace, evidence charts and 1–3 neutral coaching tips. Example: "Four acceleration-to-deceleration sequences in 12 km. Where traffic allows, ease off earlier." No safety-critical live alerts.

## Enhanced signals (conditional; not yet scored)
Use verified brake switch/pressure to distinguish confirmed pedal braking from deceleration, accelerator pedal to distinguish requested acceleration, and validated steering/yaw/ABS/ESC/ACC/gear/wheel-speed signals as context. Report ABS/ESC intervention as an observable event, never driver fault. ACC/radar distance only where legitimate, verified and sufficiently sampled; no tailgating classification without validated relative distance/speed and context. Each enhanced rule must specify required signals, quality gates, fallback and evidence. Existing generic rules remain usable without these signals. Do not mix enhanced and generic scores silently.

## EV-specific analytics (conditional, future)
For electric vehicles disable combustion-only idle, fuel consumption, and cold-engine rules. Use verified traction/battery power with explicit sign convention and valid time integration for kWh consumed/recovered and net kWh/100 km, with distance and coverage. State whether auxiliary loads are included and distinguish net from gross consumption. Regenerative deceleration alone is not friction braking or evidence of aggression. Report SOC trend, charging state and ECU-reported SOH separately from driver score; unavailable values remain unknown.
