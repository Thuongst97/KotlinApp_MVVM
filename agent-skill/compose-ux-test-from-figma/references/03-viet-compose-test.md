# 03. Viết Compose test kiểm tra UX/UI

Hướng dẫn chi tiết, theo đúng thứ tự viết. Phần lớn đoạn code dưới đây lấy nguyên văn từ [`../templates/ClimateUxTest.kt`](../templates/ClimateUxTest.kt). Các đoạn còn lại (cây unmerged, `printToLog`, `closeTo`, đo khoảng cách, `mutableStateOf`, `mainClock`, các override khác) đã được biên dịch thử riêng. Tất cả **build thành công** với Compose BOM 2026.12.00 (Compose UI 1.13.1).

---

## 1. Compose test hoạt động thế nào

- Compose dựng song song với cây UI một **cây semantics**: mỗi node mang thông tin như chữ, testTag, enabled, mô tả, hành động bấm được, kích thước.
- Test **tìm node** trong cây semantics (finder), **kiểm tra** thuộc tính (assertion), và **thao tác** lên nó (action).
- Trước mỗi assertion/action, test rule **tự chờ UI rảnh** (recomposition, layout xong). Không cần `Thread.sleep`.
- Test chạy trên **thiết bị/emulator** (thư mục `androidTest`), dưới dạng instrumentation test.

```
finder                     →  assertion / action
onNodeWithTag("temp_up")   →  .assertIsNotEnabled()
                           →  .performClick()
```

---

## 2. Khung một file test

```kotlin
package com.example.climate.ux

@RunWith(AndroidJUnit4::class)
class ClimateUxTest {

    /** Giá trị đọc từ Figma (frame "Climate / Landscape"). Thay bằng số thật của thiết kế. */
    private object FigmaSpec {
        val MinTouchTarget = 76.dp          // node "Button/Power": min height 76
        val StepButtonSize = 96.dp          // node "Button/Step": 96 x 96
        val BodyFontSize = 24.sp            // text style "Body/Large"
        val TemperatureFontSize = 120.sp    // text style "Display/Temperature"
        val SmallestCarScreen = DpSize(1024.dp, 600.dp)
        const val LargeFontScale = 1.3f
    }

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun string(id: Int, vararg args: Any): String = context.getString(id, *args)
```

Các điểm then chốt:
- **`FigmaSpec`** gom mọi con số từ Figma. Mỗi dòng có comment tên node/token. Khi thiết kế đổi, chỉ sửa ở đây.
- **Không** import hằng số kích thước từ source của app (ví dụ `MinTouchTarget` trong `ClimateScreen.kt`). Nếu import, test và app cùng sai thì test vẫn xanh.
- **`createComposeRule()`** từ `androidx.compose.ui.test.junit4.v2`. Nó mở một Activity rỗng, ta tự `setContent`. Dùng cho test UX với state cho sẵn.
- **`createAndroidComposeRule<MainActivity>()`** (cũng từ `.v2`) mở Activity thật. Chỉ dùng khi test **luồng** qua ViewModel, ví dụ bấm bật rồi "+" thì thấy 23°C, hoặc `activityRule.scenario.recreate()`.
- Bản `v2` dùng `StandardTestDispatcher`: coroutine được **xếp hàng** thay vì chạy ngay. Assertion vẫn tự chờ rảnh. Nhưng nếu đọc giá trị bằng code Kotlin thường (không qua assertion) ngay sau action, hãy gọi `composeRule.waitForIdle()` trước.

### Hàm dựng nội dung

```kotlin
    private fun show(
        state: ClimateState,
        darkTheme: Boolean = false,
        override: DeviceConfigurationOverride? = null,
    ) {
        composeRule.setContent {
            val content = @Composable {
                ClimateTheme(darkTheme = darkTheme) {
                    ClimateContent(
                        state = state,
                        onPowerClick = {},
                        onTempChange = {},
                        onFanChange = {},
                    )
                }
            }
            if (override == null) content() else DeviceConfigurationOverride(override) { content() }
        }
    }
```

- **Luôn bọc theme của app** (`ClimateTheme`). Thiếu theme thì màu và chữ là mặc định của Material, test màu/typography sẽ sai.
- `setContent` chỉ gọi **một lần mỗi test**. Muốn đổi state giữa test thì dùng `mutableStateOf` (mục 6.3).

---

## 3. Finder: tìm node

| API | Khi nào dùng |
|---|---|
| `onNodeWithTag(tag)` | **Mặc định.** Tìm đúng 1 node có tag |
| `onAllNodesWithTag(tag)` | Danh sách lặp (nhiều item cùng tag) → `.assertCountEquals(n)`, `[i]` |
| `onNodeWithText(text)` | Chỉ khi không thể thêm tag. Dễ vỡ khi đổi chữ, và trùng nếu 2 nút cùng chữ "+" |
| `onNodeWithContentDescription(desc)` | Tìm nút icon theo mô tả TalkBack |
| `onRoot()` | Toàn màn hình, dùng cho `captureToImage()` và `printToLog()` |
| `onNode(matcher)` | Điều kiện phức tạp: `hasTestTag("a") and isEnabled()` |
| `.onChildren()`, `.onChildAt(i)`, `.onParent()` | Đi trong cây từ một node đã tìm |

### Cây merged và unmerged

`Button`, `Card` có thể bấm... **gộp** (merge) semantics của con vào chính nó. Mặc định test tìm trên **cây đã gộp**:
- `onNodeWithTag(POWER_BUTTON)` tìm thấy Button, và chữ "Bật" bên trong là **text của Button**: `assertTextEquals("Bật")` chạy được trên Button.
- Muốn tìm **chính `Text` bên trong** Button (ví dụ để đọc cỡ chữ), phải dùng cây chưa gộp:
  ```kotlin
  composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON, useUnmergedTree = true)
      .onChildren()
      .onFirst()
  ```
  hoặc gắn tag riêng cho `Text` rồi tìm với `useUnmergedTree = true`.

### Gỡ lỗi khi không tìm thấy node

```kotlin
composeRule.onRoot().printToLog("UX")                          // cây đã gộp
composeRule.onRoot(useUnmergedTree = true).printToLog("UX")    // cây đầy đủ
```

Rồi xem log:

```bash
adb -s <serial> logcat -s UX
```

---

## 4. Các loại test UX, viết thế nào

### 4.1 Nội dung chữ

Figma: text layer. Test: chữ hiển thị đúng, lấy từ `strings.xml`.

```kotlin
    @Test
    fun content_matchesFigmaTexts_whenOn() {
        show(ClimateState(isOn = true, temperatureC = 22, fanLevel = 3))

        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT)
            .assertTextEquals(string(R.string.status_on))
        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE)
            .assertTextEquals(string(R.string.temperature_value, 22))
        composeRule.onNodeWithTag(ClimateTestTags.FAN_VALUE)
            .assertTextEquals(string(R.string.fan_value, 3))
        composeRule.onNodeWithTag(ClimateTestTags.SIMULATED_LABEL)
            .assertTextEquals(string(R.string.simulated_data))
            .assertIsDisplayed()
    }
```

- `assertTextEquals` so **toàn bộ** chữ. `assertTextContains("22")` chỉ kiểm tra một phần.
- Nếu Figma ghi chữ cụ thể ("Đang tắt"), thêm một assert so `string(R.string.status_off)` với chính chữ trong Figma: `assertEquals("Đang tắt", string(R.string.status_off))`. Như vậy bắt được cả trường hợp `strings.xml` lệch thiết kế.

### 4.2 Trạng thái (variant On/Off, Enabled/Disabled)

```kotlin
    @Test
    fun state_offVariant_disablesAdjustButtons() {
        show(ClimateState(isOn = false))

        listOf(
            ClimateTestTags.TEMP_UP, ClimateTestTags.TEMP_DOWN,
            ClimateTestTags.FAN_UP, ClimateTestTags.FAN_DOWN,
        ).forEach { tag -> composeRule.onNodeWithTag(tag).assertIsNotEnabled() }

        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).assertIsEnabled()
        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT)
            .assertTextEquals(string(R.string.status_off))
    }
```

Các assertion trạng thái khác: `assertIsOn()` / `assertIsOff()` (Switch, Checkbox), `assertIsSelected()` (Tab, FilterChip), `assertIsFocused()`.

### 4.3 Tương tác: bấm gọi đúng hành động

Figma: prototype interaction. Test: ghi lại callback.

```kotlin
private val events = mutableListOf<String>()

composeRule.setContent {
    ClimateTheme {
        ClimateContent(
            state = ClimateState(isOn = true),
            onPowerClick = { events += "power" },
            onTempChange = { delta -> events += "temp$delta" },
            onFanChange = { delta -> events += "fan$delta" },
        )
    }
}
composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()
composeRule.waitForIdle()
assertEquals(listOf("temp1"), events)
```

(Mẫu đầy đủ: `app/src/androidTest/java/com/example/climate/ClimateContentTest.kt` trong ClimateDemo.)

Bấm nút disabled thì **không** gọi callback. Đó cũng là một test nên có.

Action khác: `performTouchInput { swipeLeft() }`, `performScrollTo()`, `performTextInput("...")`, `performSemanticsAction(SemanticsActions.OnLongClick)`.

### 4.4 Kích thước vùng bấm

Figma: width/height của component, cộng quy định (AAOS: vùng bấm ≥ 76dp).

```kotlin
    @Test
    fun size_touchTargets_meetSpec() {
        show(ClimateState(isOn = true))

        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON)
            .assertHeightIsAtLeast(FigmaSpec.MinTouchTarget)
            .assertWidthIsAtLeast(FigmaSpec.MinTouchTarget)
```

| API | Dùng khi |
|---|---|
| `assertHeightIsAtLeast(x)`, `assertWidthIsAtLeast(x)` | Yêu cầu **tối thiểu** (vùng bấm) |
| `assertHeightIsEqualTo(x)`, `assertWidthIsEqualTo(x)` | Kích thước **cố định** trong Figma. Có dung sai nhỏ sẵn (khoảng 0.5dp) |
| `getUnclippedBoundsInRoot()` → `DpRect` | Tự tính: `right - left`, so với dung sai riêng |
| `assertTouchHeightIsEqualTo`, `assertTouchWidthIsEqualTo` | Vùng **nhận chạm** (có thể lớn hơn phần vẽ, do `minimumInteractiveComponentSize`) |

Gắn tag trên **Button**, không trên `Text` con, thì mới đo được vùng bấm.

### 4.5 Typography: cỡ chữ

Cỡ chữ không có sẵn trong semantics. Lấy qua action `GetTextLayoutResult`: Compose trả về kết quả layout của Text, gồm `TextStyle` thật.

```kotlin
    /** Cỡ chữ thật sau khi Compose đã đo, lấy qua semantics action GetTextLayoutResult. */
    private fun SemanticsNodeInteraction.fontSize(): TextUnit {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first().layoutInput.style.fontSize
    }
```

```kotlin
        assertEquals(
            FigmaSpec.TemperatureFontSize,
            composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).fontSize(),
        )
```

- Node phải là **chính Text** (tag gắn trên `Text`), hoặc tìm trong cây unmerged.
- Cũng đọc được: `style.fontWeight`, `style.color`, `style.lineHeight`, và `results.first().lineCount`. Ví dụ kiểm tra chữ không bị xuống dòng: `lineCount == 1`.
- `fontSize` trả về đơn vị **sp** (chưa nhân font scale), so trực tiếp với `24.sp` trong Figma.
- Kiểm tra chữ **không bị cắt**: `results.first().hasVisualOverflow` phải `false`.

### 4.6 Màu và giao diện sáng/tối

Figma: token màu, mode Light/Dark. Test: chụp ảnh node rồi đọc điểm ảnh.

```kotlin
    /** Màu một điểm ảnh, vị trí tính theo tỉ lệ để không phụ thuộc kích thước màn hình. */
    private fun SemanticsNodeInteraction.pixelAt(xFraction: Float, yFraction: Float): Color {
        val pixels = captureToImage().toPixelMap()
        val x = ((pixels.width - 1) * xFraction).toInt()
        val y = ((pixels.height - 1) * yFraction).toInt()
        return pixels[x, y]
    }
```

```kotlin
    @Test
    fun theme_dark_backgroundIsDark() {
        show(ClimateState(isOn = true), darkTheme = true)

        val background = composeRule.onRoot().pixelAt(xFraction = 0.01f, yFraction = 0.99f)
        assertTrue("Nền phải tối, luminance = ${background.luminance()}", background.luminance() < 0.2f)
    }
```

Nguyên tắc:
- Chọn điểm ảnh **chắc chắn là nền** (góc, vùng padding), không chọn chỗ có chữ.
- So bằng **ngưỡng** (`luminance() < 0.2f`) hoặc dung sai từng kênh, không so `==` với hex. Muốn so với token Figma:
  ```kotlin
  fun Color.closeTo(other: Color, tol: Float = 0.03f) =
      abs(red - other.red) < tol && abs(green - other.green) < tol && abs(blue - other.blue) < tol
  ```
- Thử đường "hệ thống đổi sang tối" bằng `DeviceConfigurationOverride.DarkMode(true)`. Cách này thật hơn truyền `darkTheme = true`, vì đi qua `isSystemInDarkTheme()`.
- Độ tương phản chữ/nền: lấy màu chữ từ `layoutInput.style.color` (mục 4.5), màu nền từ điểm ảnh, rồi tính tỉ lệ tương phản WCAG `(L1 + 0.05) / (L2 + 0.05)` với `Color.luminance()`. Chữ thường cần ≥ 4.5, chữ lớn cần ≥ 3.
- `captureToImage()` cần API 26 trở lên và **màn hình đang bật**.

### 4.7 Bố cục và nhiều cỡ màn hình

Figma: auto-layout, thứ tự, các frame cho từng cỡ. Test: **quan hệ** giữa bounds, trên cỡ màn hình ép buộc.

```kotlin
    @Test
    fun layout_smallestCarScreen_noOverlap() {
        show(
            ClimateState(isOn = true, temperatureC = 28, fanLevel = 5),
            override = DeviceConfigurationOverride.ForcedSize(FigmaSpec.SmallestCarScreen),
        )
```

```kotlin
        val bounds = tags.associateWith { composeRule.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        // Hàng nhiệt độ: [−] 28°C [+] không được đè lên nhau
        assertFalse(bounds.getValue(ClimateTestTags.TEMP_DOWN).overlaps(bounds.getValue(ClimateTestTags.TEMPERATURE_VALUE)))
```

- `DeviceConfigurationOverride.ForcedSize(DpSize(w, h))` ép vùng vẽ về đúng cỡ màn hình trong Figma. Nếu thiết bị nhỏ hơn, Compose giảm density để vừa.
- Dùng state "dài nhất": số lớn nhất (28°C), chữ dài nhất. Đó là lúc dễ tràn nhất.
- Kiểm tra: `assertIsDisplayed()`, không chồng lấn, A bên trái/trên B, khoảng cách ≥ gap trong Figma (`b.left - a.right >= 32.dp`).
- **Không** test tọa độ tuyệt đối.
- Kết hợp nhiều override bằng `then`:
  ```kotlin
  DeviceConfigurationOverride.FontScale(1.3f) then
      DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 720.dp))
  ```
- Override khác có sẵn: `DeviceConfigurationOverride.LayoutDirection(LayoutDirection.Rtl)`, `.Locales(LocaleList("ar"))`, `.FontWeightAdjustment(...)`, `.RoundScreen(...)`.

### 4.8 Cỡ chữ hệ thống lớn

```kotlin
    @Test
    fun layout_largeFontScale_stillDisplayed() {
        show(
            ClimateState(isOn = true),
            override = DeviceConfigurationOverride.FontScale(FigmaSpec.LargeFontScale) then
                DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 720.dp)),
        )

        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).assertIsDisplayed()
```

Thêm `hasVisualOverflow == false` (mục 4.5) để bắt chữ bị cắt.

### 4.9 Accessibility

```kotlin
        mapOf(
            ClimateTestTags.TEMP_UP to R.string.temp_up_description,
            ClimateTestTags.TEMP_DOWN to R.string.temp_down_description,
            ClimateTestTags.FAN_UP to R.string.fan_up_description,
            ClimateTestTags.FAN_DOWN to R.string.fan_down_description,
        ).forEach { (tag, descriptionId) ->
            composeRule.onNodeWithTag(tag)
                .assertHasClickAction()
                .assert(hasContentDescriptionExactly(string(descriptionId)))
        }
```

```kotlin
    private fun hasContentDescriptionExactly(text: String) = SemanticsMatcher(
        "ContentDescription == '$text'",
    ) { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true
    }
```

- Nút chỉ có icon/ký hiệu ("+", "−") **phải** có `contentDescription`.
- `assertHasClickAction()` xác nhận TalkBack thấy đây là phần tử bấm được.
- Có thể tự viết `SemanticsMatcher` cho mọi điều kiện. Dùng `.assert(matcher)` để kiểm tra.
- Thư viện có sẵn matcher `hasContentDescription(text)`. Mẫu trên chỉ minh họa cách tự viết matcher.

### 4.10 Luồng end-to-end và tạo lại Activity

Dùng khi Figma mô tả luồng ("bấm Bật → bấm + → hiện 23°C"), hoặc yêu cầu giữ trạng thái khi đổi sáng/tối:

```kotlin
@get:Rule
val composeRule = createAndroidComposeRule<MainActivity>()

composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).performClick()
composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()
composeRule.activityRule.scenario.recreate()
composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE)
    .assertTextEquals(composeRule.activity.getString(R.string.temperature_value, 23))
```

(Mẫu đầy đủ: `app/src/androidTest/java/com/example/climate/ClimateScreenTest.kt`.)

---

## 5. Bảng import (lỗi `Unresolved reference` thường do thiếu dòng nào)

Nhiều API là **extension function**: Android Studio không tự gợi ý nếu thiếu import.

| Dùng | Import |
|---|---|
| `createComposeRule`, `createAndroidComposeRule` | `androidx.compose.ui.test.junit4.v2.createComposeRule` / `...v2.createAndroidComposeRule` |
| `onNodeWithTag`, `onRoot`, `onAllNodesWithTag` | `androidx.compose.ui.test.onNodeWithTag`, `...onRoot`, ... |
| `assertTextEquals`, `assertIsDisplayed`, `assertIsEnabled`, `assertIsNotEnabled`, `assertHasClickAction`, `assertHeightIsAtLeast`, `assertWidthIsAtLeast`, `assert` | `androidx.compose.ui.test.<tên>` |
| `performClick` | `androidx.compose.ui.test.performClick` |
| `getUnclippedBoundsInRoot` | `androidx.compose.ui.test.getUnclippedBoundsInRoot` |
| `captureToImage` | `androidx.compose.ui.test.captureToImage` |
| `toPixelMap` | `androidx.compose.ui.graphics.toPixelMap` |
| `luminance` | `androidx.compose.ui.graphics.luminance` |
| `DeviceConfigurationOverride` + `ForcedSize`, `FontScale`, `DarkMode`, `then` | `androidx.compose.ui.test.DeviceConfigurationOverride`, `androidx.compose.ui.test.ForcedSize`, `...FontScale`, `...DarkMode`, `...then` |
| `SemanticsMatcher`, `SemanticsNodeInteraction` | `androidx.compose.ui.test.SemanticsMatcher`, `...SemanticsNodeInteraction` |
| `SemanticsActions`, `SemanticsProperties`, `getOrNull` | `androidx.compose.ui.semantics.SemanticsActions`, `...SemanticsProperties`, `...getOrNull` |
| `TextLayoutResult` | `androidx.compose.ui.text.TextLayoutResult` |
| `DpRect`, `DpSize`, `dp`, `sp`, `TextUnit` | `androidx.compose.ui.unit.<tên>` |

---

## 6. Mẫu nâng cao

### 6.1 Nhiều biến thể Figma

`setContent` chỉ được gọi **một lần mỗi test**. Với các biến thể (On/Off, Light/Dark, các cỡ màn hình):
- **Ưu tiên**: mỗi biến thể một test (`state_onVariant_...`, `state_offVariant_...`). Khi hỏng, tên test nói ngay biến thể nào sai.
- Khi chỉ đổi state mà phải giữ nguyên các điều kiện khác, dùng `mutableStateOf` trong một test (mục 6.3).

### 6.2 Kiểm tra khoảng cách theo Figma

```kotlin
val minus = composeRule.onNodeWithTag(ClimateTestTags.TEMP_DOWN).getUnclippedBoundsInRoot()
val value = composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).getUnclippedBoundsInRoot()
val gap = value.left - minus.right
assertTrue("Gap = $gap, Figma = 32dp", gap >= 31.dp)
```

### 6.3 Đổi state trong cùng một test

```kotlin
var state by mutableStateOf(ClimateState(isOn = false))
composeRule.setContent { ClimateTheme { ClimateContent(state, {}, {}, {}) } }
composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).assertIsNotEnabled()

state = ClimateState(isOn = true)
composeRule.waitForIdle()
composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).assertIsEnabled()
```

### 6.4 Animation

Nếu màn hình có animation, điều khiển đồng hồ:

```kotlin
composeRule.mainClock.autoAdvance = false
composeRule.onNodeWithTag(TAG).performClick()
composeRule.mainClock.advanceTimeBy(300)    // thời lượng animation trong Figma (ms)
composeRule.onNodeWithTag(TAG).assertIsDisplayed()
```

---

## 7. Lỗi hay gặp khi viết test

| Triệu chứng | Nguyên nhân | Sửa |
|---|---|---|
| `Failed: expected exactly '1' node but found '2'` | Hai node cùng chữ/tag (hai nút "+") | Tìm bằng tag riêng, đừng tìm bằng chữ |
| `... but could not find any node` khi tag nằm trong Button | Tag ở node con đã bị gộp vào Button | `useUnmergedTree = true` |
| Cỡ chữ lấy ra là `TextUnit.Unspecified` | Đọc nhầm node (Button thay vì Text), hoặc chữ lấy cỡ từ theme mà không set `fontSize` | Gắn tag trên Text. So với `MaterialTheme.typography` nếu Figma dùng text style của theme |
| Test màu chập chờn | So `==` với hex, hoặc lấy điểm ảnh trên chữ/viền | Dùng ngưỡng, chọn điểm ở vùng nền |
| `captureToImage` lỗi hoặc ảnh đen | Màn hình tắt/khóa, hoặc API < 26 | Bật và mở khóa màn hình |
| Test xanh dù app sai thiết kế | Test import hằng số từ app, hoặc nới dung sai | Số lấy từ `FigmaSpec` |
| Test hỏng chỉ trên xe, không hỏng trên emulator điện thoại | Insets, density, cỡ màn hình khác | `ForcedSize` cho đúng cỡ Figma. Kiểm tra `wm density` (chỉ đọc) |
| `IllegalStateException: setContent called twice` | Gọi `setContent` hai lần trong một test | Dùng `mutableStateOf` (6.3) hoặc tách test |
| Giá trị đọc ngay sau `performClick` là giá trị cũ | Bản v2 xếp hàng coroutine | `composeRule.waitForIdle()` trước khi đọc bằng code thường |
