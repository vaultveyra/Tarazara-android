#!/usr/bin/env bash
set -euo pipefail

adb start-server
adb wait-for-device

booted=""
for attempt in $(seq 1 90); do
  booted="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
  if [[ "$booted" == "1" ]]; then
    break
  fi
  sleep 5
done

if [[ "$booted" != "1" ]]; then
  echo "Android emulator did not complete boot."
  adb devices -l
  adb logcat -d -t 500 || true
  exit 1
fi

adb shell service check activity
adb shell service check package
./gradlew --no-daemon :app:connectedDebugAndroidTest

result_file="app/build/outputs/androidTest-results/connected/debug/test-result-exit-code.txt"
if [[ ! -f "$result_file" ]] || [[ "$(tr -d '[:space:]' < "$result_file")" != "0" ]]; then
  echo "Instrumentation runner did not report a successful test result."
  exit 1
fi

xml_file="$(find app/build/outputs/androidTest-results/connected -name 'TEST-*.xml' -type f | head -n 1)"
if [[ -z "$xml_file" ]]; then
  echo "Instrumentation XML report is missing."
  exit 1
fi

test_count="$(sed -n 's/.*tests="\([0-9][0-9]*\)".*/\1/p' "$xml_file" | head -n 1)"
if [[ -z "$test_count" ]] || [[ "$test_count" -lt 1 ]]; then
  echo "Instrumentation report contains zero executed tests."
  cat "$xml_file"
  exit 1
fi

echo "Instrumentation tests executed: $test_count"
