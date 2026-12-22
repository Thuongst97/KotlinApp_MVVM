#!/usr/bin/env bash
# Build and (optionally) run Compose UI tests on ONE specific device.
#
# Usage:
#   run-ux-tests.sh                         # build only: app, test APK, lint, unit tests. Touches no device.
#   run-ux-tests.sh <serial> [class|package]
#       Installs both APKs with --user current, then runs am instrument --user current.
#       Only use it once the user HAS AGREED to installing on <serial>.
#       Argument 2: a class (com.example.climate.ux.ClimateUiTest), class#method,
#       or a package (com.example.climate.ux). Leave empty to run everything.
#
# Environment variables:
#   APP_ID           the app's applicationId (default com.example.climate)
#   MODULE           Gradle module of the app (default app)
#   RESULTS_DIR      where the raw output is saved (default <module>/build/ux-results).
#                    Pass this folder to ux_coverage.py --results
#   ALLOW_NON_AAOS=1 allow running on a non-automotive device (e.g. a phone emulator)
#
# The script NEVER roots, remounts, reboots, force-stops, changes system settings or uninstalls other apps.
set -euo pipefail

APP_ID="${APP_ID:-com.example.climate}"
TEST_ID="${APP_ID}.test"
MODULE="${MODULE:-app}"
RESULTS_DIR="${RESULTS_DIR:-$MODULE/build/ux-results}"
RUNNER="androidx.test.runner.AndroidJUnitRunner"

# Project root = the directory containing gradlew (walk up from the current directory)
ROOT="$(pwd)"
while [[ ! -x "$ROOT/gradlew" && "$ROOT" != "/" ]]; do ROOT="$(dirname "$ROOT")"; done
[[ -x "$ROOT/gradlew" ]] || { echo "gradlew not found. Run the script inside the project directory." >&2; exit 1; }
cd "$ROOT"

APP_APK="$MODULE/build/outputs/apk/debug/$MODULE-debug.apk"
TEST_APK="$MODULE/build/outputs/apk/androidTest/debug/$MODULE-debug-androidTest.apk"

echo "== Build: assembleDebug assembleDebugAndroidTest lintDebug testDebugUnitTest"
./gradlew ":$MODULE:assembleDebug" ":$MODULE:assembleDebugAndroidTest" ":$MODULE:lintDebug" ":$MODULE:testDebugUnitTest" --console=plain

SERIAL="${1:-}"
TARGET="${2:-}"

if [[ -z "$SERIAL" ]]; then
  echo
  echo "Build done. UI tests were NOT run (no device serial given)."
  echo "APK: $APP_APK"
  echo "Test APK: $TEST_APK"
  exit 0
fi

command -v adb >/dev/null || { echo "adb is not on PATH." >&2; exit 1; }
ADB=(adb -s "$SERIAL")

# The device must be in the 'device' state
if ! adb devices | awk -v s="$SERIAL" '$1==s && $2=="device" {found=1} END {exit !found}'; then
  echo "Device '$SERIAL' is not ready. Output of 'adb devices -l':" >&2
  adb devices -l >&2
  exit 1
fi

SDK="$("${ADB[@]}" shell getprop ro.build.version.sdk | tr -d '\r')"
FEATURES="$("${ADB[@]}" shell pm list features)"
if grep -q "android.hardware.type.automotive" <<<"$FEATURES"; then AUTOMOTIVE=yes; else AUTOMOTIVE=no; fi
echo "== Device $SERIAL: SDK=$SDK, automotive=$AUTOMOTIVE"
if [[ "$AUTOMOTIVE" != "yes" && "${ALLOW_NON_AAOS:-0}" != "1" ]]; then
  echo "Not an AAOS device. Set ALLOW_NON_AAOS=1 to run on another device on purpose." >&2
  exit 1
fi
[[ "$SDK" == "34" ]] || echo "Warning: SDK=$SDK, not Android 14 (34)."

echo "== Current user: $("${ADB[@]}" shell am get-current-user | tr -d '\r')"

echo "== Installing APKs (--user current)"
"${ADB[@]}" install -r --user current "$APP_APK"
"${ADB[@]}" install -r --user current "$TEST_APK"

ARGS=()
if [[ -n "$TARGET" ]]; then
  # An uppercase letter after the last dot (ClassName) or a '#' means a class; otherwise a package
  if [[ "$TARGET" == *"#"* || "${TARGET##*.}" =~ ^[A-Z] ]]; then ARGS=(-e class "$TARGET"); else ARGS=(-e package "$TARGET"); fi
fi

echo "== Running: am instrument -w -r --user current ${ARGS[*]:-} $TEST_ID/$RUNNER"
echo "   (screen must be on and unlocked, and the car parked)"
mkdir -p "$RESULTS_DIR"
RAW="$RESULTS_DIR/instrument-$SERIAL.txt"
RAW="${RAW//:/_}"   # wireless serials look like 192.168.0.5:5555
# -r prints one status block per test, which ux_coverage.py reads
"${ADB[@]}" shell am instrument -w -r --user current ${ARGS[@]+"${ARGS[@]}"} "$TEST_ID/$RUNNER" | tr -d '\r' | tee "$RAW"
echo "== Raw results: $RAW"

# "OK (0 tests)" means the class or package name matched nothing, so it is not a pass
if grep -qE "OK \([1-9][0-9]* tests?\)" "$RAW" && ! grep -qE "FAILURES!!!|Process crashed" "$RAW"; then
  echo "== RESULT: PASS"
  exit 0
fi
echo "== RESULT: FAIL, or no test was run (see above)"
exit 2
