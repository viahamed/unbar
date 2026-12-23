#!/usr/bin/env bash
# Runs inside the emulator (reactivecircus/android-emulator-runner script).
set -x
PKG=com.breakthebarriers.unbar.debug
adb wait-for-device
adb shell wm density 480
adb shell wm size
adb shell wm density
adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural
adb shell settings put system screen_off_timeout 1800000
adb shell svc power stayon true
adb shell input keyevent 82
adb install -r screenshots-apk/app.apk
for a in stubs/*.apk; do adb install -r "$a"; done
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG ACTIVATE_VPN allow
adb shell ip addr show wlan0 || true
adb shell getprop | grep -i dns || true
mkdir -p shots-out
timeout 100m python3 .github/screenshots/drive.py || echo "drive exited $?"
adb logcat -d -t 3000 > shots-out/logcat.txt 2>&1 || true
exit 0
