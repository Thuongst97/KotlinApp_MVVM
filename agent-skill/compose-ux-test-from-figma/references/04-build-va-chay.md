# 04. Build và chạy Compose UI test

Các lệnh dưới đây chạy ở **thư mục gốc project** (chỗ có `gradlew`). Ví dụ dùng serial `emulator-5554`. Hãy thay bằng serial thật.

## 1. Kiểm tra môi trường (chỉ đọc, không cài gì)

```bash
java -version
```

```bash
echo "$ANDROID_HOME"; cat local.properties 2>/dev/null
```

```bash
adb devices -l
```

| Thiếu | Báo người dùng |
|---|---|
| JDK (cần ≥ 17) | "Cần JDK 17 trở lên để chạy Gradle" |
| Android SDK | "Cần Android SDK, và trỏ `ANDROID_HOME` hoặc `sdk.dir` trong `local.properties`" |
| `adb` / không có thiết bị | Vẫn build được, nhưng **không chạy được** UI test |

**Không tự cài** khi chưa được người dùng đồng ý.

## 2. Build

Build APK app và APK test:

```bash
./gradlew assembleDebug assembleDebugAndroidTest
```

Kết quả:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`

Kiểm tra không thêm lỗi lint, và unit test cũ vẫn xanh:

```bash
./gradlew lintDebug testDebugUnitTest
```

Lỗi biên dịch thường gặp:

| Lỗi | Sửa |
|---|---|
| `Unresolved reference 'toPixelMap'` (hoặc `getOrNull`, `captureToImage`...) | Thiếu import extension. Xem bảng import ở `03-viet-compose-test.md` mục 5 |
| `'createComposeRule' is deprecated` (warning) | Đổi import sang `androidx.compose.ui.test.junit4.v2.createComposeRule` |
| `Unresolved reference 'R'` | Import `<namespace>.R`, ví dụ `com.example.climate.R` |
| `Cannot access 'XxxTestTags'` / `private` | Hằng số tag phải `public` (hoặc `internal`), không để `private` |

## 3. Trước khi chạy trên thiết bị

1. **Hỏi người dùng** có cho cài app và chạy test không. Nếu có nhiều thiết bị, hỏi dùng serial nào.
2. Nếu đích là AAOS, xác nhận đúng phiên bản:
   ```bash
   adb -s emulator-5554 shell getprop ro.build.version.sdk
   ```
   ```bash
   adb -s emulator-5554 shell pm list features | grep automotive
   ```
3. Màn hình phải **bật và đã mở khóa**. Compose test cần Activity ở foreground, và `captureToImage` cần màn hình vẽ thật.
4. Trên xe: phải ở trạng thái **đỗ** nếu app không khai báo `distractionOptimized`. Nếu không, AAOS che app và test không tìm thấy node.

**Không** root, remount, reboot, force-stop hay gỡ app khác, không đổi cài đặt hệ thống (`wm size`, `wm density`, `settings put`...).

## 4. Cách 1: chạy qua Gradle

Cả bộ:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest
```

Một class:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.climate.ux.ClimateUxTest
```

Một test:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.climate.ux.ClimateUxTest#size_touchTargets_meetSpec
```

Gradle tự cài hai APK, chạy test, rồi **gỡ** cả hai khi xong.

Báo cáo:
- HTML: `app/build/reports/androidTests/connected/debug/index.html` (đường dẫn có thể khác chút theo phiên bản AGP: tìm `index.html` trong `app/build/reports/androidTests/`).
- XML (để đọc tự động): `app/build/outputs/androidTest-results/connected/`.

## 5. Cách 2: cài tay và `am instrument` (AAOS nhiều user)

AAOS có **User 0** (hệ thống, không màn hình) và **User 10+** (người lái). Nếu Gradle cài cho user này mà chạy instrumentation ở user khác, sẽ gặp lỗi như `Unable to find instrumentation info`, hoặc test treo vì Activity mở ở user không hiển thị. Khi đó làm tay, luôn dùng `--user current`:

```bash
./gradlew assembleDebug assembleDebugAndroidTest
```

```bash
adb -s emulator-5554 install -r --user current app/build/outputs/apk/debug/app-debug.apk
```

```bash
adb -s emulator-5554 install -r --user current app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

Cả bộ:

```bash
adb -s emulator-5554 shell am instrument -w --user current com.example.climate.test/androidx.test.runner.AndroidJUnitRunner
```

Chỉ test UX:

```bash
adb -s emulator-5554 shell am instrument -w --user current -e class com.example.climate.ux.ClimateUxTest com.example.climate.test/androidx.test.runner.AndroidJUnitRunner
```

Chỉ một package:

```bash
adb -s emulator-5554 shell am instrument -w --user current -e package com.example.climate.ux com.example.climate.test/androidx.test.runner.AndroidJUnitRunner
```

- `com.example.climate.test` là `applicationId` + `.test`. Kiểm tra bằng `adb -s <serial> shell pm list instrumentation`.
- `-w` chờ chạy xong. Kết quả cuối là `OK (N tests)`, hoặc `FAILURES!!!` kèm stack trace từng test hỏng.
- Thêm `-r` để có output dạng máy đọc (raw), tiện để script phân tích.

Dọn dẹp sau khi chạy tay (chỉ gỡ đúng hai package của app này):

```bash
adb -s emulator-5554 uninstall --user current com.example.climate.test
```

## 6. Script có sẵn

```bash
agent-skill/compose-ux-test-from-figma/scripts/run-ux-tests.sh
```
Không tham số: chỉ build (app, APK test, lint, unit test). Không đụng thiết bị.

```bash
agent-skill/compose-ux-test-from-figma/scripts/run-ux-tests.sh emulator-5554 com.example.climate.ux.ClimateUxTest
```
Có serial: kiểm tra phiên bản SDK/automotive, cài hai APK với `--user current`, chạy `am instrument --user current` cho class đã cho. **Chỉ chạy khi người dùng đã đồng ý** cài lên serial đó.

## 7. Đọc kết quả test hỏng

Ví dụ output:

```
com.example.climate.ux.ClimateUxTest:
Failure in size_touchTargets_meetSpec:
java.lang.AssertionError: Actual height is 64.0.dp, expected at least 76.0.dp
```

Phân loại theo bảng ở Bước 8 trong `SKILL.md`:
- **Code lệch Figma** (như ví dụ trên): giữ test hỏng, báo người dùng node Figma, giá trị mong đợi/thực tế, và vị trí trong source (`grep -rn "power_button" app/src/main`).
- **Test viết sai**: sửa test.
- **Môi trường**: màn hình khóa, sai user, xe đang chạy. Sửa môi trường rồi chạy lại.

Log khi cần:

```bash
adb -s emulator-5554 logcat -s TestRunner UX AndroidRuntime:E
```

## 8. Không có thiết bị

Chạy:

```bash
./gradlew assembleDebug assembleDebugAndroidTest lintDebug testDebugUnitTest
```

Rồi báo rõ: **"UI test đã build thành công nhưng CHƯA được chạy vì không có thiết bị/emulator."** Kèm lệnh ở mục 4 hoặc 5 để người dùng tự chạy.
