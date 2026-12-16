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
adb shell input keyevent 82
adb shell svc wifi disable
adb shell svc data disable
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
