# UX spec: <Tên màn hình>

- **Figma:** <link frame>, node `<nodeId>`, đọc ngày <YYYY-MM-DD>
- **Biến thể đã đọc:** <On / Off / Light / Dark / 1280×720 / 1024×600 ...>
- **Đổi đơn vị:** <1 px Figma = 1 dp | dp = px / (dpi/160), dpi = ...>
- **Source:** `<file Content Composable>`, tag object `<XxxTestTags>`
- **File test:** `app/src/androidTest/java/<package>/ux/<Screen>UxTest.kt`

## Trạng thái các dòng

`OK` có test · `CẦN THÊM TAG` · `KIỂM TRA TAY` · `CHƯA RÕ` (hỏi lại) · `LỆCH` (test hỏng vì app khác Figma)

## Bảng spec

| ID | Nhóm | Figma node / token | Yêu cầu (giá trị Figma) | Composable / testTag | Assertion | Test | Trạng thái |
|---|---|---|---|---|---|---|---|
| UX-01 | Nội dung | `Text/Status` | Bật: "Đang bật" · Tắt: "Đang tắt" | `HeaderRow` / `status_text` | `assertTextEquals(R.string.status_*)` | `content_matchesFigmaTexts_whenOn`, `state_offVariant_disablesAdjustButtons` | OK |
| UX-02 | Trạng thái | Variant `Off` | Nút +/− disabled, nút nguồn enabled | `StepButton` / `temp_up`... | `assertIsNotEnabled()` | `state_offVariant_disablesAdjustButtons` | OK |
| UX-03 | Kích thước | `Button/Power` | Cao ≥ 76dp | `HeaderRow` / `power_button` | `assertHeightIsAtLeast(76.dp)` | `size_touchTargets_meetSpec` | OK |
| UX-04 | Typography | `Display/Temperature` | 120sp | `TemperaturePanel` / `temperature_value` | `fontSize() == 120.sp` | `typography_fontSizes_matchSpec` | OK |
| UX-05 | Màu | `color/background` Dark = `#121212` | Nền tối | `Surface` / root | `luminance < 0.2` | `theme_dark_backgroundIsDark` | OK |
| UX-06 | Bố cục | Frame 1024×600 | Không chồng lấn, nhiệt độ bên trái quạt | nhiều tag | bounds | `layout_smallestCarScreen_noOverlap` | OK |
| UX-07 | Accessibility | Annotation "icon button có label" | Nút +/− có mô tả | `StepButton` | `ContentDescription` | `accessibility_stepButtons_haveDescriptions` | OK |
| UX-08 | Chuyển động | Prototype "Smart animate 200ms" | Hiệu ứng mượt | — | — | — | KIỂM TRA TAY: không đo được độ mượt bằng semantics |

## Chỗ app lệch Figma

| ID | Mong đợi (Figma) | Thực tế (app) | Vị trí source |
|---|---|---|---|
| | | | |

## Câu hỏi còn mở

- 
