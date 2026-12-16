#!/usr/bin/env bash
set -euo pipefail
image="system-images;android-$1;google_apis;x86_64"
sdkmanager emulator "$image"
sudo setfacl -m "u:$(id -un):rw" /dev/kvm
emulator -accel-check
echo no | avdmanager create avd --force --name coach --package "$image"
emulator -avd coach -no-audio -no-window -no-boot-anim -no-snapshot -gpu swiftshader -accel on &
trap 'adb emu kill || true' EXIT
timeout 180 adb wait-for-device
timeout 240 bash -c 'until adb shell getprop sys.boot_completed | grep -q 1; do sleep 2; done'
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
