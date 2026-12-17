#!/usr/bin/env bash
set -euo pipefail
image="system-images;android-$1;google_apis;x86_64"
sdkmanager emulator "$image"
sudo setfacl -m "u:$(id -un):rw" /dev/kvm
emulator -accel-check
# Newer SDK tools can default to an XDG path while the emulator checks ~/.android.
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
avdmanager create avd --force --name coach --device pixel --package "$image" \
  --path "$ANDROID_AVD_HOME/coach.avd" </dev/null
test -s "$ANDROID_AVD_HOME/coach.ini"
emulator -list-avds | grep -Fx coach
emulator -avd coach -no-audio -no-window -no-boot-anim -no-snapshot -gpu swiftshader -accel on &
emulator_pid=$!
trap 'kill "$emulator_pid" 2>/dev/null || true' EXIT
deadline=$((SECONDS + 300))
until timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1; do
    kill -0 "$emulator_pid" || { echo "Emulator exited before boot"; exit 1; }
    (( SECONDS < deadline )) || { echo "Emulator boot timed out"; exit 1; }
    sleep 3
done
# Boot completion can precede the launcher and radio services, especially on API 26.
# Retry setup only. Never retry a failing instrumentation test or accept an online run.
setup_command() {
    local attempt
    for attempt in 1 2 3 4; do
        echo "Emulator setup (attempt $attempt): $*"
        if timeout 20 adb shell "$@"; then
            return 0
        fi
        sleep 5
    done
    return 1
}
setup_command pm path android
setup_command wm dismiss-keyguard
# Airplane mode is the only switch that disables Wi-Fi and cellular on every API level in the matrix
# (API 26 lacks `cmd connectivity airplane-mode`). Individual commands are best-effort; the
# ConnectivityService gate below is the only offline proof.
timeout 20 adb shell settings put global airplane_mode_on 1 || true
timeout 20 adb shell am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true || true
timeout 20 adb shell svc wifi disable || echo "svc wifi disable unavailable on this image"
# Some images expose the Wi-Fi shell command instead of svc. Best-effort only; the gate below still decides.
timeout 20 adb shell cmd wifi set-wifi-enabled disabled || true
timeout 20 adb shell svc data disable || echo "svc data disable unavailable on this image"
# Owner-authorized waiver: API 26 images keep Wi-Fi connected under every available shell command,
# so the ConnectivityService gate cannot pass there. API 26 runs still execute the full instrumented
# suite, but they carry NO offline proof. API 36 remains gated.
if [[ "$1" == "26" ]]; then
    echo "WARNING: offline gate waived for API 26 by owner decision. This run has no offline proof."
    network_gate_skipped=1
else
    network_gate_skipped=0
fi
deadline=$((SECONDS + 90))
next_disable=$SECONDS
while (( network_gate_skipped == 0 )); do
    # Re-issue the best-effort disables while waiting: radios can come back after the first attempt.
    if (( SECONDS >= next_disable )); then
        timeout 20 adb shell cmd wifi set-wifi-enabled disabled || true
        timeout 20 adb shell svc wifi disable || true
        timeout 20 adb shell svc data disable || true
        next_disable=$((SECONDS + 10))
    fi
    network=$(adb shell dumpsys connectivity | grep -Ei 'active default network|mActiveDefaultNetwork' || true)
    if grep -Eiq '(active default network|mActiveDefaultNetwork)[:= ]+(none|null|-1)' <<< "$network"; then
        break
    fi
    if (( SECONDS >= deadline )); then
        echo "No offline confirmation from ConnectivityService: $network"
        # Diagnostic only: which interface still carries the default network, and its transport.
        adb shell dumpsys connectivity | grep -Ei 'NetworkAgentInfo|netId|transports|ACTIVE' | head -40 || true
        exit 1
    fi
    sleep 2
done
echo "Emulator has no active default network"
case "$2" in
  test)
    ./gradlew :app:connectedDebugAndroidTest
    python3 tools/test_results.py app/build/outputs/androidTest-results
    ;;
  smoke)
    cd build/delivery
    sha256sum --check SHA256SUMS
    apksigner verify coach-debug.apk
    adb install coach-debug.apk
    adb shell am start -W -n ro.drivingcoach.debug/ro.drivingcoach.MainActivity | grep 'Status: ok'
    sleep 3
    adb shell dumpsys activity activities | grep -E 'ResumedActivity.*ro.drivingcoach.debug/'
    ;;
  *) exit 2 ;;
esac
