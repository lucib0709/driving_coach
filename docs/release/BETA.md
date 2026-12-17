# Installing and evaluating the beta

Use the GitHub Actions run linked from the current execution ledger. In its Artifacts section, download the verified debug ZIP and extract `coach-debug.apk` on your Android phone. Open the APK from the Files app and allow installation from that source if Android asks. The beta targets Android 8 and later. The download can require a GitHub sign-in. Building and installing require no Android workstation tools.

GitHub runners use temporary debug keys. A later APK with a different signature cannot update an existing installation. Keep your trip data and export anything you need before opting into a fresh beta installation. Until a durable signing identity is approved, use disposable data for upgrade testing.

## First physical session

1. Park. Pair a supported Bluetooth Classic adapter in Android Settings. In Garage, add and select the correct vehicle, choose the paired adapter and confirm setup. Close the setup report before opening Trip.
2. On Trip, check that the displayed vehicle is correct. Confirm that you are parked and start. Wait for the recording status and notification before moving. If setup cannot verify a zero-speed OBD reading, check that the adapter and ignition are available while parked.
3. At a stop, check the notification and elapsed time. Stop from the notification or Trip screen. Confirm the trip appears in History with measured distance only where the data supports it.
4. In a separate parked trial, disconnect the adapter during a recording. Confirm the trip is interrupted. Reconnect the original adapter, confirm the same vehicle is parked and use the explicit resume action. Check that the retained summary excludes the unobserved interval.
5. For screen-off, background and battery work follow the H1, H2, H4, H5 and H6 procedures in [the test matrix](../implementation/TEST_MATRIX.md). Record the APK checksum and device and adapter versions with each private result. Keep vehicle identifiers and telemetry out of GitHub.

## Beta coverage

Live standard OBD and phone motion capture depend on verified support at runtime. Trip summaries and CSV export are local. Developer replay uses bundled synthetic data. Experimental speed detections depend on measured cadence and fresh data. Optional GPS uses per-trip consent. EV battery state, regeneration, OEM diagnostics, active fault-code probes, mounted-phone calibration and overall scores await their own integration or field evidence. The software run ledger and field matrix track that distinction.

A stable signed release requires an approved key and delivery destination. Enhanced vehicle access requires reviewed protocol and variant evidence. Neither gate can be established by passing an Android emulator run.
