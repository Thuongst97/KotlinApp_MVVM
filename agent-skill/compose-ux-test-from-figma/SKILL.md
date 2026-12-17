---
name: compose-ux-test-from-figma
description: Đọc thiết kế Figma và source Jetpack Compose của app Android, lập bảng spec UX/UI (chữ, trạng thái, kích thước vùng bấm, cỡ chữ, màu sáng/tối, bố cục trên nhiều cỡ màn hình, accessibility), rồi viết Compose UI test kiểm tra app khớp thiết kế, build và chạy test (kể cả trên Android Automotive nhiều user). Dùng khi người dùng đưa link figma.com và muốn "viết test UI/UX", "kiểm tra màn hình có đúng Figma không", "viết compose test theo thiết kế", hoặc muốn kiểm tra UI một màn hình Compose theo spec.
---

# Viết Compose test kiểm tra UX/UI từ Figma + source

Skill này biến **thiết kế Figma** thành **Compose UI test chạy được**. Mỗi yêu cầu trong thiết kế phải có một assertion. Mỗi assertion ghi rõ nó đến từ node Figma nào.

Kết quả bàn giao:
1. `docs/ux/<screen>-ux-spec.md`: bảng spec, mỗi dòng nối Figma node → Composable → assertion → tên test.
2. File test trong `app/src/androidTest/java/<package>/ux/`.
3. Các thay đổi nhỏ trong source nếu cần (chủ yếu là thêm `testTag`), có liệt kê rõ.
4. Báo cáo: lệnh đã chạy, kết quả, phần nào chưa kiểm chứng.

Đọc các file tham khảo khi tới bước tương ứng:
- [`references/01-doc-figma.md`](references/01-doc-figma.md): lấy dữ liệu từ Figma bằng Figma MCP, đổi đơn vị.
- [`references/02-doc-source.md`](references/02-doc-source.md): tìm Composable, state, testTag, strings trong source.
- [`references/03-viet-compose-test.md`](references/03-viet-compose-test.md): **chi tiết cách viết từng loại test**, API, mẫu code, lỗi hay gặp.
- [`references/04-build-va-chay.md`](references/04-build-va-chay.md): build, chạy trên thiết bị/emulator, AAOS nhiều user, đọc kết quả.
- [`templates/ux-spec-template.md`](templates/ux-spec-template.md): mẫu bảng spec.
- [`templates/ClimateUxTest.kt`](templates/ClimateUxTest.kt): file test mẫu **đã build thành công** với project ClimateDemo (Compose BOM 2026.12.00). Hãy chép cấu trúc, đừng chép số liệu.
- [`scripts/run-ux-tests.sh`](scripts/run-ux-tests.sh): script build, và nếu được cho phép thì chạy test trên một serial cụ thể.

---

## Quy tắc bắt buộc

1. **Không đoán spec.** Mọi con số (dp, sp, màu, chữ) phải đến từ Figma hoặc từ yêu cầu người dùng. Không có thì ghi `CHƯA RÕ` trong `ux-spec.md` và hỏi lại. Không tự bịa.
2. **Test phải đúng với thiết kế, không phải với code hiện tại.** Nếu code khác Figma, test phải **hỏng**. Báo cho người dùng chỗ lệch. **Không** sửa số trong test cho khớp code.
3. **Sửa source tối thiểu.** Được thêm `Modifier.testTag(...)` và hằng số tag. Muốn đổi bố cục, màu, logic thì phải hỏi trước.
4. **Tìm phần tử bằng `testTag`**, không bằng chữ hiển thị. Chữ dùng để **kiểm tra** (`assertTextEquals`), không dùng để **tìm**.
5. **Chữ lấy từ `strings.xml`** qua `context.getString(R.string.xxx)`, không gõ cứng.
6. **An toàn thiết bị:** hỏi người dùng trước khi cài app hoặc chạy test trên thiết bị. Luôn dùng `adb -s <serial>`. Không root, remount, reboot, force-stop hay gỡ app khác, không đổi cài đặt hệ thống. Trên AAOS cài bằng `--user current`.
7. **Không có thiết bị thì vẫn phải build** (`./gradlew assembleDebugAndroidTest`), và nói rõ là test **CHƯA được chạy**.

---

## Quy trình

### Bước 0: Kiểm tra đầu vào

Cần có:
- **Link Figma** của frame/màn hình (dạng `figma.com/design/<fileKey>/...?node-id=<a-b>`). Thiếu link thì hỏi. Không có quyền Figma MCP thì xin người dùng ảnh chụp và bảng spec. Xem mục "Không có Figma MCP" trong `references/01-doc-figma.md`.
- **Màn hình nào** trong source tương ứng (tên Composable hoặc file). Không rõ thì tìm theo bước 2 rồi xác nhận lại với người dùng.
- **Môi trường build:** chạy `java -version`, kiểm tra `ANDROID_HOME` hoặc `local.properties`, và `adb devices -l`. Thiếu gì thì báo người dùng, **không tự cài**.

### Bước 1: Đọc Figma → danh sách yêu cầu

Làm theo `references/01-doc-figma.md`. Tóm tắt:
1. Tách `fileKey` và `nodeId` từ URL (đổi `-` thành `:` trong node-id).
2. Gọi `create_session` của Figma MCP với `fileKey` trước mọi tool đọc file khác.
3. `get_metadata`: cây node, tên layer, kích thước, vị trí.
4. `get_variable_defs`: design token (màu, cỡ chữ, khoảng cách) cho cả mode Light/Dark.
5. `get_screenshot`: ảnh để đối chiếu bằng mắt.
6. `get_design_context` khi cần chi tiết style. **Bắt buộc** nạp skill `figma-design-to-code` (hoặc `Figma:figma-design-to-code`) trước khi gọi tool này, theo hướng dẫn của Figma MCP server.
7. Tìm **các biến thể** (variant): On/Off, Enabled/Disabled, Light/Dark, các cỡ màn hình. Mỗi biến thể thường là một nhóm test.

Ghi ra **danh sách yêu cầu kiểm tra được**, chia nhóm:

| Nhóm | Ví dụ yêu cầu từ Figma |
|---|---|
| Nội dung | Tiêu đề "Điều hòa", nhãn "Dữ liệu giả lập", định dạng "22°C" |
| Trạng thái | Biến thể Off: nút +/− mờ (disabled), chữ "Đang tắt" |
| Kích thước | Nút nguồn cao ≥ 76dp, nút bước 96×96dp |
| Typography | Số nhiệt độ 120sp, chữ thân 24sp |
| Màu / theme | Nền Light/Dark theo token `surface/background` |
| Bố cục | Cột nhiệt độ bên trái cột quạt, tỉ lệ 2:1, không chồng lấn ở 1024×600 |
| Tương tác | Bấm "+" gọi đúng hành động |
| Accessibility | Nút icon có mô tả cho TalkBack |

### Bước 2: Đọc source → bản đồ Composable

Làm theo `references/02-doc-source.md`. Cần tìm ra:
- Composable **không trạng thái** dạng `XxxContent(state, onXxx...)` để test bằng `createComposeRule()` với state cho sẵn. Đây là mục tiêu chính của test UX.
- Composable **có trạng thái** dạng `XxxScreen(vm)` hoặc Activity, dùng cho test luồng end-to-end.
- `object XxxTestTags` hoặc các chuỗi `testTag("...")` đã có.
- `res/values/strings.xml` cho mọi chữ.
- Theme (`XxxTheme(darkTheme = ...)`) để test sáng/tối.
- Thư viện test trong `app/build.gradle.kts`: `ui-test-junit4`, `ui-test-manifest` (debugImplementation), `androidx.test.ext:junit`, `androidx.test:runner`. Thiếu thì báo người dùng trước khi thêm.

### Bước 3: Lập `ux-spec.md`

Dùng `templates/ux-spec-template.md`. Mỗi dòng:

| ID | Figma node | Yêu cầu | Composable / testTag | Assertion | Test |
|---|---|---|---|---|---|
| UX-03 | `Button/Power` (12:345) | Cao ≥ 76dp | `HeaderRow` / `power_button` | `assertHeightIsAtLeast(76.dp)` | `size_touchTargets_meetSpec` |

Dòng nào thiếu `testTag` thì ghi `CẦN THÊM TAG`. Dòng nào không test tự động được (hiệu ứng chuyển động, độ mượt, cảm giác) thì ghi `KIỂM TRA TAY` kèm lý do.

### Bước 4: Bổ sung `testTag` nếu thiếu

- Thêm hằng số vào object tag sẵn có (ví dụ `ClimateTestTags`). Chưa có object thì tạo một object cạnh Composable.
- Gắn `Modifier.testTag(Tag.X)` vào **đúng phần tử** cần kiểm tra. Để đo kích thước nút thì gắn vào Button chứ không vào Text bên trong. Để đọc cỡ chữ thì gắn vào Text.
- Đặt `testTag` **cuối** chuỗi modifier, sau `size`/`padding`. Như vậy bounds đo được là bounds của phần tử đã có kích thước.
- Build lại (`./gradlew assembleDebug`) và chạy lại test cũ để chắc chưa làm hỏng gì.

### Bước 5: Viết test

Đọc kỹ `references/03-viet-compose-test.md`. Tổ chức file:

```
app/src/androidTest/java/<package>/ux/
├─ <Screen>UxTest.kt          # test ClimateContent với state cho sẵn (phần lớn test)
└─ <Screen>UxFlowTest.kt      # (tùy) luồng thật qua Activity + ViewModel
```

Trong mỗi file:
1. `private object FigmaSpec { ... }`: **mọi** con số từ Figma, mỗi dòng có comment tên node/token Figma.
2. `@get:Rule val composeRule = createComposeRule()`, import từ `androidx.compose.ui.test.junit4.v2`. Bản không có `v2` đã deprecated từ Compose 1.13.
3. Hàm `show(state, darkTheme, override)` để dựng nội dung, có thể bọc `DeviceConfigurationOverride`.
4. Mỗi nhóm yêu cầu là một hoặc vài test. Tên test dạng `nhóm_điềuKiện_kếtQuả`, ví dụ `size_touchTargets_meetSpec`.
5. Thông báo lỗi assert phải nói được **giá trị thật** để người đọc biết lệch bao nhiêu.

Thứ tự viết, từ chắc chắn tới dễ vỡ:
1. Nội dung chữ và trạng thái enabled/disabled.
2. Callback khi bấm.
3. Kích thước vùng bấm (`assertHeightIsAtLeast`, `assertWidthIsAtLeast`).
4. Cỡ chữ (qua `GetTextLayoutResult`).
5. Bố cục tương đối (bounds, không chồng lấn) trên nhiều cỡ màn hình (`DeviceConfigurationOverride.ForcedSize`).
6. Font scale lớn (`DeviceConfigurationOverride.FontScale`).
7. Accessibility (`contentDescription`, `hasClickAction`).
8. Màu / sáng tối (`captureToImage`). Dùng ngưỡng (luminance) hoặc dung sai, **không** so khớp từng bit.

### Bước 6: Build

```bash
./gradlew assembleDebug assembleDebugAndroidTest
```

Sửa mọi lỗi biên dịch. Lỗi `Unresolved reference` thường do thiếu import extension: xem bảng import trong `references/03-viet-compose-test.md`. Chạy thêm `./gradlew lintDebug` để chắc không thêm lỗi lint.

### Bước 7: Chạy test

Làm theo `references/04-build-va-chay.md`.
- **Hỏi người dùng** trước, và hỏi dùng serial nào nếu có nhiều thiết bị.
- Trên AAOS: kiểm tra `getprop ro.build.version.sdk` và `pm list features | grep automotive`. Thử `connectedDebugAndroidTest`, rồi nếu lỗi vì nhiều user thì cài tay `--user current` và chạy `am instrument --user current`.
- Có thể dùng `scripts/run-ux-tests.sh <serial>`.

### Bước 8: Xử lý test hỏng

Với mỗi test hỏng, phân loại **trước khi sửa**:

| Loại | Dấu hiệu | Làm gì |
|---|---|---|
| **Code lệch Figma** | Giá trị thật khác spec (ví dụ cao 64dp, spec 76dp) | **Giữ test hỏng.** Báo người dùng: node Figma, giá trị mong đợi, giá trị thật, file:dòng trong source |
| **Test viết sai** | Sai tag, sai đơn vị, đo nhầm phần tử, ngưỡng màu quá chặt | Sửa test, ghi lý do trong báo cáo |
| **Spec không rõ** | Figma có hai giá trị mâu thuẫn, hoặc thiếu biến thể | Đánh dấu `CHƯA RÕ`, hỏi người dùng |
| **Môi trường** | Màn hình tắt/khóa, sai user, chưa cài APK test | Sửa môi trường theo `references/04-build-va-chay.md`, rồi chạy lại |

Không dùng `@Ignore`, không xóa assertion, không nới dung sai chỉ để cho xanh.

### Bước 9: Báo cáo

Ngắn gọn, gồm:
- Lệnh đã chạy và kết quả (số test pass/fail, đường dẫn báo cáo HTML).
- Danh sách **chỗ app lệch Figma**: ID spec, node Figma, mong đợi / thực tế, file:dòng.
- Các thay đổi trong source (tag mới).
- Phần chưa kiểm chứng: test chưa chạy vì không có thiết bị, các mục `KIỂM TRA TAY`, `CHƯA RÕ`.
