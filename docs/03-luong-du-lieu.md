# 03. Luồng dữ liệu: từ lúc bấm "+" đến khi màn hình đổi số

Trong MVVM, dữ liệu chạy **một vòng, một chiều**: sự kiện đi **lên** (View → ViewModel), trạng thái đi **xuống** (ViewModel → View). Người ta gọi đây là *unidirectional data flow*.

```
           sự kiện: onTempChange(+1)
   ┌────────────────────────────────────┐
   │                                    ▼
 View (ClimateContent)            ClimateViewModel ──setState──▶ FakeClimateRepository
   ▲                                    │
   └────────────────────────────────────┘
           trạng thái: StateFlow<ClimateState>
```

Giả sử điều hòa đang **bật, 22°C**. Người dùng bấm nút "+" của nhiệt độ.

## Sequence diagram

```mermaid
sequenceDiagram
    actor U as Người dùng
    participant BTN as StepButton +<br/>(TemperaturePanel)
    participant CC as ClimateContent
    participant CS as ClimateScreen
    participant VM as ClimateViewModel
    participant REPO as FakeClimateRepository
    participant SF as _uiState<br/>(MutableStateFlow)
    participant C as Compose runtime

    U->>BTN: chạm
    BTN->>CC: onClick = { onTempChange(+1) }
    CC->>VM: onTempChange(+1)<br/>(lambda = vm::onTempChange)
    VM->>VM: isOn? → có<br/>22 + 1*TEMP_STEP_C = 23<br/>coerceIn(16, 28) → 23
    VM->>VM: applyState(copy(temperatureC = 23))
    VM->>REPO: setState(state 23°C)
    VM->>SF: _uiState.value = state 23°C
    SF-->>CS: collectAsStateWithLifecycle()<br/>nhận giá trị mới
    CS->>C: State<ClimateState> đổi → đánh dấu cần recompose
    C->>CS: Recomposition (ở frame kế tiếp)
    CS->>CC: ClimateContent(state = 23°C, ...)
    CC->>BTN: Text("23°C")
    C-->>U: Layout → Drawing → màn hình hiện 23°C
```

## Từng bước, đối chiếu với source

### Bước 1: Nút "+" gọi lambda

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
            StepButton(
                text = stringResource(R.string.increase),
                description = stringResource(R.string.temp_up_description),
                enabled = state.isOn,
                onClick = { onTempChange(+1) },
                testTag = ClimateTestTags.TEMP_UP,
            )
```

`onClick = { onTempChange(+1) }` là một **lambda**: một đoạn code được gói lại để chạy **sau**, khi bấm. Nó giống `std::function<void()>` chứa `[&]{ onTempChange(+1); }`.

Nút không biết `onTempChange` làm gì. Nó chỉ gọi hàm được đưa vào.

### Bước 2: Lambda đi lên tới ViewModel

`onTempChange` là tham số của `ClimateContent`. `ClimateScreen` đã truyền vào đó **tham chiếu hàm** của ViewModel:

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
        onTempChange = vm::onTempChange,
```

`vm::onTempChange` giống `std::bind(&ClimateViewModel::onTempChange, vm, _1)`. Kết quả là gọi `onTempChange(+1)` trong View chính là gọi `vm.onTempChange(+1)`.

### Bước 3: ViewModel kiểm tra luật và tính giá trị mới

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
    fun onTempChange(delta: Int) {
        val current = _uiState.value
        // Từ chối ngay cả khi UI quên disable nút: ViewModel là chốt chặn cuối cùng
        if (!current.isOn) return

        val newTemp = (current.temperatureC + delta * TEMP_STEP_C)
            .coerceIn(MIN_TEMP_C, MAX_TEMP_C)
        applyState(current.copy(temperatureC = newTemp))
    }
```

- `current.copy(temperatureC = newTemp)` tạo object **mới**: `isOn` và `fanLevel` giữ nguyên, chỉ `temperatureC` đổi.
- Nếu đang 28°C, `coerceIn` trả lại 28. Object mới bằng object cũ, nên `applyState` dừng sớm và không phát gì cả.

### Bước 4: Ghi repository, rồi phát trạng thái mới

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
    private fun applyState(newState: ClimateState) {
        // Không ghi lại khi không có gì đổi (ví dụ bấm "+" lúc đã ở 28 độ)
        if (newState == _uiState.value) return
        repository.setState(newState)
        _uiState.value = newState
    }
```

Gán `_uiState.value = newState` là lúc **phát** giá trị mới cho mọi bên đang lắng nghe.

### Bước 5: `collectAsStateWithLifecycle` nhận giá trị và báo Compose

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
    val state by vm.uiState.collectAsStateWithLifecycle()
```

Hàm này lắng nghe `StateFlow`. Mỗi khi có giá trị mới, nó ghi vào một `State` của Compose. Compose biết `ClimateScreen` đã đọc `state`, nên đánh dấu `ClimateScreen` cần vẽ lại.

### Bước 6: Recomposition, rồi vẽ ra pixel

Ở frame kế tiếp, Compose gọi lại `ClimateScreen`. Hàm này gọi `ClimateContent` với `state` mới. `Text` nhiệt độ nhận chuỗi `"23°C"`, rồi Compose đo lại, vẽ lại, và màn hình đổi số. Phần nào được chạy lại, phần nào được bỏ qua: xem [`04-compose-ve-ui.md`](04-compose-ve-ui.md) mục 8.

Toàn bộ vòng này chạy trên **main thread** (UI thread), không có thread phụ. Repository giả chỉ gán một biến nên rất nhanh.

## Các khái niệm

### StateFlow

**StateFlow** là một "hộp" luôn chứa **đúng một giá trị hiện tại**, và báo cho người nghe mỗi khi giá trị đổi. Nó thuộc thư viện Kotlin Coroutines (`kotlinx.coroutines.flow`).

So với C/C++, StateFlow giống một biến kèm danh sách callback kiểu observer, hoặc signal `valueChanged` của Qt gắn với một property:

| StateFlow | Qt / C++ |
|---|---|
| `_uiState.value = x` | `setValue(x)`, phát `valueChanged(x)` |
| `uiState.value` | `value()` getter |
| Người nghe mới nhận **ngay** giá trị hiện tại | Phải tự gọi getter một lần sau khi `connect` |
| Bỏ qua nếu giá trị mới `==` giá trị cũ | Thường phải tự viết `if (x == m_value) return;` |

Nó có những đặc điểm quan trọng sau:
- **Luôn có giá trị.** Khởi tạo bằng `MutableStateFlow(repository.getState())`, nên không bao giờ "rỗng".
- **So sánh bằng `equals`.** Đặt lại một `ClimateState` bằng giá trị cũ thì người nghe không bị gọi. `data class` tự sinh `equals` so sánh từng trường.
- **Gộp giá trị (conflate).** Nếu giá trị đổi nhiều lần trước khi người nghe kịp đọc, người nghe chỉ thấy giá trị **mới nhất**. Với UI đây là điều tốt: không cần vẽ những trạng thái trung gian.

### `collectAsStateWithLifecycle()`

Hàm này **nối StateFlow vào Compose**, và chỉ lắng nghe khi màn hình thật sự hiển thị.

- *collect*: lắng nghe Flow (chạy một coroutine bên dưới).
- *AsState*: chuyển giá trị nhận được thành `State<T>` của Compose. Compose tự theo dõi ai đọc `State`.
- *WithLifecycle*: chỉ lắng nghe khi Activity ở trạng thái `STARTED` trở lên. Khi app xuống nền (người dùng mở bản đồ), việc lắng nghe dừng. Khi app quay lại, nó lắng nghe lại và nhận ngay giá trị mới nhất.

Hàm này đến từ thư viện `androidx.lifecycle:lifecycle-runtime-compose`, khai báo trong `app/build.gradle.kts`.

`by` trong `val state by ...` là **delegate**: mỗi lần đọc `state`, Kotlin thực chất đọc `.value` của `State<ClimateState>`. Nhờ vậy code viết `state.isOn` thay vì `stateHolder.value.isOn`.

### Recomposition

**Recomposition** là việc Compose **gọi lại** hàm `@Composable` khi `State` mà hàm đó đọc thay đổi, để cập nhật UI.

- Không có `setText()`. UI là kết quả của việc gọi hàm với dữ liệu mới.
- Compose chỉ gọi lại những hàm **bị ảnh hưởng**. Hàm nào có tham số không đổi thì có thể được **bỏ qua** (skip).
- Recomposition có thể chạy nhiều lần và không theo thứ tự bạn đoán. Vì vậy hàm `@Composable` không được có "tác dụng phụ", ví dụ ghi file hay gọi repository.

## Khi điều hòa đang tắt thì sao?

1. `enabled = state.isOn` là `false`, nên `FilledTonalButton` bị vô hiệu hóa. Chạm vào không gọi `onClick`.
2. Kể cả khi có đường nào đó gọi `vm.onTempChange(+1)`, dòng `if (!current.isOn) return` chặn lại.
3. Vì không có giá trị mới, StateFlow không phát gì và không có recomposition.

Unit test `whenOff_temperatureAndFanCannotChange` kiểm tra lớp thứ 2. UI test `whenOff_onlyPowerCallbackFires` kiểm tra lớp thứ 1.

## Khi Activity bị tạo lại (đổi sáng/tối)

```mermaid
sequenceDiagram
    participant SYS as Hệ thống (đổi uiMode sáng/tối)
    participant A1 as MainActivity (cũ)
    participant VMS as ViewModelStore
    participant A2 as MainActivity (mới)
    participant VM as ClimateViewModel

    SYS->>A1: uiMode đổi → hủy Activity
    A1->>VMS: giữ lại ViewModel (vì là đổi cấu hình)
    SYS->>A2: tạo Activity mới
    A2->>VMS: by viewModels { ... }
    VMS-->>A2: trả lại ClimateViewModel CŨ (factory không được gọi)
    A2->>VM: ClimateScreen(vm) → collectAsStateWithLifecycle()
    VM-->>A2: giá trị hiện tại: bật, 23°C
```

`StateFlow` luôn giữ giá trị hiện tại. Vì vậy Activity mới vừa bắt đầu lắng nghe là nhận ngay trạng thái, không bị chớp về 22°C.

## Lỗi người mới hay mắc

**1. Sửa object trong StateFlow thay vì gán object mới**

Nếu `ClimateState` có trường `var`, đoạn sau **không** phát gì, vì vẫn là cùng một object:
```kotlin
_uiState.value.temperatureC = 23   // sai: không biên dịch vì temperatureC là val
```
Đúng:
```kotlin
applyState(current.copy(temperatureC = newTemp))
```

**2. Dùng `collectAsState()` thay vì `collectAsStateWithLifecycle()`**

Sai:
```kotlin
val state by vm.uiState.collectAsState()
```
Cách này vẫn chạy, nhưng tiếp tục lắng nghe cả khi app đã xuống nền. Với nguồn dữ liệu thật (ví dụ đọc CAN liên tục), đó là tốn CPU vô ích. Đúng:
```kotlin
val state by vm.uiState.collectAsStateWithLifecycle()
```

**3. Gọi repository trực tiếp từ UI**

Sai:
```kotlin
onClick = { repository.setState(state.copy(temperatureC = state.temperatureC + 1)) }
```
Cách này bỏ qua luật 16–28 và luật "tắt thì không chỉnh". UI cũng không được cập nhật, vì không ai phát giá trị mới vào StateFlow. Đúng: mọi thay đổi đi qua ViewModel.
