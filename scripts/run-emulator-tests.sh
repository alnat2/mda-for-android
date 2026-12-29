#!/usr/bin/env bash
set -euo pipefail

PROJECT_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$PROJECT_ROOT"

if [[ -z "${ADB_SERVER_SOCKET:-}" ]]; then
  for sock in "" "tcp:192.168.0.225:5037" "tcp:192.168.64.1:5037" "tcp:192.168.0.201:5037"; do
    if [[ -z "$sock" ]]; then
      if adb devices 2>/dev/null | grep -qE '[[:space:]]device([[:space:]]|$)'; then break; fi
    else
      if ADB_SERVER_SOCKET="$sock" adb devices 2>/dev/null | grep -qE '[[:space:]]device([[:space:]]|$)'; then
        export ADB_SERVER_SOCKET="$sock"
        break
      fi
    fi
  done
fi

DEVICE_SERIAL="${ANDROID_SERIAL:-}"
if [[ -z "$DEVICE_SERIAL" ]]; then
  DEVICE_SERIAL="$(adb devices 2>/dev/null | tr -d '\r' | awk '$2 == "device" {print $1; exit}')"
fi
if [[ -z "$DEVICE_SERIAL" ]]; then
  echo "ERROR: No Android emulator/device connected. Set ADB_SERVER_SOCKET." >&2
  exit 1
fi

echo "Using ADB_SERVER_SOCKET=${ADB_SERVER_SOCKET:-local} device=$DEVICE_SERIAL"

./gradlew assembleDebug assembleDebugAndroidTest

adb -s "$DEVICE_SERIAL" install -r -t app/build/outputs/apk/debug/app-debug.apk
adb -s "$DEVICE_SERIAL" install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

RUNNER="$(adb -s "$DEVICE_SERIAL" shell pm list instrumentation 2>/dev/null | tr -d '\r' | sed -nE 's/^instrumentation:([^ ]+).*target=com\.mda\.app\.test.*/\1/p' | head -n 1)"
if [[ -z "$RUNNER" ]]; then
  RUNNER="com.mda.app.test.test/androidx.test.runner.AndroidJUnitRunner"
fi
echo "Running instrumentation: $RUNNER"
LOG_FILE="$(mktemp)"
trap 'rm -f "$LOG_FILE"' EXIT
if [[ $# -ge 1 ]]; then
  adb -s "$DEVICE_SERIAL" shell am instrument -w -r -e class "$1" "$RUNNER" | tr -d '\r' | tee "$LOG_FILE"
else
  adb -s "$DEVICE_SERIAL" shell am instrument -w -r "$RUNNER" | tr -d '\r' | tee "$LOG_FILE"
fi
if grep -qE '^FAILURES!!!$|Process crashed|INSTRUMENTATION_CODE: 0' "$LOG_FILE"; then
  if ! grep -qE '^OK \([1-9][0-9]* tests?\)$' "$LOG_FILE"; then
    echo "ERROR: Android instrumentation run failed." >&2
    exit 1
  fi
fi
grep -qE '^OK \([1-9][0-9]* tests?\)$' "$LOG_FILE" || {
  echo "ERROR: Android instrumentation run did not report passing tests." >&2
  exit 1
}
