# 07. Cài và chạy trên AAOS Android 14

ClimateDemo là **app thường**: cài bằng `adb`, không cần platform key, root hay quyền đặc biệt. Tài liệu này đi từ lúc cắm thiết bị tới lúc gỡ app.

> **An toàn:** chỉ dùng các lệnh dưới đây. Không `root`, `remount`, `reboot`, không force-stop hay gỡ app khác, không đổi cài đặt hệ thống.

## 1. Kết nối và chọn thiết bị

```bash
adb devices -l
```

Ví dụ kết quả:
```
List of devices attached
emulator-5554   device product:sdk_gcar_x86_64 model:... 
R3CT30ABCDE     device product:... 
```

- `device` là sẵn sàng. `unauthorized` nghĩa là chưa chấp nhận khóa RSA trên màn hình xe. `offline` thì rút ra cắm lại.
- Có **nhiều** thiết bị thì **mọi** lệnh `adb` phải có `-s <serial>`. Nếu không, `adb` báo `more than one device/emulator`. Với Gradle, dùng biến môi trường `ANDROID_SERIAL`.

Các ví dụ bên dưới dùng `emulator-5554`. Hãy thay bằng serial của bạn.

## 2. Xác nhận đúng là AAOS Android 14

```bash
adb -s emulator-5554 shell getprop ro.build.version.sdk
```
Phải in `34` (Android 14).

```bash
adb -s emulator-5554 shell pm list features | grep automotive
```
Phải có dòng `feature:android.hardware.type.automotive`.

App có `minSdk = 29` nên vẫn cài được lên Android 10–13, và `automotive` là `required="false"` nên cài được cả lên điện thoại. Hai lệnh trên chỉ để chắc bạn đang thử **đúng** môi trường đích.

## 3. Vì sao có User 0 và User 10

AAOS dùng mô hình **headless system user**:

| User | Là ai | Có màn hình? |
|---|---|---|
| **User 0** (system user) | Chạy các dịch vụ hệ thống của xe ở nền. Luôn chạy, kể cả khi đổi tài xế | **Không** ("headless": không ai đăng nhập vào user này) |
| **User 10** (và 11, 12...) | Người dùng thật, như tài xế, mỗi người có profile riêng | **Có**: launcher, app, cài đặt cá nhân |

Lý do: xe có nhiều người lái. Mỗi người cần tài khoản, cài đặt, app riêng. Phần hệ thống (ví dụ dịch vụ đọc VHAL) phải sống liên tục, không phụ thuộc ai đang lái. Vì vậy hệ thống tách ra User 0, còn người lái đầu tiên thường là User 10.

Hệ quả cho việc cài app:
- Mỗi user có **bản cài và dữ liệu riêng**. Cài cho User 0 thì User 10 **không thấy** app trong launcher.
- `adb install` không có `--user` có thể cài cho **mọi** user, bao gồm User 0 vốn không cần app này.
- Vì vậy luôn dùng **`--user current`**, tức user đang ở foreground (thường là 10).

Xem user hiện tại và danh sách user:

```bash
adb -s emulator-5554 shell am get-current-user
```

```bash
adb -s emulator-5554 shell pm list users
```

## 4. Build, cài và chạy

```bash
./gradlew assembleDebug
```

```bash
adb -s emulator-5554 install -r --user current app/build/outputs/apk/debug/app-debug.apk
```

- `-r`: cài đè (replace), giữ dữ liệu nếu app đã có.
- `--user current`: chỉ cài cho user đang lái.

Mở app:

```bash
adb -s emulator-5554 shell am start --user current -n com.example.climate/.MainActivity
```

`com.example.climate` là `applicationId`, còn `.MainActivity` là tên Activity trong Manifest (dấu `.` nghĩa là nằm trong package của app).

Hoặc mở từ app launcher của xe: icon "ClimateDemo".

### Khi xe đang chạy

App **không** khai báo `distractionOptimized`. Khi xe không ở trạng thái đỗ, AAOS sẽ thay màn hình app bằng thông báo kiểu "không dùng được khi đang lái". Đây là **hành vi đúng**, không phải lỗi.

Trên emulator AAOS, chỉnh số/tốc độ giả lập trong **Extended controls → Car data** (cửa sổ của emulator, không đổi cài đặt hệ thống) để đưa xe về trạng thái đỗ.

## 5. Chạy UI test

### Cách 1: qua Gradle

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest
```

Gradle tự cài APK app và APK test, chạy test, rồi **gỡ** cả hai APK khi xong.

### Cách 2: cài bằng tay (khi Gradle lỗi vì nhiều user)

Trên AAOS có nhiều user, cách 1 đôi khi lỗi. Ví dụ APK được cài cho user này nhưng instrumentation chạy ở user khác, dẫn tới lỗi `Unable to find instrumentation info`, hoặc test treo vì Activity mở trên màn hình không ai thấy. Khi đó làm từng bước:

```bash
./gradlew assembleDebug assembleDebugAndroidTest
```

```bash
adb -s emulator-5554 install -r --user current app/build/outputs/apk/debug/app-debug.apk
```

```bash
adb -s emulator-5554 install -r --user current app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

```bash
adb -s emulator-5554 shell am instrument -w --user current com.example.climate.test/androidx.test.runner.AndroidJUnitRunner
```

- `com.example.climate.test` là package của APK test (`applicationId` + `.test`).
- `androidx.test.runner.AndroidJUnitRunner` là runner, khai báo bằng `testInstrumentationRunner` trong `app/build.gradle.kts`.
- `-w`: chờ test chạy xong rồi in kết quả.

Kết quả thành công kết thúc bằng:
```
OK (6 tests)
```

Chỉ chạy một class:

```bash
adb -s emulator-5554 shell am instrument -w --user current -e class com.example.climate.ClimateScreenTest com.example.climate.test/androidx.test.runner.AndroidJUnitRunner
```

**Màn hình xe phải đang mở khóa và bật** trong lúc test chạy. Compose UI test cần Activity hiện ở foreground.

## 6. Lỗi hay gặp khi cài

| Thông báo | Nguyên nhân | Cách xử lý |
|---|---|---|
| `more than one device/emulator` | Có nhiều thiết bị mà lệnh thiếu `-s` | Thêm `-s <serial>` |
| `device unauthorized` | Chưa chấp nhận khóa debug trên xe | Chấp nhận hộp thoại "Allow USB debugging" trên màn hình xe |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Đã có bản `com.example.climate` ký bằng khóa khác (ví dụ build từ máy khác) | Gỡ bản cũ (mục 8) rồi cài lại |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | Bản đang cài có `versionCode` cao hơn | Gỡ bản cũ, hoặc thêm `-d` vào `adb install` (chỉ với debug build) |
| `INSTALL_FAILED_OLDER_SDK` | Thiết bị dưới API 29 | Dùng thiết bị Android 10 trở lên |
| `INSTALL_FAILED_INSUFFICIENT_STORAGE` | Hết bộ nhớ | Giải phóng bộ nhớ trên thiết bị |
| `INSTALL_FAILED_USER_RESTRICTED` | User hiện tại bị cấm cài app (chính sách của hãng/quản trị), hoặc chưa bật cho phép cài qua USB | Hỏi người quản lý thiết bị. **Không** tự đổi chính sách |
| Cài xong nhưng không thấy icon | Đã cài cho user khác (thường là User 0) | Cài lại với `--user current`. Kiểm tra bằng lệnh ở dưới |
| `Error type 3 ... Activity class does not exist` khi `am start` | App chưa cài cho user hiện tại, hoặc gõ sai tên | Kiểm tra bằng lệnh ở dưới. Tên đúng là `com.example.climate/.MainActivity` |
| Màn hình "không dùng được khi lái" | Xe không ở trạng thái đỗ | Đúng thiết kế. Xem mục 4 |

Kiểm tra app đã cài cho user hiện tại chưa:

```bash
adb -s emulator-5554 shell pm list packages --user current com.example.climate
```

In ra `package:com.example.climate` là đã cài.

## 7. Xem log

Log của Android là **logcat**: một bộ đệm vòng chung cho mọi tiến trình, giống `syslog`/`journalctl`.

Chỉ log của app (khi app đang chạy):

```bash
adb -s emulator-5554 logcat --pid=$(adb -s emulator-5554 shell pidof -s com.example.climate)
```

Chỉ crash (exception không được bắt):

```bash
adb -s emulator-5554 logcat -s AndroidRuntime:E
```

Xem hệ thống mở Activity thế nào, và tại sao bị chặn:

```bash
adb -s emulator-5554 logcat -s ActivityTaskManager
```

Mẹo:
- Thêm `-c` (`adb logcat -c`) để **xóa** bộ đệm cũ trước khi thử lại. Lệnh này xóa log chung của thiết bị, nên chỉ dùng trên máy thử nghiệm của bạn.
- Với crash, tìm dòng `FATAL EXCEPTION` rồi đọc stack trace. Dòng đầu tiên có `com.example.climate` là chỗ trong code của bạn.
- App này không tự ghi log. Muốn thêm, dùng `android.util.Log.d("ClimateDemo", "...")` **trong ViewModel**, không ghi trong Composable (vì Composable chạy lại nhiều lần).

## 8. Gỡ app

Gỡ khỏi user hiện tại:

```bash
adb -s emulator-5554 uninstall --user current com.example.climate
```

Gỡ APK test (nếu đã cài bằng tay):

```bash
adb -s emulator-5554 uninstall --user current com.example.climate.test
```

`--user current` chỉ gỡ khỏi user đang lái. Nếu trước đó đã lỡ cài cho nhiều user, kiểm tra từng user bằng `pm list packages --user <id> com.example.climate`, rồi gỡ đúng user đó bằng `adb uninstall --user <id> com.example.climate`.

**Chỉ gỡ `com.example.climate` và `com.example.climate.test`. Không gỡ bất kỳ package nào khác.**

## Lỗi người mới hay mắc

**1. Cài không có `--user`**

Sai:
```bash
adb install app-debug.apk
```
Cách này có thể cài cho cả User 0. Đúng:
```bash
adb -s emulator-5554 install -r --user current app/build/outputs/apk/debug/app-debug.apk
```

**2. Mở app bằng `am start` thiếu `--user current`**

Thường vẫn chạy được, vì mặc định là user hiện tại. Nhưng ghi rõ thì không bao giờ nhầm sang User 0.

**3. Chạy UI test khi màn hình xe tắt hoặc đang khóa**

Test báo không tìm thấy node, hoặc treo. Hãy bật màn hình, mở khóa, rồi chạy lại.

**4. Nghĩ app bị lỗi khi thấy màn hình "không dùng được khi lái"**

Đó là tính năng an toàn của AAOS. App này cố ý không khai báo `distractionOptimized`.
