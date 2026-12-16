# 06. Test

App có hai loại test. **Unit test** kiểm tra một class đơn lẻ trên máy build. **UI test** chạy app thật trên thiết bị và bấm vào màn hình.

## Khác nhau thế nào

| | Unit test | Compose UI test |
|---|---|---|
| Thư mục | `app/src/test/` | `app/src/androidTest/` |
| Chạy ở đâu | JVM trên máy build (Linux/macOS/Windows) | Thiết bị hoặc emulator Android |
| Kiểm tra gì | `ClimateViewModel` (luật nghiệp vụ) | Màn hình: chữ hiện đúng, nút bật/tắt đúng, bấm gọi đúng hàm |
| Tốc độ | Vài giây cho cả bộ | Chậm hơn: cài 2 APK, mở Activity |
| Lệnh | `./gradlew testDebugUnitTest` | `./gradlew connectedDebugAndroidTest` |
| Thư viện | JUnit 4 | JUnit 4 + `androidx.compose.ui:ui-test-junit4` + AndroidX Test |
| Tương đương C++ | GoogleTest chạy trên host | Test HIL/trên target, dùng công cụ tự động hóa UI |

Kết quả nằm ở:
- Unit test: `app/build/reports/tests/testDebugUnitTest/index.html`
- UI test: `app/build/reports/androidTests/connected/` (khi chạy qua Gradle)

## Vì sao MVVM giúp test dễ

1. **ViewModel không phụ thuộc Android UI** (không import Compose, không giữ Context). Vì vậy nó chạy được trên JVM thường, không cần emulator. Gần 100% luật nghiệp vụ được test trong vài giây.
2. **Repository là interface và được truyền qua constructor.** Test tự tạo `FakeClimateRepository` rồi kiểm tra cả những gì được ghi xuống. Giống viết mock cho interface trong GoogleTest.
3. **`ClimateContent` không biết ViewModel.** UI test có thể đưa vào một state bất kỳ (kể cả trạng thái khó tạo bằng tay) và chỉ kiểm tra phần vẽ.
4. **Mỗi tầng test riêng một việc**, nên khi test hỏng là biết ngay tầng nào sai.

```
                  ClimateViewModelTest            ClimateContentTest        ClimateScreenTest
                  (JVM)                           (thiết bị)                (thiết bị)
View              ─                               ✔ (state cho sẵn)          ✔
ViewModel         ✔                               ─                          ✔
Repository        ✔ (Fake)                        ─                          ✔ (Fake)
```

---

## Unit test: `ClimateViewModelTest`

📄 `app/src/test/java/com/example/climate/ui/climate/ClimateViewModelTest.kt`
```kotlin
class ClimateViewModelTest {

    private lateinit var repository: FakeClimateRepository
    private lateinit var viewModel: ClimateViewModel

    // Chạy trước MỖI test để các test không ảnh hưởng nhau
    @Before
    fun setUp() {
        repository = FakeClimateRepository()
        viewModel = ClimateViewModel(repository)
    }

    // Đọc giá trị hiện tại cho gọn
    private val state: ClimateState
        get() = viewModel.uiState.value
```

- `@Before` giống `SetUp()` của GoogleTest fixture. Mỗi test có repository và ViewModel **mới**.
- `state` là property có **getter tự viết**. Mỗi lần đọc `state` là đọc `viewModel.uiState.value` mới nhất.
- Đọc `uiState.value` trực tiếp là **đúng trong test**. Test chỉ cần giá trị hiện tại, không cần theo dõi thay đổi. Điều này khác với Composable (xem lỗi d trong [`04-compose-ve-ui.md`](04-compose-ve-ui.md)).
- Test không cần coroutine hay `Dispatchers`. ViewModel cập nhật `StateFlow` **đồng bộ**, ngay trong lời gọi hàm.

### Cách đọc một test: Arrange – Act – Assert

📄 `app/src/test/java/com/example/climate/ui/climate/ClimateViewModelTest.kt`
```kotlin
    @Test
    fun temperature_neverAboveMax() {
        viewModel.onPowerClick()
        repeat(20) { viewModel.onTempChange(+1) }
        assertEquals(ClimateViewModel.MAX_TEMP_C, state.temperatureC)
        assertEquals(28, state.temperatureC)
    }
```

1. **Arrange**: bật điều hòa (`onPowerClick()`). Không bật thì `onTempChange` bị từ chối và test không kiểm tra được giới hạn.
2. **Act**: bấm "+" 20 lần, nhiều hơn khoảng 22 → 28.
3. **Assert**: phải dừng ở 28. `assertEquals(expected, actual)` giống `EXPECT_EQ`. Test so với cả hằng số **và** con số 28 trong yêu cầu, để nếu ai đổi hằng số thì test báo ngay.

Tên test dạng `điều_kiện_kếtQuả` để khi hỏng, báo cáo tự giải thích.

### Danh sách unit test

| Test | Kiểm tra yêu cầu |
|---|---|
| `defaultState_isOff_22Degrees_fanLevel1` | Mặc định tắt, 22°C, quạt 1 |
| `powerClick_togglesOnAndOff` | Bật/tắt đổi đúng trạng thái |
| `powerClick_isWrittenToRepository` | Thay đổi được ghi xuống repository |
| `tempChange_stepsByOneDegree` | Mỗi lần đổi đúng 1 độ |
| `temperature_neverAboveMax` | Không vượt 28 |
| `temperature_neverBelowMin` | Không dưới 16 |
| `fan_neverAboveMax` | Quạt không vượt 5 |
| `fan_neverBelowMin` | Quạt không dưới 1 |
| `whenOff_temperatureAndFanCannotChange` | Tắt thì không chỉnh được, repository không bị ghi |
| `whenTurnedOffAgain_changesAreRejected` | Bật, chỉnh, tắt lại: vẫn bị từ chối |
| `initialState_isReadFromRepository` | ViewModel lấy trạng thái đầu từ repository |

📄 `app/src/test/java/com/example/climate/ui/climate/ClimateViewModelTest.kt`
```kotlin
    @Test
    fun whenOff_temperatureAndFanCannotChange() {
        // Mặc định đang tắt
        viewModel.onTempChange(+1)
        viewModel.onTempChange(-1)
        viewModel.onFanChange(+1)

        assertEquals(22, state.temperatureC)
        assertEquals(1, state.fanLevel)
        // Repository cũng không bị ghi
        assertEquals(ClimateState(), repository.getState())
    }
```

Test này gọi thẳng ViewModel, **bỏ qua UI**. Nó chứng minh luật "tắt thì không chỉnh" vẫn đúng kể cả khi UI quên disable nút.

---

## Compose UI test

### `testTag`: cách tìm phần tử

**`testTag`** là nhãn gắn vào một Composable để test tìm đúng nó. Nó không hiện lên màn hình.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
object ClimateTestTags {
    const val POWER_BUTTON = "power_button"
    const val STATUS_TEXT = "status_text"
    const val SIMULATED_LABEL = "simulated_label"
    const val TEMPERATURE_VALUE = "temperature_value"
```

UI và test dùng **chung** hằng số này, nên không thể gõ sai chính tả. Test tìm phần tử bằng tag chứ không bằng chữ hiển thị. Đổi "Bật" thành "ON" thì test vẫn tìm được nút.

Các thao tác chính:

| API | Ý nghĩa |
|---|---|
| `composeRule.onNodeWithTag(tag)` | Tìm **đúng một** node có tag này (không thấy hoặc thấy 2 thì báo lỗi) |
| `.performClick()` | Bấm vào node |
| `.assertTextEquals(text)` | Chữ của node phải đúng bằng `text` |
| `.assertIsEnabled()` / `.assertIsNotEnabled()` | Nút bật/bị vô hiệu hóa |
| `.assertIsDisplayed()` | Node đang hiện trên màn hình |

Compose test **tự chờ** UI ổn định (recomposition xong) trước mỗi lần assert. Không cần `sleep`.

### `ClimateScreenTest`: cả màn hình thật

📄 `app/src/androidTest/java/com/example/climate/ClimateScreenTest.kt`
```kotlin
    // Mở MainActivity trước mỗi test và cho phép tìm phần tử Compose bên trong nó
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    // Lấy chữ từ strings.xml thay vì gõ cứng, để đổi ngôn ngữ không làm hỏng test
    private fun string(id: Int, vararg args: Any): String =
        composeRule.activity.getString(id, *args)
```

- `createAndroidComposeRule<MainActivity>()` mở **MainActivity thật** trước mỗi test. App có đủ ba tầng: View → ViewModel → `FakeClimateRepository`.
- Import từ gói `androidx.compose.ui.test.junit4.v2`. Đây là API mới. Bản cũ (không có `v2`) đã bị deprecate trong Compose 1.13.
- `string(...)` lấy chữ từ `strings.xml`. `*args` là "spread": trải mảng thành danh sách tham số, giống `std::forward<Args>(args)...`.

**Test 1: Khi tắt, hiện "Đang tắt" và các nút chỉnh bị vô hiệu hóa**

📄 `app/src/androidTest/java/com/example/climate/ClimateScreenTest.kt`
```kotlin
    @Test
    fun whenOff_showsOffStatus_andAdjustButtonsDisabled() {
        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT)
            .assertTextEquals(string(R.string.status_off))
        composeRule.onNodeWithTag(ClimateTestTags.SIMULATED_LABEL).assertIsDisplayed()

        composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).assertIsNotEnabled()
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_DOWN).assertIsNotEnabled()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_UP).assertIsNotEnabled()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_DOWN).assertIsNotEnabled()
        // Nút nguồn thì phải luôn bấm được
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).assertIsEnabled()
    }
```

Test này cũng kiểm tra dòng "Dữ liệu giả lập" luôn hiện.

**Test 2: Bấm bật rồi bấm "+", màn hình hiện 23 độ**

📄 `app/src/androidTest/java/com/example/climate/ClimateScreenTest.kt`
```kotlin
    @Test
    fun turnOn_thenPressPlus_shows23Degrees() {
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()

        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE)
            .assertTextEquals(string(R.string.temperature_value, 23))
    }
```

Đây chính là luồng trong [`03-luong-du-lieu.md`](03-luong-du-lieu.md), được kiểm tra tự động.

**Test 3: Tạo lại Activity, trạng thái giữ nguyên**

📄 `app/src/androidTest/java/com/example/climate/ClimateScreenTest.kt`
```kotlin
        // Giống lúc xe đổi sáng/tối: Activity bị hủy và tạo mới, ViewModel được giữ
        composeRule.activityRule.scenario.recreate()
```

`scenario.recreate()` hủy Activity rồi tạo lại, đúng như khi đổi cấu hình (sáng/tối). Sau đó test kiểm tra vẫn "Đang bật", 23°C, quạt mức 2. Test này hỏng ngay nếu ai đó đổi `by viewModels { ... }` thành tự `new` ViewModel.

### `ClimateContentTest`: chỉ phần vẽ

📄 `app/src/androidTest/java/com/example/climate/ClimateContentTest.kt`
```kotlin
    // Ghi lại mọi lần callback được gọi, theo thứ tự
    private val events = mutableListOf<String>()

    private fun setContent(state: ClimateState) {
        composeRule.setContent {
            ClimateTheme {
                ClimateContent(
                    state = state,
                    onPowerClick = { events += "power" },
                    onTempChange = { delta -> events += "temp$delta" },
                    onFanChange = { delta -> events += "fan$delta" },
                )
            }
        }
    }
```

- `createComposeRule()` mở một Activity **rỗng**. Ta tự đặt nội dung bằng `setContent`. Không có MainActivity, ViewModel hay repository.
- Callback **ghi lại** vào danh sách `events`. Đây là "spy" tự viết, giống mock với `EXPECT_CALL` nhưng đơn giản hơn.

📄 `app/src/androidTest/java/com/example/climate/ClimateContentTest.kt`
```kotlin
    @Test
    fun eachButton_callsMatchingCallback() {
        setContent(ClimateState(isOn = true))

        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_DOWN).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_UP).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_DOWN).performClick()

        assertEquals(listOf("power", "temp1", "temp-1", "fan1", "fan-1"), events)
    }
```

Mỗi nút phải gọi **đúng** callback với **đúng** tham số. Nếu ai đó nối nhầm nút "+" quạt vào `onTempChange`, test này bắt được.

Chú ý: state ở đây **không đổi** sau khi bấm, vì không có ViewModel. Màn hình vẫn hiện như cũ. Đó là đúng thiết kế: `ClimateContent` chỉ báo sự kiện, không tự đổi state.

| Test | Kiểm tra |
|---|---|
| `showsGivenState` | Vẽ đúng số từ state cho sẵn (19°C, mức 4) |
| `eachButton_callsMatchingCallback` | Mỗi nút gọi đúng callback, đúng tham số |
| `whenOff_onlyPowerCallbackFires` | Khi tắt, bấm nút chỉnh không gọi callback, chỉ nút nguồn gọi |

---

## Chạy test

Unit test:

```bash
./gradlew testDebugUnitTest
```

Chỉ chạy một test:

```bash
./gradlew testDebugUnitTest --tests "com.example.climate.ui.climate.ClimateViewModelTest.temperature_neverAboveMax"
```

UI test qua Gradle (cần một thiết bị kết nối, xem [`07-cai-len-aaos.md`](07-cai-len-aaos.md)):

```bash
./gradlew connectedDebugAndroidTest
```

Chỉ build APK test mà không chạy (khi không có thiết bị):

```bash
./gradlew assembleDebugAndroidTest
```

## Lỗi người mới hay mắc

**1. Quên bật điều hòa trước khi test giới hạn**

Sai:
```kotlin
repeat(20) { viewModel.onTempChange(+1) }
assertEquals(28, state.temperatureC)       // hỏng: vẫn 22 vì đang tắt
```
Đúng: gọi `viewModel.onPowerClick()` trước, như trong `temperature_neverAboveMax`.

**2. Tìm phần tử bằng chữ gõ cứng**

Sai:
```kotlin
composeRule.onNodeWithText("Bật").performClick()
```
Đổi chữ hoặc đổi ngôn ngữ là test hỏng. Hai node cùng chữ "+" (nhiệt độ và quạt) cũng làm test lỗi "tìm thấy 2 node". Đúng:
```kotlin
composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).performClick()
```

**3. Dùng `Thread.sleep` để chờ UI**

Sai:
```kotlin
composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()
Thread.sleep(1000)
```
Compose test đã tự đồng bộ. `sleep` chỉ làm test chậm và chập chờn.

**4. Cho test phụ thuộc lẫn nhau**

Sai: test B giả định test A đã bật điều hòa trước đó. JUnit không đảm bảo thứ tự chạy. Đúng: mỗi test tự chuẩn bị, `@Before` tạo object mới, và `composeRule` mở Activity mới cho mỗi test.

**5. Viết unit test cho ViewModel mà cần emulator**

Nếu thấy cần emulator mới test được ViewModel, nghĩa là ViewModel đang phụ thuộc thứ không nên phụ thuộc (Context, Compose). Hãy sửa thiết kế thay vì chuyển test sang `androidTest`.
