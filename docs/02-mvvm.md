# 02. MVVM

**MVVM** (Model – View – ViewModel) là cách chia code màn hình thành ba phần. Mỗi phần chỉ lo một việc, và chỉ biết phần nằm ngay dưới nó.

## Ba phần trong app này

| Phần | Một câu | File trong app |
|---|---|---|
| **Model** | Dữ liệu và nơi lấy/ghi dữ liệu, không biết gì về màn hình | `data/ClimateState.kt`, `data/ClimateRepository.kt`, `data/FakeClimateRepository.kt` |
| **ViewModel** | Giữ trạng thái màn hình và quyết định thay đổi nào hợp lệ | `ui/climate/ClimateViewModel.kt` |
| **View** | Vẽ trạng thái lên màn hình và báo lại khi người dùng bấm | `ui/climate/ClimateScreen.kt` (`ClimateScreen`, `ClimateContent`) |

`MainActivity.kt` không thuộc phần nào. Nó chỉ **lắp ráp**: tạo repository, tạo ViewModel, đưa ViewModel cho View. Việc này giống hàm `main()` trong C++ khởi tạo các object rồi nối chúng với nhau.

## Sơ đồ phụ thuộc

Mũi tên `A --> B` nghĩa là "A biết B" (A `import` B). Ngược lại thì không.

```mermaid
flowchart TD
    MA["MainActivity<br/>(lắp ráp)"]
    subgraph View
        CS["ClimateScreen(vm)"]
        CC["ClimateContent(state, onPowerClick, onTempChange, onFanChange)"]
    end
    subgraph ViewModel
        VM["ClimateViewModel"]
    end
    subgraph Model
        REPO["ClimateRepository<br/>(interface)"]
        FAKE["FakeClimateRepository"]
        ST["ClimateState<br/>(data class)"]
    end

    MA --> CS
    MA --> VM
    MA --> FAKE
    CS --> VM
    CS --> CC
    CC --> ST
    VM --> REPO
    VM --> ST
    FAKE -. implements .-> REPO
    REPO --> ST
```

Quy tắc: **View → ViewModel → Repository**, chỉ một chiều.
- `ClimateViewModel` không import gì từ `ClimateScreen.kt`.
- `FakeClimateRepository` không biết ViewModel tồn tại.
- `ClimateContent` thậm chí không biết ViewModel. Nó chỉ nhận `ClimateState` và các lambda.

So với C++: giống việc tách thư viện `libclimate_core` (không phụ thuộc Qt) khỏi `libclimate_ui` (phụ thuộc Qt và core). Core phải test được mà không cần màn hình.

## Model

**Model** là dữ liệu thuần, cộng với "cửa" để đọc/ghi dữ liệu đó.

### `ClimateState`: dữ liệu

📄 `app/src/main/java/com/example/climate/data/ClimateState.kt`
```kotlin
data class ClimateState(
    val isOn: Boolean = false,
    val temperatureC: Int = 22,
    val fanLevel: Int = 1,
)
```

Giá trị mặc định ở đây chính là yêu cầu "mặc định tắt, 22 độ, quạt mức 1".

Mọi trường là `val` (không đổi được). Muốn đổi thì tạo object mới bằng `copy()`. Lý do: StateFlow và Compose phát hiện thay đổi bằng cách so sánh object cũ với object mới. Nếu sửa trực tiếp object cũ thì cả hai vẫn là "một object", không ai biết đã có thay đổi.

### `ClimateRepository`: hợp đồng

📄 `app/src/main/java/com/example/climate/data/ClimateRepository.kt`
```kotlin
interface ClimateRepository {
    /** Đọc trạng thái hiện tại của điều hòa. */
    fun getState(): ClimateState

    /** Ghi trạng thái mới xuống điều hòa. */
    fun setState(newState: ClimateState)
}
```

`interface` giống một class C++ chỉ toàn hàm `virtual ... = 0`. ViewModel chỉ biết interface này. Vì vậy có thể thay bản giả bằng bản đọc xe thật mà không sửa ViewModel (xem [`08-mo-rong.md`](08-mo-rong.md)).

### `FakeClimateRepository`: bản giả lập

📄 `app/src/main/java/com/example/climate/data/FakeClimateRepository.kt`
```kotlin
class FakeClimateRepository(
    initialState: ClimateState = ClimateState(),
) : ClimateRepository {

    // private: bên ngoài chỉ đọc/ghi qua hai hàm của interface
    private var currentState: ClimateState = initialState

    override fun getState(): ClimateState = currentState

    override fun setState(newState: ClimateState) {
        currentState = newState
    }
}
```

Bản giả chỉ là một biến trong RAM, không chạm tới phần cứng. Tham số `initialState` giúp test tạo repository với trạng thái bất kỳ.

## ViewModel

**ViewModel** là object giữ trạng thái của một màn hình, và **sống lâu hơn Activity**. Khi Activity bị hủy rồi tạo lại (đổi sáng/tối, xoay màn hình), hệ thống trả lại đúng ViewModel cũ.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
class ClimateViewModel(
    // Nhận repository qua constructor để test có thể đưa vào bản giả của riêng mình
    private val repository: ClimateRepository,
) : ViewModel() {

    // Chỉ ViewModel được ghi; bên ngoài chỉ được đọc qua uiState
    private val _uiState = MutableStateFlow(repository.getState())
    val uiState: StateFlow<ClimateState> = _uiState.asStateFlow()
```

Ba điểm cần chú ý:

1. **Dependency qua constructor.** ViewModel không tự `new` repository. Ai tạo ViewModel thì đưa repository vào. Đây là "dependency injection" bằng tay, giống truyền con trỏ interface vào constructor trong C++.
2. **`MutableStateFlow` là `private`, chỉ đưa ra ngoài `StateFlow` (chỉ đọc).** Giống C++ để biến thành viên `private` và chỉ có getter `const&`. View không thể tự ý ghi trạng thái.
3. **Không import `androidx.compose.*`, không giữ `Context`.** ViewModel sống lâu hơn Activity. Nếu nó giữ con trỏ tới Activity cũ thì Activity đó không được giải phóng (memory leak). Thêm nữa, không phụ thuộc Android UI nên test được trên JVM.

### Luật nghiệp vụ nằm trong ViewModel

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

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
    companion object {
        const val MIN_TEMP_C = 16
        const val MAX_TEMP_C = 28
        const val TEMP_STEP_C = 1
        const val MIN_FAN_LEVEL = 1
        const val MAX_FAN_LEVEL = 5
        const val FAN_STEP = 1
```

- Giới hạn 16–28 và 1–5 là **hằng số trong ViewModel**. View không biết các con số này.
- Khi tắt, nút trên UI bị disable, và **ViewModel cũng `return` sớm**. Hai lớp bảo vệ: nếu sau này ai đó thêm một nút mới mà quên disable, luật vẫn đúng.
- `coerceIn(min, max)` giống `std::clamp(value, min, max)`.

### Ghi xuống repository và cập nhật trạng thái

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
    private fun applyState(newState: ClimateState) {
        // Không ghi lại khi không có gì đổi (ví dụ bấm "+" lúc đã ở 28 độ)
        if (newState == _uiState.value) return
        repository.setState(newState)
        _uiState.value = newState
    }
```

## View

**View** là phần vẽ. Trong Compose, View là các hàm có chú thích `@Composable`. Ở app này View được tách làm hai:

| Hàm | Biết ViewModel? | Việc |
|---|---|---|
| `ClimateScreen(vm)` | Có | Lấy state từ ViewModel, nối sự kiện về ViewModel |
| `ClimateContent(state, ...)` | Không | Chỉ vẽ theo `state`, gọi lambda khi người dùng bấm |

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
@Composable
fun ClimateScreen(vm: ClimateViewModel) {
    // Chỉ thu thập Flow khi màn hình đang hiển thị (STARTED), dừng khi app xuống nền
    val state by vm.uiState.collectAsStateWithLifecycle()

    // Truyền tham chiếu hàm (vm::onPowerClick), không gọi hàm (vm.onPowerClick())
    ClimateContent(
        state = state,
        onPowerClick = vm::onPowerClick,
        onTempChange = vm::onTempChange,
        onFanChange = vm::onFanChange,
    )
}
```

Chi tiết cách vẽ ở [`04-compose-ve-ui.md`](04-compose-ve-ui.md).

## Lắp ráp trong `MainActivity`

📄 `app/src/main/java/com/example/climate/MainActivity.kt`
```kotlin
    private val viewModel: ClimateViewModel by viewModels {
        ClimateViewModel.factory(FakeClimateRepository())
    }
```

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
        fun factory(repository: ClimateRepository): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { ClimateViewModel(repository) }
            }
```

- `by viewModels { ... }` xin ViewModel từ hệ thống. Lần đầu, hệ thống gọi factory để tạo. Những lần Activity được tạo lại sau đó, hệ thống trả về ViewModel đã có.
- Factory cần thiết vì `ClimateViewModel` có tham số constructor. Hệ thống không tự biết phải đưa repository nào vào.

## Vì sao phải tách?

| Lợi ích | Cụ thể trong app này |
|---|---|
| **Test dễ** | `ClimateViewModelTest` chạy trên JVM trong vài giây, không cần xe hay emulator |
| **Sống sót khi tạo lại Activity** | Đổi sáng/tối không làm điều hòa quay về 22°C (`ClimateScreenTest.recreateActivity_keepsState`) |
| **Thay nguồn dữ liệu** | Thay `FakeClimateRepository` bằng bản đọc xe thật mà không sửa ViewModel hay UI |
| **Xem UI không cần chạy app** | `ClimateContent` có `@Preview` vì nó không cần ViewModel |
| **Luật nằm một chỗ** | Giới hạn 16–28 chỉ ở ViewModel. UI không lặp lại con số này |

## Lỗi người mới hay mắc

**1. Đặt luật nghiệp vụ trong View**

Sai (`ClimateContent` tự kẹp giới hạn):
```kotlin
onClick = { if (state.temperatureC < 28) onTempChange(+1) }
```
Đúng (View chỉ báo hướng, ViewModel quyết định):
```kotlin
onClick = { onTempChange(+1) },
```

**2. Để lộ `MutableStateFlow`**

Sai:
```kotlin
val uiState = MutableStateFlow(repository.getState())   // ai cũng ghi được
```
Đúng:
```kotlin
private val _uiState = MutableStateFlow(repository.getState())
val uiState: StateFlow<ClimateState> = _uiState.asStateFlow()
```

**3. ViewModel giữ Context hoặc Activity**

Sai:
```kotlin
class ClimateViewModel(private val activity: MainActivity) : ViewModel()
```
Activity bị hủy khi đổi sáng/tối, nhưng ViewModel vẫn giữ con trỏ tới nó, gây leak. Đúng: ViewModel chỉ nhận những thứ không thuộc UI, như `ClimateRepository`.

**4. Tự `new` ViewModel trong Activity**

Sai:
```kotlin
private val viewModel = ClimateViewModel(FakeClimateRepository())
```
Mỗi lần Activity được tạo lại sẽ có một ViewModel mới, trạng thái mất hết. Đúng: dùng `by viewModels { ... }` như trong `MainActivity.kt`.
