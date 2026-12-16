# 04. Compose vẽ UI thế nào

**Jetpack Compose** là cách vẽ UI Android bằng **hàm Kotlin**: bạn viết hàm mô tả màn hình trông ra sao với dữ liệu hiện tại, và Compose lo phần còn lại.

Mọi đoạn code dưới đây lấy từ `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`, trừ khi ghi file khác.

---

## 1. Tư duy Compose: UI là hàm của state

Một câu: **`UI = f(state)`**. Cùng một `ClimateState` thì luôn ra cùng một màn hình.

### So với cách cũ: XML + `setText`

Theo cách cũ, layout nằm trong file XML. Code Java/Kotlin tìm từng view rồi **sửa** nó:

```kotlin
// Cách cũ (KHÔNG có trong app này)
val tempText = findViewById<TextView>(R.id.temp)
tempText.text = "23°C"
plusButton.isEnabled = state.isOn
minusButton.isEnabled = state.isOn   // quên dòng này là UI sai
```

Bạn phải tự nhớ **mọi chỗ** cần sửa khi state đổi. Quên một chỗ là UI lệch với dữ liệu.

### Cách Compose

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
            Text(
                text = stringResource(R.string.temperature_value, state.temperatureC),
```

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
                enabled = state.isOn,
```

Bạn không "sửa" Text. Bạn **mô tả** rằng Text hiển thị `state.temperatureC`. Khi state đổi, Compose gọi lại hàm và tự tìm ra phần nào khác đi.

### So với Qt / C++

| Qt Widgets (C++) | Qt Quick (QML) | Compose |
|---|---|---|
| Tạo `QLabel*`, giữ con trỏ, gọi `label->setText()` khi dữ liệu đổi | `text: climate.temperature`: binding tự cập nhật | `Text(text = ...state.temperatureC...)`: hàm được gọi lại |
| Cây widget là object sống lâu, bạn sửa nó (imperative) | Khai báo (declarative), binding theo property | Khai báo, cây UI được **tính lại** từ hàm |
| `connect(button, &QPushButton::clicked, ...)` | `onClicked: climate.increase()` | `onClick = { onTempChange(+1) }` |

Nếu đã dùng QML thì Compose rất gần: cùng là khai báo. Khác biệt là Compose dùng **hàm Kotlin thường** (có `if`, `for`, biến cục bộ), không phải một ngôn ngữ riêng.

---

## 2. Đọc `ClimateContent` từng khối

### Sơ đồ bố cục (màn hình ngang)

```
┌─ Surface (nền theo theme, fillMaxSize) ──────────────────────────────────────────┐
│ ┌─ Column (windowInsetsPadding(safeDrawing) + padding 32dp) ────────────────────┐ │
│ │ ┌─ HeaderRow: Row ──────────────────────────────────────────────────────────┐ │ │
│ │ │ ┌─ Column weight(1f) ──────────┐                                          │ │ │
│ │ │ │ Text "Điều hòa"         32sp │      Text "Đang tắt"    ┌─ Button ──────┐ │ │ │
│ │ │ │ Text "Dữ liệu giả lập"  24sp │      (STATUS_TEXT)      │ Text "Bật"    │ │ │ │
│ │ │ └──────────────────────────────┘                         └───────────────┘ │ │ │
│ │ └───────────────────────────────────────────────────────────────────────────┘ │ │
│ │ Spacer(height 24dp)                                                           │ │
│ │ ┌─ Row (fillMaxWidth, weight(1f)) ──────────────────────────────────────────┐ │ │
│ │ │ ┌─ TemperaturePanel: Column weight(2f) ───────┐┌─ FanPanel: Column (1f) ─┐ │ │ │
│ │ │ │            Text "Nhiệt độ"                  ││     Text "Quạt"         │ │ │ │
│ │ │ │ ┌─ Row ───────────────────────────────────┐ ││     Text "Mức 1"   48sp │ │ │ │
│ │ │ │ │ [StepButton −]   Text "22°C"  [StepButton +]│ ││ ┌─ Row ──────────────┐ │ │ │ │
│ │ │ │ │   96dp           120sp          96dp    │ ││ │ [−]  [+]  (96dp)   │ │ │ │ │
│ │ │ │ └─────────────────────────────────────────┘ ││ └────────────────────┘ │ │ │ │
│ │ │ └─────────────────────────────────────────────┘└─────────────────────────┘ │ │ │
│ │ └───────────────────────────────────────────────────────────────────────────┘ │ │
│ └───────────────────────────────────────────────────────────────────────────────┘ │
└───────────────────────────────────────────────────────────────────────────────────┘
```

### Cây Composable

```mermaid
flowchart TD
    CS["ClimateScreen(vm)"] --> CC["ClimateContent(state, ...)"]
    CC --> SF["Surface"]
    SF --> COL["Column<br/>(windowInsetsPadding + padding)"]
    COL --> HR["HeaderRow"]
    COL --> SP["Spacer(24dp)"]
    COL --> ROW["Row (weight 1f)"]

    HR --> HCOL["Column weight(1f)"]
    HCOL --> T1["Text: Điều hòa"]
    HCOL --> T2["Text: Dữ liệu giả lập"]
    HR --> T3["Text: Đang bật / Đang tắt"]
    HR --> PB["Button (nguồn)"]
    PB --> T4["Text: Bật / Tắt"]

    ROW --> TP["TemperaturePanel (weight 2f)"]
    ROW --> FP["FanPanel (weight 1f)"]

    TP --> TL["Text: Nhiệt độ"]
    TP --> TR["Row"]
    TR --> SB1["StepButton −"]
    TR --> TV["Text: 22°C"]
    TR --> SB2["StepButton +"]

    FP --> FL["Text: Quạt"]
    FP --> FV["Text: Mức 1"]
    FP --> FR["Row"]
    FR --> SB3["StepButton −"]
    FR --> SB4["StepButton +"]

    SB1 --> FTB["FilledTonalButton → Text"]
```

(`StepButton` nào cũng chứa `FilledTonalButton` và `Text`. Sơ đồ chỉ vẽ một lần cho gọn.)

### Từng khối trong source

Trong source có comment `// =====` và `// -----` đánh dấu từng vùng, khớp với tên dưới đây.

**Vùng ngoài cùng: `Surface` + `Column`**

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
    // Surface tô màu nền theo theme sáng/tối; fillMaxSize để không cố định kích thước màn hình
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        // safeDrawing = thanh hệ thống (trên, dưới, TRÁI, PHẢI) + vết cắt màn hình.
        // Trên xe, thanh điều hướng thường nằm ở cạnh bên, nên không thể chỉ né cạnh dưới.
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(32.dp),
        ) {
```

**Vùng tiêu đề và vùng điều khiển chính**

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
            // ===== Vùng tiêu đề: tên màn hình, nhãn "Dữ liệu giả lập", nút Bật/Tắt =====
            HeaderRow(state = state, onPowerClick = onPowerClick)

            Spacer(modifier = Modifier.height(24.dp))

            // ===== Vùng điều khiển chính: chia ngang thành 2 cột theo tỉ lệ 2:1 =====
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // ----- Cột nhiệt độ (chiếm 2 phần) -----
                TemperaturePanel(
                    state = state,
                    onTempChange = onTempChange,
                    modifier = Modifier.weight(2f),
                )
                // ----- Cột quạt (chiếm 1 phần) -----
                FanPanel(
                    state = state,
                    onFanChange = onFanChange,
                    modifier = Modifier.weight(1f),
                )
            }
```

`HeaderRow`, `TemperaturePanel`, `FanPanel`, `StepButton` là các hàm `private` trong cùng file. Tách nhỏ giúp đọc dễ hơn, giống tách một hàm C++ dài thành vài hàm `static`.

**Vùng tiêu đề (`HeaderRow`)**: tên màn hình, nhãn "Dữ liệu giả lập" màu đỏ (`colorScheme.error`), dòng "Đang bật/Đang tắt", nút nguồn.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
        // ----- Dòng trạng thái "Đang bật / Đang tắt" -----
        Text(
            text = stringResource(if (state.isOn) R.string.status_on else R.string.status_off),
            fontSize = BodyTextSize,
            modifier = Modifier
                .padding(end = 24.dp)
                .testTag(ClimateTestTags.STATUS_TEXT),
        )
```

`if` trong Kotlin là **biểu thức** (trả về giá trị), giống toán tử `? :` của C++.

**Vùng số nhiệt độ**

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
            // ----- Vùng số nhiệt độ: chữ thật lớn để liếc là đọc được -----
            Text(
                text = stringResource(R.string.temperature_value, state.temperatureC),
                fontSize = TemperatureTextSize,
                fontWeight = FontWeight.Light,
                // Làm mờ khi tắt để người dùng hiểu đây là giá trị đang "ngủ"
                color = if (state.isOn) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f)
                },
                modifier = Modifier.testTag(ClimateTestTags.TEMPERATURE_VALUE),
            )
```

`stringResource(R.string.temperature_value, state.temperatureC)` lấy chuỗi `%1$d°C` trong `strings.xml` rồi điền số vào, giống `snprintf(buf, n, "%d°C", t)`.

**Hàng nút chỉnh quạt**

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
        // ----- Hàng nút chỉnh quạt: [−] [+] -----
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
```

**`StepButton`: nút dùng chung**

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        // 96dp > 76dp tối thiểu: nút hay bấm nhất nên to hơn mức tối thiểu
        modifier = Modifier
            .size(96.dp)
            .semantics { contentDescription = description }
            .testTag(testTag),
    ) {
        Text(text = text, fontSize = ValueTextSize)
    }
```

- `semantics { contentDescription = ... }`: TalkBack đọc "Tăng nhiệt độ" thay vì "cộng".
- `testTag(...)`: gắn nhãn cho UI test tìm phần tử (xem [`06-test.md`](06-test.md)).

---

## 3. Bố cục

**Layout** trong Compose là các hàm `@Composable` chứa hàm khác và quyết định đặt chúng ở đâu.

| Thành phần | Một câu | Trong app |
|---|---|---|
| `Column` | Xếp con theo **chiều dọc**, từ trên xuống | Khung ngoài, `TemperaturePanel`, `FanPanel` |
| `Row` | Xếp con theo **chiều ngang**, từ trái sang phải | `HeaderRow`, vùng điều khiển chính, hàng nút |
| `Box` | Xếp con **chồng lên nhau** | Không dùng trực tiếp (`Surface` và `Button` dùng `Box` bên trong) |
| `Spacer` | Khoảng trống có kích thước | `Spacer(modifier = Modifier.height(24.dp))` giữa tiêu đề và vùng điều khiển |

### `Arrangement` và `Alignment`

- **Arrangement** là cách chia khoảng trống **dọc theo trục chính** (ngang với `Row`, dọc với `Column`).
- **Alignment** là cách căn **theo trục phụ**.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
```

Ở đây `Row` xếp `[−] 22°C [+]` theo chiều ngang, cách nhau 32dp (`Arrangement.spacedBy`). Nó căn giữa theo chiều dọc (`Alignment.CenterVertically`) vì nút cao 96dp còn chữ số cao hơn.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
```

`Column` trong `TemperaturePanel` căn mọi con vào giữa theo chiều ngang.

### `weight`

**`weight`** là chia phần không gian **còn lại** theo tỉ lệ. Nó chỉ dùng được trong `Row`/`Column`.

- `TemperaturePanel` có `weight(2f)`, `FanPanel` có `weight(1f)`. Nhiệt độ chiếm 2/3 bề ngang, quạt 1/3, **bất kể màn hình rộng bao nhiêu**. Vì vậy app không cố định kích thước.
- `Row(...).weight(1f)` trong `Column` ngoài: vùng điều khiển lấy **hết chiều cao còn lại** sau tiêu đề và Spacer.
- `Column(modifier = Modifier.weight(1f))` trong `HeaderRow`: khối tiêu đề lấy hết bề ngang còn lại, đẩy dòng trạng thái và nút nguồn sát sang phải.

So với Qt: giống `QHBoxLayout::addWidget(w, stretch)`, hoặc `Layout.fillWidth` + `Layout.preferredWidth` tỉ lệ trong QML.

---

## 4. Modifier

**Modifier** là chuỗi "lớp bọc" gắn vào một Composable để đổi kích thước, khoảng đệm, màu nền, cách bắt sự kiện...

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
        modifier = Modifier
            .size(96.dp)
            .semantics { contentDescription = description }
            .testTag(testTag),
```

### Vì sao THỨ TỰ quan trọng

Modifier được áp dụng **từ ngoài vào trong, theo thứ tự viết**. Mỗi modifier bọc lấy tất cả những gì đứng sau nó. Hãy nghĩ như các lớp hộp lồng nhau.

Ví dụ kinh điển với `padding` và `background`. App không dùng `background`, đây là ví dụ minh họa:

```kotlin
// A: padding TRƯỚC background
Modifier.padding(16.dp).background(Color.Blue)
// → chừa 16dp trong suốt ở ngoài, rồi mới tô xanh phần bên trong
//   [   ████████   ]

// B: background TRƯỚC padding
Modifier.background(Color.Blue).padding(16.dp)
// → tô xanh cả vùng, rồi nội dung lùi vào 16dp
//   [████████████████]  (nội dung nằm giữa vùng xanh)
```

Trong app, thứ tự có ý nghĩa ở khung ngoài cùng:

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(32.dp),
```

Đầu tiên `windowInsetsPadding` né thanh hệ thống. **Sau đó** mới chừa thêm 32dp. Kết quả là nội dung luôn cách mép **vùng an toàn** 32dp, dù thanh hệ thống nằm ở cạnh nào.

### Tham số `modifier` của hàm Composable

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
    modifier: Modifier = Modifier,
) {
    // Surface tô màu nền theo theme sáng/tối; fillMaxSize để không cố định kích thước màn hình
    Surface(
        modifier = modifier.fillMaxSize(),
```

Quy ước: Composable nhận `modifier: Modifier = Modifier` và áp nó vào phần tử **ngoài cùng**. Người gọi có thể thêm modifier từ bên ngoài, ví dụ `TemperaturePanel(modifier = Modifier.weight(2f))`.

Chú ý chữ thường và chữ hoa: `modifier.fillMaxSize()` nối thêm vào modifier được truyền vào. Còn `Modifier.fillMaxSize()` là bắt đầu chuỗi mới và **bỏ mất** cái được truyền vào.

---

## 5. Đơn vị và giao diện

### `dp` và `sp`

- **`dp`** (density-independent pixel): đơn vị kích thước không phụ thuộc mật độ điểm ảnh. 1dp ≈ 1px trên màn hình 160 dpi. Màn hình dày điểm hơn thì 1dp = nhiều px hơn.
- **`sp`** (scale-independent pixel): giống `dp` nhưng **cộng thêm** hệ số cỡ chữ người dùng chọn trong cài đặt. Chỉ dùng cho chữ.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
// Kích thước tối thiểu cho màn hình xe: người lái bấm khi đang ngồi xa màn hình
private val MinTouchTarget = 76.dp
private val BodyTextSize = 24.sp
private val TitleTextSize = 32.sp
private val TemperatureTextSize = 120.sp
private val ValueTextSize = 48.sp
```

Màn hình xe có yêu cầu riêng: vùng bấm **tối thiểu 76dp** (nút nguồn dùng `sizeIn(minHeight = MinTouchTarget)`, nút +/− là 96dp), chữ **tối thiểu 24sp**, số nhiệt độ 120sp để liếc là thấy.

`.dp` và `.sp` là **extension property** trên `Int` (xem [`05-kotlin-cho-nguoi-biet-cpp.md`](05-kotlin-cho-nguoi-biet-cpp.md)). Nó giống user-defined literal `76_dp` trong C++.

### MaterialTheme và màu sáng/tối

**MaterialTheme** cung cấp bảng màu, kiểu chữ, hình dạng cho mọi Composable bên trong nó.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
@Composable
fun ClimateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
```

- `isSystemInDarkTheme()` đọc chế độ sáng/tối hiện tại. Trên AAOS, xe tự đổi chế độ này theo giờ hoặc cảm biến ánh sáng.
- Code bên trong lấy màu qua `MaterialTheme.colorScheme.background`, `.onBackground`, `.error`. Nó **không bao giờ** ghi mã màu cứng. Nhờ vậy cùng một code ra đúng màu ở cả hai chế độ.
- Khi xe đổi sáng/tối, Activity được tạo lại. `ClimateTheme` chọn lại bảng màu, còn trạng thái điều hòa vẫn nằm an toàn trong ViewModel.
- `res/values-night/themes.xml` lo màu **cửa sổ** trong khoảnh khắc trước khi Compose vẽ, tránh chớp nền trắng lúc ban đêm.

### WindowInsets trên màn hình xe

**WindowInsets** là kích thước các phần màn hình bị hệ thống chiếm (thanh trạng thái, thanh điều hướng, vết cắt), mà app nên né.

📄 `app/src/main/java/com/example/climate/MainActivity.kt`
```kotlin
        // Cho app vẽ tràn dưới thanh hệ thống; phần né thanh do WindowInsets trong ClimateContent lo
        enableEdgeToEdge()
```

Trên xe, thanh hệ thống có thể nằm ở **bất kỳ cạnh nào**: trên, dưới, hay dọc bên trái/phải, tùy hãng. `WindowInsets.safeDrawing` gộp mọi cạnh và cả vết cắt màn hình. Vì vậy chỉ một dòng `windowInsetsPadding(WindowInsets.safeDrawing)` là đủ cho mọi bố trí. Nếu chỉ dùng `navigationBarsPadding()` và tưởng thanh luôn nằm dưới đáy, nội dung có thể bị thanh bên trái che.

---

## 6. Sự kiện

### Lambda `onClick` đi lên thế nào

```
FilledTonalButton(onClick = onClick)          ← StepButton nhận onClick
        ▲
StepButton(onClick = { onTempChange(+1) })    ← TemperaturePanel tạo lambda
        ▲
TemperaturePanel(onTempChange = onTempChange) ← ClimateContent chuyển tiếp
        ▲
ClimateContent(onTempChange = vm::onTempChange) ← ClimateScreen nối vào ViewModel
```

Mỗi tầng chỉ biết "có một hàm để gọi". Chỉ `ClimateScreen` biết hàm đó thật ra là của ViewModel.

Kiểu của tham số cho biết hình dạng hàm:

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
    onPowerClick: () -> Unit,
    onTempChange: (Int) -> Unit,
    onFanChange: (Int) -> Unit,
```

`() -> Unit` giống `std::function<void()>`. `(Int) -> Unit` giống `std::function<void(int)>`.

### Lambda hành động và lambda nội dung

Cả hai đều viết bằng `{ ... }` nhưng khác hẳn nhau:

| | Lambda **hành động** | Lambda **nội dung** |
|---|---|---|
| Ví dụ | `onClick = { onTempChange(+1) }` | `{ Text(text = text, fontSize = ValueTextSize) }` |
| Kiểu | `() -> Unit` | `@Composable () -> Unit` |
| Chạy khi nào | Khi người dùng **bấm** | Khi Compose **vẽ** (compose/recompose) |
| Được làm gì | Gọi ViewModel, đổi state | Chỉ gọi Composable khác để mô tả UI |

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
        Button(
            onClick = onPowerClick,
            modifier = Modifier
                .sizeIn(minWidth = 160.dp, minHeight = MinTouchTarget)
                .testTag(ClimateTestTags.POWER_BUTTON),
        ) {
            Text(
```

Ở đây `onClick = onPowerClick` là hành động. Khối `{ Text(...) }` ngay sau dấu `)` là **nội dung** của nút. Kotlin cho phép đưa lambda cuối cùng ra ngoài ngoặc (trailing lambda).

---

## 7. State trong Compose

### `remember` và `mutableStateOf`

App này **không dùng** hai hàm này, vì mọi trạng thái nằm trong ViewModel. Nhưng bạn sẽ gặp chúng ở mọi nơi khác, nên cần biết:

- **`mutableStateOf(x)`** tạo một hộp giá trị mà Compose **theo dõi**. Ai đọc hộp đó sẽ được recompose khi hộp đổi.
- **`remember { ... }`** giữ một giá trị **qua các lần recompose**. Thiếu `remember` thì mỗi lần hàm chạy lại, giá trị được tạo mới từ đầu.

```kotlin
// Ví dụ minh họa, KHÔNG có trong app
var expanded by remember { mutableStateOf(false) }
```

`remember` chỉ giữ giá trị khi Composable **còn trên màn hình**. Activity bị tạo lại thì mất. Đó là lý do trạng thái điều hòa đặt trong **ViewModel** chứ không trong `remember`.

### State hoisting

**State hoisting** (kéo state lên) nghĩa là Composable không tự giữ state. Nó nhận state qua tham số và báo thay đổi qua lambda. Người gọi giữ state.

`ClimateContent` chính là kết quả của state hoisting:

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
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

### Vì sao tách `ClimateScreen` và `ClimateContent`

| | `ClimateScreen(vm)` | `ClimateContent(state, ...)` |
|---|---|---|
| Biết ViewModel | Có | Không |
| `@Preview` được | Không (cần tạo ViewModel thật) | **Có**, đưa state bất kỳ |
| Test | Cần Activity + ViewModel (`ClimateScreenTest`) | Đưa state, đếm callback (`ClimateContentTest`) |
| Dùng lại | Chỉ với `ClimateViewModel` | Với bất kỳ nguồn state nào |

Giống tách hàm C++ `render(const State&, Callbacks&)` thuần túy khỏi đoạn code nối nó với hệ thống.

---

## 8. Từ code đến pixel

Mỗi frame, Compose đi qua **3 pha**:

```mermaid
flowchart LR
    A["1. Composition<br/>chạy hàm @Composable<br/>→ cây UI"] --> B["2. Layout<br/>đo kích thước,<br/>đặt vị trí"]
    B --> C["3. Drawing<br/>ghi lệnh vẽ<br/>(display list)"]
    C --> D["RenderThread<br/>(GPU) vẽ vào<br/>Surface của cửa sổ"]
    D --> E["SurfaceFlinger<br/>ghép Surface của app<br/>với thanh hệ thống"]
    E --> F["Màn hình xe"]
```

1. **Composition**: Compose chạy các hàm `@Composable`, tạo/cập nhật **cây UI** (mỗi `Text`, `Button`... là một node).
2. **Layout**: mỗi node được **đo** (cha cho con giới hạn kích thước, con trả lại kích thước thật) và **đặt** vị trí. `weight`, `padding`, `Arrangement` được xử lý ở đây.
3. **Drawing**: mỗi node ghi lệnh vẽ (chữ, hình nền, bóng) vào display list.

Sau đó, phần việc thuộc về Android, không riêng Compose:
- **RenderThread** dùng GPU thực thi display list, vẽ vào **Surface**, tức bộ đệm đồ họa của cửa sổ app.
- **SurfaceFlinger** là tiến trình hệ thống. Nó **ghép** (composite) Surface của app với Surface của thanh trạng thái, thanh điều hướng... thành một khung hình rồi gửi ra màn hình. Nếu từng làm với Wayland/Weston thì SurfaceFlinger đóng vai trò của compositor.

### Khi nhiệt độ đổi từ 22 lên 23 thì phần nào chạy lại?

Compose có cơ chế **skip**: một hàm `@Composable` mà **tham số không đổi** so với lần trước thì có thể được bỏ qua.

| Phần | Chạy lại? | Vì sao |
|---|---|---|
| `ClimateScreen` | **Có** | Nó đọc `state`, và `state` đổi |
| `ClimateContent` | **Có** | Tham số `state` là object mới, khác object cũ |
| `HeaderRow`, `TemperaturePanel`, `FanPanel` | **Có** | Đều nhận nguyên `state`, mà `state` khác (dù chỉ khác nhiệt độ) |
| `Text("Điều hòa")`, `Text("Dữ liệu giả lập")`, `Text("Đang bật")` | **Bỏ qua** | Tham số giống hệt lần trước |
| `Text("22°C" → "23°C")` | **Có** | Chuỗi đổi |
| `StepButton` của quạt | Thường **bỏ qua** | `text`, `enabled`, `testTag` không đổi. Lambda `{ onFanChange(-1) }` được Compose compiler tự `remember` (strong skipping mode, mặc định từ Kotlin 2.0.20) nên vẫn là object cũ |
| Text "Mức 1" của quạt | **Bỏ qua** | Chuỗi không đổi |

Sau Composition:
- **Layout**: chỉ những node bị đổi (và cha của nó, nếu kích thước con đổi) được đo lại.
- **Drawing**: vẽ lại phần bị đổi. SurfaceFlinger chỉ ghép lại khung hình mới.

Bài học: truyền cho Composable con **đúng phần dữ liệu nó cần** sẽ giúp skip được nhiều hơn. Ví dụ `FanPanel(fanLevel, isOn, ...)` thay vì cả `state`. App này truyền cả `state` cho dễ đọc. Với màn hình nhỏ như vậy, chi phí không đáng kể. Bạn có thể tự đo bằng Layout Inspector (mục 9).

---

## 9. Công cụ

### `@Preview`

**`@Preview`** cho Android Studio vẽ một Composable ngay trong editor, không cần chạy app hay cắm xe.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
@Preview(
    name = "Tối",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ClimateContentDarkPreview() {
    ClimateTheme(darkTheme = true) {
        ClimateContent(
            state = ClimateState(isOn = true, temperatureC = 19, fanLevel = 5),
            onPowerClick = {},
            onTempChange = {},
            onFanChange = {},
        )
    }
}
```

- File có 3 preview: **Bật**, **Tắt**, **Tối**, đều 1280×720dp (màn hình ngang).
- Callback là `{}` (không làm gì), vì Preview chỉ để nhìn.
- Mở `ClimateScreen.kt` trong Android Studio, chọn chế độ **Split** hoặc **Design** ở góc trên bên phải editor.
- Preview chạy được là nhờ `debugImplementation(libs.androidx.compose.ui.tooling)` trong `app/build.gradle.kts`.

### Layout Inspector

**Layout Inspector** cho xem cây UI **đang chạy thật** trên thiết bị: kích thước, modifier, và số lần recomposition.

1. Chạy bản debug lên emulator AAOS hoặc xe (xem [`07-cai-len-aaos.md`](07-cai-len-aaos.md)).
2. Android Studio: **Tools → Layout Inspector**, chọn tiến trình `com.example.climate`.
3. Trong cây component, bật hiển thị **recomposition counts** (trong menu tùy chọn của cây component hoặc thanh công cụ, tùy phiên bản Studio). Hai cột hiện ra: số lần **recompose** và số lần **skip**.
4. Bật điều hòa, bấm "+" vài lần, rồi so sánh: `Text` nhiệt độ tăng recompose, còn `Text("Điều hòa")` tăng skip.

---

## 10. Lỗi hay mắc

### a) Quên `remember`

Sai (minh họa, không có trong app):
```kotlin
@Composable
fun Counter() {
    var count by mutableStateOf(0)        // tạo lại = 0 mỗi lần recompose
    Button(onClick = { count++ }) { Text("$count") }
}
```
Bấm nút: `count` thành 1, gây recompose, hàm chạy lại, `count` lại về 0. Màn hình luôn hiện 0.

Đúng:
```kotlin
var count by remember { mutableStateOf(0) }
```
Còn tốt hơn nữa, với dữ liệu nghiệp vụ, là để trong ViewModel như app này làm.

### b) Gọi hàm thay vì truyền lambda

Sai:
```kotlin
ClimateContent(
    state = state,
    onPowerClick = vm.onPowerClick(),   // GỌI hàm ngay khi vẽ!
    ...
)
```
Dòng này may mắn không biên dịch được, vì `onPowerClick()` trả về `Unit` chứ không phải hàm. Biến thể sau thì biên dịch được, và nguy hiểm:
```kotlin
@Composable
private fun TemperaturePanel(state: ClimateState, onTempChange: (Int) -> Unit, ...) {
    onTempChange(+1)          // GỌI trong thân Composable: tăng 1 độ MỖI LẦN recompose
    ...
}
```
Khi đang bật, lần recompose đầu tăng lên 23. State đổi nên lại recompose, rồi tăng lên 24... cho tới 28.

Đúng (từ `ClimateScreen.kt`):
```kotlin
        onPowerClick = vm::onPowerClick,
```
hoặc
```kotlin
                onClick = { onTempChange(+1) },
```
Quy tắc: `{ ... }` hoặc `::` là **đưa hàm để gọi sau**. `f()` là **gọi ngay**.

### c) Đặt logic nghiệp vụ hoặc việc nặng trong Composable

Sai:
```kotlin
@Composable
fun ClimateContent(state: ClimateState, ...) {
    val log = File("/sdcard/climate.log").readText()           // I/O mỗi lần recompose
    val clamped = state.temperatureC.coerceIn(16, 28)          // luật nghiệp vụ lặp lại ở UI
    ...
}
```
Composable có thể chạy **mỗi frame** (60 lần/giây khi có animation). I/O ở đây làm giật UI. Luật 16–28 lặp ở hai nơi thì sớm muộn sẽ lệch nhau.

Đúng: luật nằm ở ViewModel (`MIN_TEMP_C`, `MAX_TEMP_C`). Việc nặng chạy trong ViewModel bằng coroutine. Composable chỉ đọc `state` đã tính sẵn.

### d) Đọc `StateFlow.value` trực tiếp trong Composable

Sai:
```kotlin
@Composable
fun ClimateScreen(vm: ClimateViewModel) {
    val state = vm.uiState.value       // đọc một lần, không theo dõi
    ClimateContent(state = state, ...)
}
```
`StateFlow` **không phải** `State` của Compose. Compose không biết phải recompose khi nó đổi. Bấm "+" thì ViewModel đổi thành 23, nhưng màn hình vẫn đứng ở 22.

Đúng (từ `ClimateScreen.kt`):
```kotlin
    val state by vm.uiState.collectAsStateWithLifecycle()
```

---

## 11. Ba bài thử nhanh

Mỗi bài chỉ sửa 1–2 dòng trong `ClimateScreen.kt`. Mở Preview ở chế độ Split để thấy ngay kết quả. Thử xong thì hoàn tác (Ctrl+Z).

**Bài 1: Đổi tỉ lệ cột**
Đổi `modifier = Modifier.weight(2f),` của `TemperaturePanel` thành `Modifier.weight(1f)`.
→ Quan sát: cột nhiệt độ và cột quạt giờ rộng bằng nhau. Số 120sp có còn đủ chỗ không?

**Bài 2: Đảo thứ tự modifier**
Trong `Column` ngoài cùng, đổi chỗ hai dòng `.windowInsetsPadding(WindowInsets.safeDrawing)` và `.padding(32.dp)`.
→ Quan sát: trong Preview gần như không đổi, vì Preview không có thanh hệ thống. Hãy giải thích vì sao trên xe thật, khi thanh điều hướng nằm bên trái, khoảng cách từ thanh tới chữ vẫn y nguyên. Gợi ý: cả hai đều là padding cộng dồn. Rồi thử thay `.padding(32.dp)` bằng `.background(Color.Red)` (thêm `import androidx.compose.foundation.background` và `import androidx.compose.ui.graphics.Color`), đặt trước rồi sau `windowInsetsPadding`, để thấy vùng đỏ khác nhau.

**Bài 3: Xem state quyết định UI**
Trong `ClimateContentOffPreview`, đổi `state = ClimateState(isOn = false),` thành `state = ClimateState(isOn = false, temperatureC = 27, fanLevel = 4),`.
→ Quan sát: số 27 hiện mờ và nút vẫn bị vô hiệu hóa. Không có dòng `setText`/`setEnabled` nào, mọi thứ chỉ đến từ `state`.
