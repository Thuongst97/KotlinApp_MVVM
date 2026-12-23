# ClimateDemo

App Android mẫu viết bằng Kotlin để học **MVVM** và **Jetpack Compose**, chạy trên **Android Automotive OS (AAOS) Android 14**.

App có một màn hình điều hòa, và một màn hình "Service Lab" (icon riêng) để học ba loại service. **Toàn bộ dữ liệu là giả lập, app không điều khiển xe thật.** Màn hình luôn hiện dòng "Dữ liệu giả lập" để không ai nhầm.

| Chức năng | Chi tiết |
|---|---|
| Bật/tắt | Mặc định: tắt, 22°C, quạt mức 1 |
| Nhiệt độ | 16–28°C, mỗi lần bấm đổi 1 độ |
| Quạt | Mức 1–5 |
| Khi tắt | Hiện "Đang tắt", nút chỉnh bị vô hiệu hóa, ViewModel cũng từ chối thay đổi |

## Yêu cầu cài đặt

| Thành phần | Phiên bản dùng trong project |
|---|---|
| JDK | 17 trở lên (đã build thử với JDK 21) |
| Android SDK | Platform `android-37.1` (Gradle tự tải nếu đã chấp nhận license), Platform-Tools (`adb`) |
| Gradle | Không cần cài, dùng `./gradlew` (Gradle Wrapper 9.6.0) |
| Android Studio | Không bắt buộc. Cần nếu muốn xem `@Preview` và Layout Inspector |
| Thiết bị | AAOS Android 14 (API 34), thật hoặc emulator. Emulator điện thoại cũng chạy được |

Phiên bản thư viện nằm ở `gradle/libs.versions.toml`: AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.12.00, Lifecycle 2.11.1, Activity 1.13.0.

Báo cho Gradle biết SDK nằm ở đâu bằng **một** trong hai cách:

```bash
export ANDROID_HOME=/duong/dan/toi/android-sdk
```

```bash
echo "sdk.dir=/duong/dan/toi/android-sdk" > local.properties
```

## Build

```bash
./gradlew assembleDebug
```

Kết quả: `app/build/outputs/apk/debug/app-debug.apk`

## Test

Unit test (chạy trên JVM của máy build, không cần thiết bị):

```bash
./gradlew testDebugUnitTest
```

Lint:

```bash
./gradlew lintDebug
```

Compose UI test (cần thiết bị hoặc emulator đang kết nối):

```bash
./gradlew connectedDebugAndroidTest
```

Nếu Gradle báo lỗi vì AAOS có nhiều user, cài hai APK bằng tay rồi chạy instrumentation. Chi tiết ở [`docs/07-cai-len-aaos.md`](docs/07-cai-len-aaos.md).

```bash
./gradlew assembleDebug assembleDebugAndroidTest
```

```bash
adb -s <serial> install -r --user current app/build/outputs/apk/debug/app-debug.apk
```

```bash
adb -s <serial> install -r --user current app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

```bash
adb -s <serial> shell am instrument -w --user current com.example.climate.test/androidx.test.runner.AndroidJUnitRunner
```

## Cài và chạy trên AAOS

Trước khi cài, kiểm tra đúng là AAOS Android 14. Lệnh đầu phải in ra `34`, lệnh sau phải in ra dòng `feature:android.hardware.type.automotive`:

```bash
adb -s <serial> shell getprop ro.build.version.sdk
```

```bash
adb -s <serial> shell pm list features | grep automotive
```

Cài và mở app ở user hiện tại:

```bash
adb -s <serial> install -r --user current app/build/outputs/apk/debug/app-debug.apk
```

```bash
adb -s <serial> shell am start --user current -n com.example.climate/.MainActivity
```

## Thứ tự đọc tài liệu

1. [`docs/01-cau-truc-project.md`](docs/01-cau-truc-project.md): file nào làm gì, so sánh với CMake
2. [`docs/05-kotlin-cho-nguoi-biet-cpp.md`](docs/05-kotlin-cho-nguoi-biet-cpp.md): đọc sớm nếu thấy cú pháp Kotlin lạ
3. [`docs/02-mvvm.md`](docs/02-mvvm.md): Model, View, ViewModel
4. [`docs/03-luong-du-lieu.md`](docs/03-luong-du-lieu.md): từ lúc bấm "+" đến khi màn hình đổi số
5. [`docs/04-compose-ve-ui.md`](docs/04-compose-ve-ui.md): Compose vẽ UI thế nào
6. [`docs/06-test.md`](docs/06-test.md): unit test và UI test
7. [`docs/07-cai-len-aaos.md`](docs/07-cai-len-aaos.md): cài lên xe, User 0 / User 10, log, gỡ app
8. [`docs/08-mo-rong.md`](docs/08-mo-rong.md): hướng đi tiếp và bài tập
9. [`docs/09-services.md`](docs/09-services.md) (tiếng Anh): background, foreground và bound service, có sơ đồ

## Cấu trúc

```
app/src/
├─ main/java/com/example/climate/
│  ├─ MainActivity.kt
│  ├─ data/
│  │  ├─ ClimateState.kt
│  │  ├─ ClimateRepository.kt
│  │  └─ FakeClimateRepository.kt
│  ├─ service/                  # 3 service mẫu, xem docs/09-services.md
│  │  ├─ SelfCheckService.kt     # background
│  │  ├─ PreCoolingService.kt    # foreground
│  │  ├─ CabinSensorService.kt   # bound
│  │  ├─ CabinSensorConnection.kt
│  │  ├─ SimulatedCabin.kt
│  │  └─ ServiceLog.kt
│  └─ ui/
│     ├─ climate/
│     │  ├─ ClimateViewModel.kt
│     │  └─ ClimateScreen.kt
│     └─ services/
│        ├─ ServiceDemoActivity.kt
│        └─ ServiceDemoScreen.kt
├─ test/java/com/example/climate/
│  ├─ ui/climate/ClimateViewModelTest.kt
│  └─ service/SimulatedCabinTest.kt
└─ androidTest/java/com/example/climate/
   ├─ ClimateScreenTest.kt
   ├─ ClimateContentTest.kt
   └─ ServicesTest.kt
docs/
README.md
```
