#!/usr/bin/env bash
set -euo pipefail

echo "Checking emulator and package manager health before instrumentation"
adb wait-for-device

for attempt in 1 2 3; do
  if adb shell 'test "$(getprop sys.boot_completed)" = "1"' && adb shell cmd package list packages >/dev/null; then
    echo "Emulator package manager is responsive"
    break
  fi

  if [ "$attempt" -eq 3 ]; then
    echo "Emulator failed package-manager health checks" >&2
    adb logcat -d -t 1500 >&2 || true
    exit 1
  fi

  echo "Emulator health check failed; rebooting (attempt $attempt/3)"
  adb reboot || true
  sleep 10
  adb wait-for-device
  sleep 20
done

./gradlew :app:connectedDebugAndroidTest --no-daemon --no-configuration-cache --max-workers=1 --console=plain
bash .github/scripts/collect-emulator-metrics.sh
