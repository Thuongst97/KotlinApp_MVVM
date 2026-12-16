# 05. Kotlin cho người biết C++

Kotlin là ngôn ngữ chạy trên JVM (và Android Runtime), có kiểu tĩnh như C++, nhưng **mặc định an toàn hơn**: không có con trỏ thô, không tự quản lý bộ nhớ, `null` phải khai báo rõ.

Tài liệu này chỉ nói về cú pháp **có trong app**. Mỗi mục đối chiếu với C++.

## Bảng tra nhanh

| Kotlin (trong app) | C++ gần nhất |
|---|---|
| `val x = 1` | `const auto x = 1;` |
| `var x = 1` | `auto x = 1;` |
| `fun f(a: Int): Int` | `int f(int a)` |
| `fun f() = expr` | `auto f() { return expr; }` |
| `class A(private val r: R)` | `class A { R r_; public: explicit A(R r) : r_(r) {} };` |
| `class B : A()` | `class B : public A` |
| `interface I { fun f() }` | `struct I { virtual void f() = 0; virtual ~I() = default; };` |
| `override fun f()` | `void f() override` |
| `data class S(val a: Int)` | `struct S { const int a; bool operator==(const S&) const = default; };` + hàm `copy` |
| `companion object { const val K = 1 }` | `static constexpr int K = 1;` trong class |
| `object Tags { const val A = "a" }` | `namespace Tags { constexpr const char* A = "a"; }` |
| `{ x -> x + 1 }` | `[](int x) { return x + 1; }` |
| `vm::onPowerClick` | `std::bind(&VM::onPowerClick, vm)` |
| `(Int) -> Unit` | `std::function<void(int)>` |
| `if (c) a else b` (biểu thức) | `c ? a : b` |
| `x.coerceIn(lo, hi)` | `std::clamp(x, lo, hi)` |
| `"$count"` | `std::to_string(count)` / `std::format("{}", count)` |
| `lateinit var` | Thành viên khởi tạo sau, nhưng truy cập trước khi gán thì ném exception thay vì UB |

## `val` và `var`

**`val`** là biến chỉ gán một lần. **`var`** là biến gán lại được.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
        val current = _uiState.value
```

📄 `app/src/main/java/com/example/climate/data/FakeClimateRepository.kt`
```kotlin
    private var currentState: ClimateState = initialState
```

Kiểu được **suy luận** như `auto`. Ghi rõ kiểu sau dấu `:` khi muốn: `var currentState: ClimateState`.

Chú ý: `val` giống `T* const` hơn là `const T`. Không gán lại được, nhưng nếu object bên trong có thể sửa thì vẫn sửa được. Trong app, `ClimateState` có mọi trường là `val` nên nó bất biến hoàn toàn.

## Hàm

📄 `app/src/main/java/com/example/climate/data/FakeClimateRepository.kt`
```kotlin
    override fun getState(): ClimateState = currentState
```

- `fun` khai báo hàm. Kiểu trả về đứng **sau** dấu `:`, giống trailing return type `auto f() -> T`.
- `= expr` là hàm một biểu thức, không cần `{ return ...; }`.
- Không có dấu `;` cuối dòng.
- Hàm không trả gì có kiểu `Unit`, tương đương `void`.

### Tham số mặc định và tham số có tên

📄 `app/src/main/java/com/example/climate/data/ClimateState.kt`
```kotlin
data class ClimateState(
    val isOn: Boolean = false,
    val temperatureC: Int = 22,
    val fanLevel: Int = 1,
)
```

📄 `app/src/test/java/com/example/climate/ui/climate/ClimateViewModelTest.kt`
```kotlin
        val custom = ClimateState(isOn = true, temperatureC = 18, fanLevel = 4)
```

C++ có tham số mặc định, nhưng **không có** tham số có tên. Trong Kotlin có thể viết `ClimateState(fanLevel = 4)` và bỏ qua hai tham số đầu. Compose dùng tính năng này ở mọi nơi: `Text(text = ..., fontSize = ...)`.

Dấu `,` thừa sau tham số cuối (trailing comma) là hợp lệ. Nó giúp diff git gọn hơn khi thêm tham số.

## Class, constructor, kế thừa

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
class ClimateViewModel(
    // Nhận repository qua constructor để test có thể đưa vào bản giả của riêng mình
    private val repository: ClimateRepository,
) : ViewModel() {
```

Dòng này làm ba việc cùng lúc:
1. Khai báo **primary constructor** nhận `repository`.
2. `private val` biến tham số đó thành **biến thành viên** private, giống `: repository_(repository)` trong initializer list.
3. `: ViewModel()` là kế thừa `ViewModel` và gọi constructor của nó, giống `: public ViewModel()`.

Class Kotlin mặc định là `final`, không cho kế thừa. `ViewModel` được khai báo `abstract` nên kế thừa được.

### `interface` và `override`

📄 `app/src/main/java/com/example/climate/data/FakeClimateRepository.kt`
```kotlin
class FakeClimateRepository(
    initialState: ClimateState = ClimateState(),
) : ClimateRepository {
```

`: ClimateRepository` (không có `()`) là **implement interface**. Interface không có constructor. Mọi hàm ghi đè phải có từ khóa `override`, bắt buộc chứ không tùy chọn như C++.

Chú ý `initialState` **không có** `val`, nên nó chỉ là tham số constructor, không thành biến thành viên. Nó được dùng một lần để khởi tạo `currentState`.

### Truy cập

| Kotlin | C++ |
|---|---|
| `public` (mặc định!) | `public` |
| `private` (trong class) | `private` |
| `private` (cấp file, ngoài class) | `static` ở namespace scope (chỉ thấy trong file) |
| `internal` | Thấy trong cùng module. Gần với "không export khỏi thư viện" |

Trong `ClimateScreen.kt`, `HeaderRow`, `StepButton`, `MinTouchTarget`... là `private` cấp file. Giống hàm `static` trong file `.cpp`.

## `data class`

**`data class`** là class chỉ để chứa dữ liệu. Kotlin tự sinh `equals`, `hashCode`, `toString`, `copy`.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
        applyState(current.copy(isOn = !current.isOn))
```

- `copy(isOn = ...)` tạo object mới, giống hệt object cũ trừ trường được nêu. C++ phải viết tay: `auto s = current; s.isOn = !s.isOn;`. Nhưng ở C++ thì `s` sửa được, còn ở đây không.
- `==` trong Kotlin gọi `equals`, tức so sánh **giá trị**, giống `operator==` được `= default`. So sánh **địa chỉ** dùng `===`.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
        if (newState == _uiState.value) return
```

## `companion object` và `const val`

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
    companion object {
        const val MIN_TEMP_C = 16
        const val MAX_TEMP_C = 28
```

Kotlin không có từ khóa `static`. Thứ thuộc về **class** (không thuộc từng object) đặt trong `companion object`. Truy cập bằng `ClimateViewModel.MAX_TEMP_C`, giống `ClimateViewModel::MAX_TEMP_C`.

`const val` là hằng số lúc biên dịch, giống `constexpr`. Chỉ dùng được với kiểu cơ bản và `String`.

`fun factory(...)` trong `companion object` giống một **static factory method**.

## `object`: singleton

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
object ClimateTestTags {
    const val POWER_BUTTON = "power_button"
```

`object` khai báo một class **có đúng một instance**, được tạo lười lúc dùng lần đầu. Ở đây nó chỉ dùng như một namespace chứa hằng số.

## Null safety

App này không dùng kiểu nullable, nhưng bạn cần biết vì nó là khác biệt lớn nhất so với C++:

- `ClimateState` **không bao giờ** là `null`. Trình biên dịch chặn gán `null`.
- Muốn cho phép `null` phải ghi `ClimateState?`, và phải kiểm tra trước khi dùng.
- Không có "dereference con trỏ null" kiểu UB.

`lateinit var` trong test là ngoại lệ có kiểm soát: "biến này khác null, nhưng gán sau constructor":

📄 `app/src/test/java/com/example/climate/ui/climate/ClimateViewModelTest.kt`
```kotlin
    private lateinit var repository: FakeClimateRepository
    private lateinit var viewModel: ClimateViewModel
```

Đọc trước khi gán thì ném `UninitializedPropertyAccessException`, rõ ràng hơn UB.

## Lambda và tham chiếu hàm

**Lambda** là hàm không tên viết bằng `{ tham số -> thân }`. Nếu chỉ có một tham số, có thể bỏ tên và dùng `it`.

📄 `app/src/androidTest/java/com/example/climate/ClimateContentTest.kt`
```kotlin
                    onPowerClick = { events += "power" },
                    onTempChange = { delta -> events += "temp$delta" },
```

- `{ events += "power" }` giống `[&]{ events.push_back("power"); }`. Lambda Kotlin **tự bắt theo tham chiếu** mọi biến dùng tới (`events`), không cần ghi `[&]`.
- `"temp$delta"` là **string template**, chèn giá trị biến vào chuỗi.

### Trailing lambda

Nếu tham số **cuối** là hàm, lambda có thể đặt ra **ngoài** ngoặc:

📄 `app/src/test/java/com/example/climate/ui/climate/ClimateViewModelTest.kt`
```kotlin
        repeat(20) { viewModel.onTempChange(+1) }
```

`repeat(20) { ... }` là `repeat(20, { ... })`, tương đương `for (int i = 0; i < 20; ++i) { ... }`. Compose dùng cú pháp này khắp nơi: `Row(...) { con }`, `Button(onClick = ...) { Text(...) }`.

### Tham chiếu hàm `::`

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
        onPowerClick = vm::onPowerClick,
```

`vm::onPowerClick` là một **giá trị hàm** gắn sẵn với object `vm`. Nó có kiểu `() -> Unit`, nên truyền được vào tham số `onPowerClick: () -> Unit`.

### Kiểu hàm

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
    onTempChange: (Int) -> Unit,
```

`(Int) -> Unit` là kiểu hàm nhận `Int`, không trả gì. `@Composable () -> Unit` là kiểu hàm Composable, chỉ được gọi trong Composable khác. Đây là kiểu của tham số `content` trong `ClimateTheme`.

## Extension function / property

**Extension** là "gắn thêm" hàm vào class có sẵn mà không sửa class đó.

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`
```kotlin
private val MinTouchTarget = 76.dp
```

`dp` là extension property trên `Int`, do Compose định nghĩa. `76.dp` tạo một giá trị `Dp`. Gần nhất bên C++ là user-defined literal: `constexpr Dp operator""_dp(unsigned long long v)`, rồi dùng `76_dp`.

`coerceIn` cũng là extension function trên `Int` của thư viện chuẩn Kotlin:

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
        val newLevel = (current.fanLevel + delta * FAN_STEP)
            .coerceIn(MIN_FAN_LEVEL, MAX_FAN_LEVEL)
```

## Delegate `by`

📄 `app/src/main/java/com/example/climate/MainActivity.kt`
```kotlin
    private val viewModel: ClimateViewModel by viewModels {
        ClimateViewModel.factory(FakeClimateRepository())
    }
```

`by` nghĩa là "**ủy quyền** việc lấy giá trị cho object khác". Mỗi lần đọc `viewModel`, Kotlin hỏi object do `viewModels { ... }` trả về. Lần đầu nó tạo (hoặc lấy lại) ViewModel, các lần sau trả về cùng object. Giống một getter lười:

```cpp
// C++ tương đương (ý tưởng)
ClimateViewModel& viewModel() {
    if (!vm_) vm_ = store.getOrCreate<ClimateViewModel>(factory);
    return *vm_;
}
```

Trong `ClimateScreen`, `val state by ...collectAsStateWithLifecycle()` cũng là delegate: đọc `state` tức là đọc `.value` của `State<ClimateState>`.

## Annotation

📄 `app/src/test/java/com/example/climate/ui/climate/ClimateViewModelTest.kt`
```kotlin
    @Test
    fun powerClick_togglesOnAndOff() {
```

`@Test`, `@Composable`, `@Preview`, `@Before` là **annotation**: thông tin gắn vào code cho công cụ khác đọc. Gần với `[[nodiscard]]` hay attribute trong C++. Nhưng `@Composable` mạnh hơn nhiều: Compose compiler plugin **viết lại** hàm có annotation này lúc biên dịch.

`@get:Rule` trong UI test nghĩa là "gắn annotation `@Rule` vào **getter** của property". JUnit cần nó ở getter.

## Package và import

📄 `app/src/main/java/com/example/climate/ui/climate/ClimateViewModel.kt`
```kotlin
package com.example.climate.ui.climate

import androidx.lifecycle.ViewModel
```

`package` giống `namespace`. `import` giống `using` một tên cụ thể. Kotlin không có file header: mọi file `.kt` cùng module tự thấy nhau qua `package` + `import`.

## Bộ nhớ

Không có `delete`, `unique_ptr`, destructor. Object được **garbage collector** của Android Runtime thu hồi khi không còn ai tham chiếu. Bạn không lo giải phóng, nhưng phải tránh **giữ tham chiếu quá lâu**. Ví dụ ViewModel giữ Activity là leak (xem [`02-mvvm.md`](02-mvvm.md)).

## Lỗi người mới hay mắc (từ góc nhìn C++)

**1. Dùng `==` mà tưởng so sánh địa chỉ**

```kotlin
ClimateState() == ClimateState()    // true  (so sánh giá trị)
ClimateState() === ClimateState()   // false (hai object khác nhau)
```

**2. Quên `override`**

Sai:
```kotlin
fun getState(): ClimateState = currentState    // lỗi biên dịch: thiếu override
```
Đúng:
```kotlin
    override fun getState(): ClimateState = currentState
```

**3. Viết `static` hoặc `#define` cho hằng số**

Sai: tìm từ khóa `static` (không tồn tại). Đúng: `const val` trong `companion object`, như `MAX_TEMP_C`.

**4. Nghĩ lambda chạy ngay**

`onClick = { onTempChange(+1) }` **không** gọi `onTempChange` lúc dòng này chạy. Nó chỉ tạo một hàm để gọi sau, giống tạo `std::function` chứ không gọi `operator()`.

**5. Quên `val` trong constructor**

Sai:
```kotlin
class ClimateViewModel(repository: ClimateRepository) : ViewModel() {
    fun onPowerClick() { repository.setState(...) }   // lỗi: repository không phải thành viên
}
```
Đúng: `private val repository: ClimateRepository`.
