#!/usr/bin/env bash
set -euo pipefail

PACKAGE="com.aistudio.atrium.vkmqrx"
ACTIVITY="com.example.MainActivity"
OUT_DIR="build-validation/emulator"
mkdir -p "$OUT_DIR"

adb wait-for-device
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -f "$APK_PATH" ]; then
  echo "Expected debug APK is missing: $APK_PATH" >&2
  exit 1
fi
adb install -r "$APK_PATH"
adb shell input keyevent 82 >/dev/null 2>&1 || true
{
  echo "commit=${GITHUB_SHA:-unknown}"
  echo "api_level=$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
  echo "release=$(adb shell getprop ro.build.version.release | tr -d '\r')"
  echo "device=$(adb shell getprop ro.product.model | tr -d '\r')"
  echo "gpu=$(adb shell getprop ro.hardware.egl | tr -d '\r')"
  echo "resolution=$(adb shell wm size | tr -d '\r')"
  echo "density=$(adb shell wm density | tr -d '\r')"
} > "$OUT_DIR/device.txt"

for run in 1 2 3 4 5; do
  echo "=== cold-start-$run ===" | tee "$OUT_DIR/startup-$run.txt"
  adb shell am force-stop "$PACKAGE"
  adb shell am start -W -n "$PACKAGE/$ACTIVITY" 2>&1 | tee -a "$OUT_DIR/startup-$run.txt"
  sleep 4
  adb shell dumpsys meminfo "$PACKAGE" > "$OUT_DIR/meminfo-$run.txt"
  adb shell dumpsys gfxinfo "$PACKAGE" framestats > "$OUT_DIR/framestats-$run.txt"
done

adb shell dumpsys thermalservice > "$OUT_DIR/thermalservice.txt" 2>&1 || true
adb shell dumpsys battery > "$OUT_DIR/battery.txt"
echo "Emulator measurements collected. These are CI baselines, not physical-device claims."
