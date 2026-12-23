# 01. Cấu trúc project

Project Android là một cây thư mục được **Gradle** build ra file APK. Gradle đóng vai trò giống CMake + make trong C/C++: đọc file mô tả, tìm thư viện, gọi compiler và đóng gói kết quả.

## Toàn cảnh

```
KotlinApp_MVVM/
├─ settings.gradle.kts          # project gồm những module nào, tải plugin/thư viện ở đâu
├─ build.gradle.kts             # file build gốc: khai báo plugin + phiên bản
├─ gradle.properties            # cờ cấu hình cho Gradle và AGP
├─ gradle/
│  ├─ libs.versions.toml        # version catalog: MỌI phiên bản nằm ở đây
│  └─ wrapper/                  # Gradle Wrapper: tự tải đúng bản Gradle 9.6.0
├─ gradlew, gradlew.bat         # script chạy Gradle Wrapper (Linux/macOS, Windows)
├─ local.properties             # đường dẫn SDK trên MÁY BẠN, không commit
├─ app/                         # module duy nhất, chính là app
│  ├─ build.gradle.kts          # cấu hình build của app: SDK, dependency
│  └─ src/
│     ├─ main/                  # code + tài nguyên đóng vào APK
│     │  ├─ AndroidManifest.xml
│     │  ├─ java/com/example/climate/...
│     │  └─ res/                # strings, theme, icon
│     ├─ test/                  # unit test, chạy trên JVM của máy build
│     └─ androidTest/           # UI test, chạy trên thiết bị
├─ docs/                        # tài liệu này
└─ README.md
```

## So sánh với CMake

| Android / Gradle | Tương đương bên C/C++ |
|---|---|
| `settings.gradle.kts` (`include(":app")`) | `CMakeLists.txt` gốc với `add_subdirectory(app)` |
| `app/build.gradle.kts` | `app/CMakeLists.txt`: `add_executable`, `target_link_libraries` |
| `plugins { ... }` | `project(... LANGUAGES CXX)` + toolchain file: chọn "bộ biên dịch" cho Android và Kotlin |
| `dependencies { implementation(...) }` | `find_package` + `target_link_libraries(... PRIVATE ...)`, nhưng Gradle **tự tải** thư viện từ Maven, giống Conan/vcpkg |
| `gradle/libs.versions.toml` | File lock phiên bản của Conan/vcpkg, hoặc một `versions.cmake` dùng chung |
| `./gradlew` | Script cố định phiên bản CMake. Ai clone repo cũng build bằng đúng một bản Gradle |
| `build/` | Thư mục build out-of-source của CMake |
| `debug` / `release` (build type) | `CMAKE_BUILD_TYPE=Debug/Release` |
| Task `assembleDebug`, `testDebugUnitTest` | Target `all`, `test` (ctest) |
| APK | File ELF + tài nguyên, nén lại kèm chữ ký |

Khác biệt lớn nhất: CMake chỉ **sinh** Makefile/Ninja. Gradle **tự chạy** build và tự quản lý thư viện.

## Các file Gradle

### `settings.gradle.kts`

Gradle đọc file này đầu tiên. Nó cho biết project có những module nào và tải plugin, thư viện từ đâu.

📄 `settings.gradle.kts`
```kotlin
// Nơi Gradle tìm plugin (AGP, Kotlin Compose compiler)
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// Nơi Gradle tìm thư viện; cấm module tự khai báo repository riêng để mọi thứ ở một chỗ
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ClimateDemo"
include(":app")
```

- `google()` là kho Maven của Google, chứa AGP và AndroidX. `mavenCentral()` chứa Kotlin và JUnit.
- `include(":app")` khai báo project có module `app`, tương ứng thư mục `app/`.

### `gradle/libs.versions.toml`: version catalog

**Version catalog** là một file liệt kê tên và phiên bản của mọi thư viện, plugin. Các file build chỉ dùng tên, không ghi lại số phiên bản.

📄 `gradle/libs.versions.toml`
```toml
[versions]
agp = "9.5.3"                     # cần Gradle >= 9.6.0, JDK >= 17, hỗ trợ tới API 37
kotlin = "2.4.21"
```

📄 `gradle/libs.versions.toml`
```toml
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
```

- Mục `[libraries]` có tên `androidx-compose-ui`. Trong file `.kts` ta gọi nó là `libs.androidx.compose.ui`: dấu `-` được đổi thành `.`.
- **BOM** (Bill of Materials) là một "gói phiên bản". Ta chỉ ghi phiên bản BOM, các thư viện Compose tự lấy phiên bản khớp với nhau. Vì vậy `androidx-compose-ui` không có `version`.

Phiên bản được chọn theo tài liệu chính thức:
- AGP 9.5 cần Gradle tối thiểu 9.6.0 và JDK 17, hỗ trợ tới API 37 ([trang tương thích AGP](https://developer.android.com/build/releases/gradle-plugin)).
- Compose 1.13 (BOM 2026.12.00) yêu cầu `compileSdk` từ 37.1 trở lên. Gradle báo lỗi này ngay nếu ta để 37.0.
- Lifecycle 2.11 ghi: Compose `compileSdk` mới cần AGP tối thiểu 9.2.0.

### `build.gradle.kts` (gốc)

📄 `build.gradle.kts`
```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 đã tích hợp sẵn Kotlin; dòng này chỉ để chốt phiên bản Kotlin Gradle Plugin
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
```

`apply false` nghĩa là "nạp plugin với phiên bản này, nhưng chưa áp dụng ở đây". Module `app` mới thật sự áp dụng.

Plugin `kotlin.android` ở đây chỉ để **chốt phiên bản** Kotlin. AGP 9.5.3 tự kéo theo Kotlin Gradle Plugin 2.2.10. Khi khai báo ở đây, Gradle nâng lên 2.4.21, cùng phiên bản với Compose compiler plugin. Có thể kiểm tra bằng `./gradlew buildEnvironment`:

```
org.jetbrains.kotlin:kotlin-gradle-plugin:2.2.10 -> 2.4.21
```

### `app/build.gradle.kts`

Đây là file quan trọng nhất, tương đương `CMakeLists.txt` của target chính.

📄 `app/build.gradle.kts`
```kotlin
plugins {
    alias(libs.plugins.android.application)
    // Bật Compose compiler: biến hàm @Composable thành code có thể recompose
    alias(libs.plugins.kotlin.compose)
}
```

📄 `app/build.gradle.kts`
```kotlin
    namespace = "com.example.climate"
    // Compose 1.13 (BOM 2026.12.00) bắt buộc biên dịch với API 37.1 trở lên.
    // compileSdk chỉ ảnh hưởng lúc biên dịch, không đổi hành vi app trên xe Android 14.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.climate"
        minSdk = 29      // Android 10, AAOS cũ nhất còn phổ biến
        targetSdk = 34   // Android 14, đúng phiên bản AAOS đích
```

Ba con số SDK hay bị nhầm:

| Thuộc tính | Ý nghĩa | Tương đương C/C++ |
|---|---|---|
| `compileSdk` | Bộ header API dùng để **biên dịch** | Phiên bản header/SDK bạn `#include` |
| `minSdk` | Thiết bị thấp nhất **cài được** app | Phiên bản glibc/kernel tối thiểu bạn hỗ trợ |
| `targetSdk` | App "cam kết" đã thử với phiên bản này, hệ thống bật hành vi mới tương ứng | Không có tương đương rõ ràng, gần với "ABI level mà ta khai báo đã kiểm thử" |

Vì vậy `compileSdk = 37.1` mà vẫn chạy trên xe Android 14 (API 34) là bình thường: hành vi của app do `targetSdk = 34` quyết định.

- `namespace`: package chứa class `R` được sinh ra (`com.example.climate.R`).
- `applicationId`: ID duy nhất của app trên thiết bị. `adb` dùng tên này khi cài, gỡ, mở app.

📄 `app/build.gradle.kts`
```kotlin
dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.runtime.compose)
```

| Cấu hình | Dùng cho | Ghi chú |
|---|---|---|
| `implementation` | Code trong `src/main` | Đóng vào APK |
| `debugImplementation` | Chỉ bản debug | `ui-tooling` (cho Preview), `ui-test-manifest` |
| `testImplementation` | `src/test` | JUnit, chỉ chạy trên máy build |
| `androidTestImplementation` | `src/androidTest` | Thư viện Compose UI test, chạy trên thiết bị |

### `gradle.properties`

📄 `gradle.properties`
```properties
# Cho Gradle daemon đủ bộ nhớ để build Compose
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
```

### Gradle Wrapper: `gradlew`, `gradle/wrapper/`

`gradle/wrapper/gradle-wrapper.properties` ghi phiên bản Gradle:

📄 `gradle/wrapper/gradle-wrapper.properties`
```properties
distributionUrl=https\://services.gradle.org/distributions/gradle-9.6.0-bin.zip
```

Lần đầu chạy, `./gradlew` tự tải đúng bản Gradle này về `~/.gradle`. Máy không cần cài Gradle.

### `local.properties`

Chứa `sdk.dir=...`, tức đường dẫn SDK trên máy của bạn. File này nằm trong `.gitignore` vì mỗi máy một khác.

## `AndroidManifest.xml`

**Manifest** là "tờ khai" của app gửi cho hệ điều hành: app tên gì, có Activity nào, cần phần cứng gì. Hệ thống đọc file này lúc cài, trước khi chạy dòng code nào.

📄 `app/src/main/AndroidManifest.xml`
```xml
    <!-- Báo đây là app cho xe, nhưng required="false" để vẫn cài được lên emulator điện thoại -->
    <uses-feature
        android:name="android.hardware.type.automotive"
        android:required="false" />
```

📄 `app/src/main/AndroidManifest.xml`
```xml
        <!-- Không có configChanges: khi đổi sáng/tối, Activity được tạo lại,
             ViewModel sống sót nên trạng thái điều hòa giữ nguyên. -->
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
```

- `uses-feature ... automotive required="false"`: khai báo app dành cho xe, nhưng **không bắt buộc**. Nếu để `true`, emulator điện thoại sẽ từ chối cài.
- `MAIN` + `LAUNCHER`: hiện icon app trong launcher của xe. Đây là "hàm `main()`" của app.
- `exported="true"`: cho phép launcher (một app khác) và lệnh `adb shell am start` mở Activity này.
- **Không** có `distractionOptimized`. Nhờ vậy khi xe chạy, AAOS chặn app này. Đó là hành vi đúng cho màn hình chỉ dùng khi xe đỗ.

## Mã nguồn trong `src/main/java/com/example/climate/`

| File | Vai trò | Tầng MVVM |
|---|---|---|
| `MainActivity.kt` | Điểm vào. Tạo ViewModel, gắn UI Compose vào cửa sổ | Nối các tầng |
| `data/ClimateState.kt` | `data class` mô tả trạng thái điều hòa | Model |
| `data/ClimateRepository.kt` | `interface`: đọc/ghi trạng thái | Model |
| `data/FakeClimateRepository.kt` | Bản giả lập, giữ trạng thái trong RAM | Model |
| `ui/climate/ClimateViewModel.kt` | Giữ trạng thái màn hình, kiểm tra giới hạn | ViewModel |
| `ui/climate/ClimateScreen.kt` | `ClimateScreen`, `ClimateContent`, theme, Preview | View |
| `service/*.kt`, `ui/services/*.kt` | Ba service mẫu và màn hình Service Lab, xem [`09-services.md`](09-services.md) | Ngoài MVVM |

Thư mục `java/` chứa cả file `.kt`. Đây là quy ước cũ, Kotlin và Java dùng chung thư mục này.

Đường dẫn thư mục phải khớp với `package`. Ví dụ `package com.example.climate.data` nằm trong `com/example/climate/data/`.

## Tài nguyên trong `src/main/res/`

| File | Nội dung |
|---|---|
| `values/strings.xml` | Mọi chữ hiển thị. Code gọi qua `R.string.xxx` |
| `values/themes.xml` | Theme XML cho cửa sổ ở chế độ sáng |
| `values-night/themes.xml` | Theme XML cho chế độ tối. Hệ thống tự chọn thư mục `-night` khi tối |
| `drawable/ic_launcher.xml` | Icon app dạng vector |

Lúc build, Gradle sinh class `R` chứa ID số nguyên cho mỗi tài nguyên. Cách này giống việc sinh file header từ tài nguyên trong một số hệ build C++.

## Thư mục test

| Thư mục | Chạy ở đâu | Lệnh |
|---|---|---|
| `src/test/` | JVM trên máy build | `./gradlew testDebugUnitTest` |
| `src/androidTest/` | Thiết bị/emulator, đóng thành APK test riêng | `./gradlew connectedDebugAndroidTest` |

Chi tiết ở [`06-test.md`](06-test.md).

## Lỗi người mới hay mắc

**1. Ghi số phiên bản thẳng vào `build.gradle.kts`**

Sai:
```kotlin
implementation("androidx.activity:activity-compose:1.13.0")
```
Đúng (lấy từ catalog):
```kotlin
implementation(libs.androidx.activity.compose)
```

**2. Hiểu nhầm `compileSdk` là phiên bản Android đích**

Sai: "compileSdk 37 thì app chỉ chạy trên Android 17".
Đúng: thiết bị thấp nhất là `minSdk = 29`. Hành vi runtime theo `targetSdk = 34`.

**3. Commit `local.properties` hoặc thư mục `build/`**

Hai thứ này phụ thuộc máy và đã nằm trong `.gitignore`. Giống việc không commit thư mục build của CMake.

**4. Đặt file sai thư mục so với `package`**

Kotlin vẫn biên dịch được, nhưng lint cảnh báo và người đọc khó tìm. Luôn để thư mục khớp với `package`.
