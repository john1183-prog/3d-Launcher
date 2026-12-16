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
  echo "api_level=$(adb shell getprop ro.build.version.sdk | tr -d '\\r')"
  echo "release=$(adb shell getprop ro.build.version.release | tr -d '\\r')"
  echo "device=$(adb shell getprop ro.product.model | tr -d '\\r')"
  echo "gpu=$(adb shell getprop ro.hardware.egl | tr -d '\\r')"
  echo "resolution=$(adb shell wm size | tr -d '\\r')"
  echo "density=$(adb shell wm density | tr -d '\\r')"
} > "$OUT_DIR/device.txt"

# am start -W has a short internal wait that expires before this app finishes
# initializing on the heavily CPU-constrained SwiftShader CI emulator. Measure
# the actual ActivityTaskManager "Displayed" event instead of recording its
# timeout as a launch duration.
for run in 1 2 3; do
  sample="$OUT_DIR/startup-$run.txt"
  echo "=== cold-start-$run ===" | tee "$sample"
  adb shell am force-stop "$PACKAGE"
  adb logcat -c
  start_ms=$(date +%s%3N)
  adb shell am start -n "$PACKAGE/$ACTIVITY" 2>&1 | tee -a "$sample"

  displayed=""
  for attempt in $(seq 1 90); do
    displayed=$(adb logcat -d -s ActivityTaskManager:I 2>/dev/null | grep -F "Displayed $PACKAGE/$ACTIVITY" | tail -n 1 || true)
    if [ -n "$displayed" ]; then
      break
    fi
    sleep 1
  done

  if [ -z "$displayed" ]; then
    echo "ERROR: MainActivity was not reported as displayed within 90 seconds." | tee -a "$sample"
    adb logcat -d -t 4000 > "$OUT_DIR/logcat-startup-$run.txt" || true
    exit 1
  fi

  elapsed_ms=$(( $(date +%s%3N) - start_ms ))
  {
    echo "host_elapsed_to_display_ms=$elapsed_ms"
    echo "activity_displayed_event=$displayed"
  } | tee -a "$sample"

  pid=$(adb shell pidof "$PACKAGE" | tr -d '\\r' | awk '{print $1}')
  if [ -z "$pid" ]; then
    echo "ERROR: app process disappeared after ActivityTaskManager reported display." | tee -a "$sample"
    exit 1
  fi

  # /proc status is a lightweight RSS/thread snapshot and avoids the slow
  # binder-heavy dumpsys meminfo path that timed out on this emulator.
  adb shell cat "/proc/$pid/status" > "$OUT_DIR/process-status-$run.txt" || true
  adb shell cat "/proc/$pid/smaps_rollup" > "$OUT_DIR/smaps-rollup-$run.txt" 2>&1 || true

  # Frame statistics are useful when available, but should not invalidate a
  # successful launch measurement if the emulator's graphics service is slow.
  if ! timeout 20s adb shell dumpsys gfxinfo "$PACKAGE" framestats > "$OUT_DIR/framestats-$run.txt" 2>&1; then
    echo "framestats=unavailable_or_timed_out" >> "$sample"
  fi
  sleep 2
done

adb shell dumpsys thermalservice > "$OUT_DIR/thermalservice.txt" 2>&1 || true
adb shell dumpsys battery > "$OUT_DIR/battery.txt"
echo "Emulator launch and process measurements collected. These are CI baselines, not physical-device claims."
