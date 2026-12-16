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
# Network switches differ across API levels (API 26 rejects some service calls), so each
# variant is best-effort. The ConnectivityService check below is the only offline gate.
for network_command in "svc wifi disable" "cmd wifi set-wifi-enabled disabled" \
    "svc data disable" "settings put global airplane_mode_on 1"; do
    # shellcheck disable=SC2086
    timeout 20 adb shell $network_command || echo "Network command unavailable on this image: $network_command"
done
deadline=$((SECONDS + 60))
while true; do
    network=$(adb shell dumpsys connectivity | grep -Ei 'active default network|mActiveDefaultNetwork' || true)
    if grep -Eiq '(active default network|mActiveDefaultNetwork)[:= ]+(none|null|-1)' <<< "$network"; then
        break
    fi
    if (( SECONDS >= deadline )); then
        echo "No offline confirmation from ConnectivityService: $network"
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
