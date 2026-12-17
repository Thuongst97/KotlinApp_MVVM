# 02. Đọc source để biết test cái gì, ở đâu

Mục tiêu: với mỗi yêu cầu trong spec, biết **Composable nào** vẽ nó, **tìm nó bằng tag nào**, và **dựng nó trong test thế nào**.

## 1. Tìm màn hình

```bash
grep -rn "@Composable" app/src/main/java | grep -i "fun .*\(Screen\|Content\)"
```

```bash
grep -rn "setContent" app/src/main/java
```

Mẫu thường gặp (và là mẫu của ClimateDemo):

| Composable | Đặc điểm | Dùng trong test |
|---|---|---|
| `XxxScreen(vm: XxxViewModel)` | Lấy state bằng `collectAsStateWithLifecycle()`, nối callback vào ViewModel | Test **luồng** qua Activity (`createAndroidComposeRule<MainActivity>()`) |
| `XxxContent(state, onA, onB, modifier)` | Chỉ vẽ, không biết ViewModel | Test **UX chính**: `createComposeRule()` + `setContent { XxxContent(stateChoSẵn, ...) }` |
| `@Preview` | Các state mẫu designer quan tâm | Gợi ý **các biến thể cần test** |

Nếu màn hình **không** tách Content (ví dụ Composable gọi thẳng ViewModel bên trong), báo người dùng: test UX vẫn viết được qua Activity, nhưng khó dựng state tùy ý. Đề xuất tách `XxxContent` (state hoisting) và hỏi trước khi sửa.

## 2. Đọc tham số của Content

Ví dụ ClimateDemo (`app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`):

```kotlin
@Composable
fun ClimateContent(
    state: ClimateState,
    onPowerClick: () -> Unit,
    onTempChange: (Int) -> Unit,
    onFanChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
```

Từ đây biết:
- State là `ClimateState`. Mở `data/ClimateState.kt` để biết các trường và giá trị mặc định. Mỗi trường là một chiều của các biến thể cần test.
- Ba callback cho test tương tác: ghi lại lời gọi vào một `mutableListOf<String>()`.

## 3. Tìm testTag đã có

```bash
grep -rn "testTag" app/src/main/java
```

```bash
grep -rn "object .*TestTags" app/src/main/java
```

ClimateDemo có:

```kotlin
object ClimateTestTags {
    const val POWER_BUTTON = "power_button"
    const val STATUS_TEXT = "status_text"
    const val SIMULATED_LABEL = "simulated_label"
    const val TEMPERATURE_VALUE = "temperature_value"
    const val TEMP_UP = "temp_up"
    const val TEMP_DOWN = "temp_down"
    const val FAN_VALUE = "fan_value"
    const val FAN_UP = "fan_up"
    const val FAN_DOWN = "fan_down"
}
```

Đánh dấu trong spec: phần tử nào **đã có tag**, phần tử nào **cần thêm**.

Chú ý tag gắn **ở đâu**:
- `power_button` gắn trên `Button`, nên đo được kích thước vùng bấm.
- `temperature_value` gắn trên `Text`, nên đọc được chữ và cỡ chữ.
- Tag trên `Button` thì **không** đọc được cỡ chữ của `Text` bên trong. Muốn đọc thì cần tag riêng cho `Text`, hoặc dùng `onChildren()` (xem file 03).

## 4. Chữ hiển thị

```bash
cat app/src/main/res/values/strings.xml
```

Ghép mỗi text trong Figma với một `R.string.xxx`. Nếu Figma có chữ mà `strings.xml` không có, hoặc khác chữ (sai dấu, khác hoa thường), thì đó là **lệch thiết kế**: ghi vào spec, test sẽ bắt.

Chuỗi có tham số (`%1$d°C`) thì test dùng `context.getString(R.string.temperature_value, 22)`.

## 5. Theme, màu, kích thước

```bash
grep -rn "colorScheme\|darkColorScheme\|lightColorScheme\|isSystemInDarkTheme" app/src/main/java
```

```bash
grep -rn "\.dp\b\|\.sp\b" app/src/main/java/com/example/climate/ui
```

- Theme có tham số `darkTheme: Boolean = isSystemInDarkTheme()` thì test truyền `darkTheme = true/false` trực tiếp, **hoặc** dùng `DeviceConfigurationOverride.DarkMode(true)` để thử đường "hệ thống đổi sang tối".
- Hằng số kích thước trong source (ví dụ `MinTouchTarget = 76.dp`) chỉ để **tham khảo**. Test phải lấy số từ **Figma** (bước 1), không import hằng số của app. Nếu import, test luôn xanh kể cả khi app sai thiết kế.

## 6. Thư viện test

Mở `app/build.gradle.kts` và `gradle/libs.versions.toml`. Cần có:

```kotlin
androidTestImplementation(platform(libs.androidx.compose.bom))
androidTestImplementation(libs.androidx.compose.ui.test.junit4)
androidTestImplementation(libs.androidx.test.ext.junit)
androidTestImplementation(libs.androidx.test.runner)
debugImplementation(libs.androidx.compose.ui.test.manifest)
```

và `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"` trong `defaultConfig`.

- `ui-test-manifest` cung cấp Activity rỗng cho `createComposeRule()`. Thiếu nó thì test lỗi lúc chạy: "No activities found" / không resolve được `ComponentActivity`.
- `DeviceConfigurationOverride`, `captureToImage` có sẵn trong `ui-test` (đi kèm `ui-test-junit4`), không cần thêm thư viện.
- Thư viện screenshot test (Roborazzi, Paparazzi, Compose Preview Screenshot Testing) **không** có trong ClimateDemo. Chỉ dùng nếu project đã có, hoặc người dùng đồng ý thêm.

## 7. Kết quả của bước này

Một bảng nháp (sẽ vào `ux-spec.md`):

| Phần tử Figma | Composable | testTag | Có sẵn? | Dựng bằng |
|---|---|---|---|---|
| Button/Power | `HeaderRow` → `Button` | `power_button` | ✔ | `ClimateContent` |
| Text/Temperature | `TemperaturePanel` → `Text` | `temperature_value` | ✔ | `ClimateContent` |
| Text/Title "Điều hòa" | `HeaderRow` → `Text` | — | ✘ cần thêm `TITLE` | `ClimateContent` |
