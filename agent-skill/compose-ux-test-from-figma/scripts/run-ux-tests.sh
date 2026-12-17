#!/usr/bin/env bash
# Build và (tùy chọn) chạy Compose UI test trên MỘT thiết bị cụ thể.
#
# Cách dùng:
#   run-ux-tests.sh                         # chỉ build: app, APK test, lint, unit test. Không đụng thiết bị.
#   run-ux-tests.sh <serial> [class|package]
#       Cài 2 APK với --user current rồi chạy am instrument --user current.
#       Chỉ dùng khi người dùng ĐÃ ĐỒNG Ý cài lên <serial>.
#       Tham số 2: tên class (com.example.climate.ux.ClimateUxTest), class#method,
#       hoặc package (com.example.climate.ux). Bỏ trống thì chạy tất cả.
#
# Biến môi trường:
#   APP_ID           applicationId của app (mặc định com.example.climate)
#   ALLOW_NON_AAOS=1 cho phép chạy trên thiết bị không phải automotive (ví dụ emulator điện thoại)
#
# Script KHÔNG root, remount, reboot, force-stop, đổi cài đặt hệ thống hay gỡ app khác.
set -euo pipefail

APP_ID="${APP_ID:-com.example.climate}"
TEST_ID="${APP_ID}.test"
RUNNER="androidx.test.runner.AndroidJUnitRunner"

# Thư mục gốc project = nơi có gradlew (đi ngược từ thư mục hiện tại)
ROOT="$(pwd)"
while [[ ! -x "$ROOT/gradlew" && "$ROOT" != "/" ]]; do ROOT="$(dirname "$ROOT")"; done
[[ -x "$ROOT/gradlew" ]] || { echo "Không tìm thấy gradlew. Chạy script trong thư mục project." >&2; exit 1; }
cd "$ROOT"

APP_APK="app/build/outputs/apk/debug/app-debug.apk"
TEST_APK="app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"

echo "== Build: assembleDebug assembleDebugAndroidTest lintDebug testDebugUnitTest"
./gradlew assembleDebug assembleDebugAndroidTest lintDebug testDebugUnitTest --console=plain

SERIAL="${1:-}"
TARGET="${2:-}"

if [[ -z "$SERIAL" ]]; then
  echo
  echo "Build xong. UI test CHƯA được chạy (không truyền serial thiết bị)."
  echo "APK: $APP_APK"
  echo "APK test: $TEST_APK"
  exit 0
fi

command -v adb >/dev/null || { echo "Không có adb trong PATH." >&2; exit 1; }
ADB=(adb -s "$SERIAL")

# Thiết bị phải đang ở trạng thái 'device'
if ! adb devices | awk -v s="$SERIAL" '$1==s && $2=="device" {found=1} END {exit !found}'; then
  echo "Thiết bị '$SERIAL' không sẵn sàng. Kết quả 'adb devices -l':" >&2
  adb devices -l >&2
  exit 1
fi

SDK="$("${ADB[@]}" shell getprop ro.build.version.sdk | tr -d '\r')"
if "${ADB[@]}" shell pm list features | grep -q "android.hardware.type.automotive"; then AUTOMOTIVE=yes; else AUTOMOTIVE=no; fi
echo "== Thiết bị $SERIAL: SDK=$SDK, automotive=$AUTOMOTIVE"
if [[ "$AUTOMOTIVE" != "yes" && "${ALLOW_NON_AAOS:-0}" != "1" ]]; then
  echo "Không phải AAOS. Đặt ALLOW_NON_AAOS=1 nếu cố ý chạy trên thiết bị khác." >&2
  exit 1
fi
[[ "$SDK" == "34" ]] || echo "Cảnh báo: SDK=$SDK, không phải Android 14 (34)."

echo "== User hiện tại: $("${ADB[@]}" shell am get-current-user | tr -d '\r')"

echo "== Cài APK (--user current)"
"${ADB[@]}" install -r --user current "$APP_APK"
"${ADB[@]}" install -r --user current "$TEST_APK"

ARGS=()
if [[ -n "$TARGET" ]]; then
  # Có chữ hoa sau dấu chấm cuối (ClassName) hoặc có '#' thì là class, ngược lại là package
  if [[ "$TARGET" == *"#"* || "${TARGET##*.}" =~ ^[A-Z] ]]; then ARGS=(-e class "$TARGET"); else ARGS=(-e package "$TARGET"); fi
fi

echo "== Chạy: am instrument -w --user current ${ARGS[*]:-} $TEST_ID/$RUNNER"
echo "   (màn hình phải bật, mở khóa, và xe ở trạng thái đỗ)"
OUT="$("${ADB[@]}" shell am instrument -w --user current "${ARGS[@]}" "$TEST_ID/$RUNNER" | tr -d '\r')"
echo "$OUT"

if grep -q "^OK (" <<<"$OUT"; then
  echo "== KẾT QUẢ: PASS"
  exit 0
fi
echo "== KẾT QUẢ: FAIL (xem stack trace ở trên)"
exit 2
