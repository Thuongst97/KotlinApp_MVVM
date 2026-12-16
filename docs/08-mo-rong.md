# 08. Mở rộng

File này **chỉ hướng dẫn**. Những gì mô tả ở đây **chưa có** trong app. Code mẫu bên dưới là phác thảo để hiểu hướng đi, không phải source của project.

---

## 1. Thay `FakeClimateRepository` bằng `CarPropertyManager`

**`CarPropertyManager`** là API của AAOS để đọc/ghi các thuộc tính của xe (VHAL property), như nhiệt độ cài đặt, tốc độ quạt, trạng thái bật/tắt HVAC. Nó nằm trong thư viện `android.car`.

### Vì sao kiến trúc hiện tại đã sẵn sàng

ViewModel chỉ biết interface `ClimateRepository`. Muốn đọc xe thật, bạn viết class mới implement interface đó và đổi **một dòng** trong `MainActivity.kt`:

```kotlin
// Hiện tại
ClimateViewModel.factory(FakeClimateRepository())
// Sau này
ClimateViewModel.factory(CarClimateRepository(carPropertyManager))
```

ViewModel, UI và unit test không phải sửa.

### Phải đổi interface sang dạng "lắng nghe"

`FakeClimateRepository` chỉ đổi khi app ghi. Xe thật thì **tự đổi**: người ngồi sau vặn núm, hoặc hệ thống tự hạ quạt. Vì vậy repository thật cần **phát** thay đổi, không chỉ trả lời `getState()`:

```kotlin
// Phác thảo, KHÔNG có trong app
interface ClimateRepository {
    val state: StateFlow<ClimateState>          // xe đổi → phát giá trị mới
    suspend fun setPower(on: Boolean)
    suspend fun setTemperature(celsius: Int)
    suspend fun setFanLevel(level: Int)
}
```

ViewModel khi đó **chuyển tiếp** `repository.state` thay vì tự giữ `MutableStateFlow`. Lệnh ghi chạy trong `viewModelScope.launch { ... }`, vì ghi xuống xe có thể mất thời gian.

### Phác thảo `CarClimateRepository`

```kotlin
// Phác thảo, KHÔNG có trong app, cần quyền hệ thống mới chạy được
class CarClimateRepository(
    private val cpm: CarPropertyManager,
) : ClimateRepository {

    private val _state = MutableStateFlow(ClimateState())
    override val state: StateFlow<ClimateState> = _state.asStateFlow()

    private val callback = object : CarPropertyManager.CarPropertyEventCallback {
        override fun onChangeEvent(value: CarPropertyValue<*>) {
            when (value.propertyId) {
                VehiclePropertyIds.HVAC_POWER_ON ->
                    _state.update { it.copy(isOn = value.value as Boolean) }
                VehiclePropertyIds.HVAC_TEMPERATURE_SET ->
                    _state.update { it.copy(temperatureC = (value.value as Float).roundToInt()) }
                VehiclePropertyIds.HVAC_FAN_SPEED ->
                    _state.update { it.copy(fanLevel = value.value as Int) }
            }
        }
        override fun onErrorEvent(propertyId: Int, areaId: Int) { /* ghi log, báo UI */ }
    }

    // Đăng ký callback cho từng property... (registerCallback / subscribePropertyEvents)

    override suspend fun setTemperature(celsius: Int) {
        cpm.setFloatProperty(VehiclePropertyIds.HVAC_TEMPERATURE_SET, DRIVER_AREA_ID, celsius.toFloat())
    }
    // ...
}
```

Những điểm phải tự tìm hiểu khi làm thật:
- **Area ID**: HVAC là thuộc tính theo **vùng** (ghế lái, ghế phụ, hàng sau). Phải đọc `CarPropertyConfig` để biết xe có vùng nào.
- **Giới hạn thật**: lấy min/max từ `CarPropertyConfig` của xe, không hard-code 16–28.
- **Đơn vị**: `HVAC_TEMPERATURE_SET` là `Float` độ C. Xe có thể dùng bước 0.5.
- Thêm `useLibrary("android.car")` vào khối `android { }` của `app/build.gradle.kts` để biên dịch với API `android.car`.

### Quyền `CONTROL_CAR_CLIMATE`: vì sao APK thường không dùng được

Đọc và ghi các property HVAC cần quyền **`android.car.permission.CONTROL_CAR_CLIMATE`**.

Quyền này có protection level **`signature|privileged`**, nghĩa là hệ thống chỉ cấp cho:
- app **ký bằng platform key** (cùng khóa ký với firmware của xe), hoặc
- app **privileged**: được cài sẵn trong phân vùng hệ thống (`/system/priv-app` hoặc `/product/priv-app`...) **và** có tên trong file allowlist quyền privileged của firmware.

Một APK cài bằng `adb install` như ClimateDemo không thỏa điều kiện nào. Khai báo `<uses-permission>` trong Manifest thì app vẫn cài được, nhưng quyền **không được cấp**. Khi gọi API, app nhận `SecurityException`. Người dùng cũng không thể bấm "Cho phép" như quyền camera, vì đây không phải quyền runtime.

Lý do thiết kế: điều hòa ảnh hưởng tới an toàn (sương mù kính lái, nhiệt độ khoang) nên chỉ hãng xe hoặc app được hãng tích hợp mới được điều khiển.

Con đường thực tế:
- Làm việc với **hãng xe/nhà cung cấp firmware** để app được ký platform key hoặc đưa vào image dưới dạng privileged app.
- Hoặc dùng **AAOS emulator** tự build từ AOSP (`lunch sdk_car_x86_64-...`), khi đó bạn có platform key của chính bản build đó.

Đây là lý do app mẫu này **chỉ dùng dữ liệu giả lập**.

---

## 2. Thêm Hilt

**Hilt** là thư viện **dependency injection** (DI): nó tự tạo object và tự truyền vào constructor, thay cho việc tự viết factory như `ClimateViewModel.factory(...)`.

### Khi nào nên thêm

App này chỉ có 1 ViewModel và 1 repository, truyền bằng tay rất rõ ràng. Hilt có ích khi có nhiều màn hình cùng dùng chung repository, hoặc cây dependency sâu (repository cần `CarPropertyManager`, cái đó cần `Car`...).

### Các bước

1. **Plugin**: thêm `com.google.dagger.hilt.android` và **KSP** (`com.google.devtools.ksp`) vào `gradle/libs.versions.toml` và `build.gradle.kts`. Thêm dependency `hilt-android`, `hilt-compiler` (qua `ksp(...)`), và `androidx.hilt:hilt-lifecycle-viewmodel-compose` nếu lấy ViewModel trong Compose. Tra phiên bản tương thích với Kotlin/KSP đang dùng trên trang chính thức của Dagger/Hilt.

2. **Class `Application`**:
   ```kotlin
   @HiltAndroidApp
   class ClimateApp : Application()
   ```
   rồi khai báo `android:name=".ClimateApp"` trong thẻ `<application>` của Manifest.

3. **Module** để chỉ cho Hilt dùng implementation nào cho interface:
   ```kotlin
   @Module
   @InstallIn(SingletonComponent::class)
   abstract class RepositoryModule {
       @Binds @Singleton
       abstract fun bindClimateRepository(impl: FakeClimateRepository): ClimateRepository
   }
   ```
   `FakeClimateRepository` cần constructor có `@Inject`.

4. **ViewModel**:
   ```kotlin
   @HiltViewModel
   class ClimateViewModel @Inject constructor(
       private val repository: ClimateRepository,
   ) : ViewModel()
   ```
   Xóa hàm `factory`, vì Hilt lo việc này.

5. **Activity**: thêm `@AndroidEntryPoint` vào `MainActivity`. `by viewModels()` không cần khối `{ ... }` nữa.

6. **Unit test không đổi**: vẫn `ClimateViewModel(FakeClimateRepository())`. Đây là lợi ích của constructor injection: test không cần Hilt.

---

## 3. Thêm màn hình thứ hai

Ví dụ: màn hình **"Cài đặt"** cho chọn đơn vị °C/°F.

### Cách đơn giản, không cần thư viện

Giữ một biến "đang ở màn hình nào" và dùng `when` để vẽ:

```kotlin
// Phác thảo, KHÔNG có trong app
enum class Screen { Climate, Settings }

@Composable
fun AppRoot(climateVm: ClimateViewModel, settingsVm: SettingsViewModel) {
    var current by rememberSaveable { mutableStateOf(Screen.Climate) }
    when (current) {
        Screen.Climate  -> ClimateScreen(climateVm, onOpenSettings = { current = Screen.Settings })
        Screen.Settings -> SettingsScreen(settingsVm, onBack = { current = Screen.Climate })
    }
}
```

- `rememberSaveable` (không phải `remember`) để giữ màn hình đang mở khi Activity bị tạo lại (đổi sáng/tối).
- Mỗi màn hình có **ViewModel riêng** và cặp `XxxScreen(vm)` + `XxxContent(state, ...)` riêng, giống mẫu hiện tại.
- Cần tự xử lý nút Back của hệ thống bằng `BackHandler { current = Screen.Climate }`.

### Cách chuẩn: Navigation Compose

Khi có từ 3 màn hình trở lên, hoặc cần truyền tham số giữa các màn hình, nên dùng thư viện **Navigation Compose** (`androidx.navigation:navigation-compose`). Thư viện này lo back stack, nút Back và ViewModel theo từng màn hình. Tra hướng dẫn chính thức "Navigation with Compose" trên developer.android.com.

### Dữ liệu dùng chung giữa hai màn hình

Nếu màn Cài đặt đổi °C/°F mà màn Điều hòa phải đổi theo, thì **không** truyền ViewModel này sang ViewModel kia. Hãy tạo một repository dùng chung (ví dụ `SettingsRepository` phát `StateFlow<TemperatureUnit>`), rồi đưa nó vào **cả hai** ViewModel qua constructor.

---

## 4. Bài tập

Làm theo thứ tự. Mỗi bài: sửa code, thêm test, chạy `./gradlew testDebugUnitTest lintDebug`.

### Bài 1 (dễ): Nút "Đặt lại"

Thêm nút "Đặt lại" đưa nhiệt độ về 22°C và quạt về mức 1. Nút chỉ dùng được khi điều hòa đang bật.

Gợi ý:
- Thêm `fun onResetClick()` vào `ClimateViewModel`. Dùng giá trị mặc định của `ClimateState()`, đừng gõ lại 22 và 1.
- Thêm tham số `onResetClick: () -> Unit` cho `ClimateContent`, chữ mới trong `strings.xml`, và một `testTag` mới.
- Unit test: bật, tăng lên 25, đặt lại, kiểm tra 22. Đang tắt thì đặt lại không có tác dụng.
- Sửa 3 `@Preview` và `ClimateContentTest` cho khớp tham số mới. Trình biên dịch sẽ chỉ ra chỗ cần sửa.

### Bài 2 (trung bình): Chế độ lấy gió trong/ngoài

Thêm `isRecirculation: Boolean = false` vào `ClimateState`, với một nút bật/tắt chế độ lấy gió trong.

Yêu cầu:
- Đang tắt điều hòa thì không đổi được, cả ở UI lẫn ViewModel.
- Nút hiển thị rõ trạng thái hiện tại (ví dụ đổi chữ "Gió trong"/"Gió ngoài", hoặc dùng `FilterChip` với `selected`).
- Có unit test và một UI test trong `ClimateScreenTest`, cộng thêm một Preview.
- Mở Layout Inspector, kiểm tra khi bấm nút lấy gió thì `Text` nhiệt độ được **skip** (xem mục 8, 9 của [`04-compose-ve-ui.md`](04-compose-ve-ui.md)).

### Bài 3 (khó): Giả lập độ trễ của xe

Xe thật không đổi ngay: lệnh đi qua CAN/VHAL mất vài trăm mili giây. Hãy đổi `FakeClimateRepository` cho giống thật hơn:

- Đổi interface theo phác thảo ở mục 1 (`val state: StateFlow<ClimateState>` + các hàm `suspend`).
- Trong fake, mỗi lệnh ghi `delay(300)` rồi mới cập nhật `state`.
- ViewModel gọi repository trong `viewModelScope.launch { ... }`, và chuyển tiếp `repository.state` ra `uiState`.
- Trong lúc chờ, UI hiện "Đang gửi lệnh..." (gợi ý: thêm `isPending` vào state của **màn hình**, không thêm vào `ClimateState` của xe).
- Unit test dùng `kotlinx-coroutines-test`: `runTest`, `advanceTimeBy(300)`, và `Dispatchers.setMain(StandardTestDispatcher())` trong `@Before` (vì `viewModelScope` chạy trên Main). Kiểm tra: ngay sau khi bấm thì vẫn 22, sau 300ms mới là 23.
- Câu hỏi suy nghĩ: người dùng bấm "+" 3 lần thật nhanh thì kết quả nên là 25 hay 23? Code của bạn cho ra bao nhiêu, và vì sao?
