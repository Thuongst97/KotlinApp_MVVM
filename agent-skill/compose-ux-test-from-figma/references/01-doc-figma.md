# 01. Đọc Figma để lấy spec

Mục tiêu: từ một link Figma, rút ra **danh sách yêu cầu đo được**, mỗi yêu cầu có con số và tên node.

## 1. Tách link

| Dạng URL | fileKey | nodeId |
|---|---|---|
| `figma.com/design/:fileKey/:fileName?node-id=12-345` | `:fileKey` | `12:345` (đổi `-` thành `:`) |
| `figma.com/design/:fileKey/branch/:branchKey/:fileName` | `:branchKey` | như trên |
| `figma.com/make/:makeFileKey/...` | `:makeFileKey` | |
| `figma.com/board/...` | FigJam, không phải màn hình app. Hỏi lại người dùng link thiết kế | |

Link không có `node-id` thì nghĩa là cả file. Hãy dùng `get_metadata` để liệt kê các frame, rồi hỏi người dùng frame nào là màn hình cần test.

## 2. Thứ tự gọi Figma MCP

1. **`create_session`** với `fileKey` và mô tả ngắn công việc, ví dụ "Read climate screen spec to write Compose UI tests". Giữ `sessionId` trả về và truyền vào các lần gọi sau.
2. **`get_metadata`** với `nodeId` của frame: lấy cây layer (tên, loại, kích thước, vị trí x/y). Đây là nguồn chính cho **kích thước** và **bố cục**.
3. **`get_variable_defs`**: lấy design token (màu, cỡ chữ, spacing, radius), thường có **mode Light/Dark**. Đây là nguồn chính cho **màu** và **typography**.
4. **`get_screenshot`**: ảnh của frame, và của từng biến thể nếu có. Dùng để nhìn tổng thể và đối chiếu sau khi test xong.
5. **`get_design_context`**: chỉ khi cần thêm chi tiết style (padding, font weight, auto-layout). **Trước khi gọi, nạp skill `figma-design-to-code`** (hoặc `Figma:figma-design-to-code` nếu skill do MCP server cung cấp). Đây là yêu cầu bắt buộc của Figma MCP server. Ở đây ta chỉ **đọc** để lấy spec. Code nó trả về là tham khảo, **không** dán vào app.

Nếu phải sửa hay bù lại dữ liệu Figma trả về, gọi `send_feedback` một lần, mô tả ngắn vấn đề và cách đã xử lý.

## 3. Rút yêu cầu từ từng loại node

| Thứ trong Figma | Lấy gì | Thành assertion |
|---|---|---|
| Text layer | Nội dung, text style (cỡ, weight), màu | `assertTextEquals`, cỡ chữ qua `GetTextLayoutResult` |
| Component instance "Button/..." | Width/height, variant (Enabled/Disabled) | `assertHeightIsAtLeast`, `assertIsEnabled`/`assertIsNotEnabled` |
| Auto-layout frame | Hướng (ngang/dọc), gap, padding, thứ tự con | So sánh bounds: A bên trái B, khoảng cách ≥ gap |
| Variant set (On/Off, Light/Dark) | Mỗi variant khác gì | Mỗi variant ít nhất một test |
| Prototype interaction (On click → ...) | Hành động khi bấm | Test callback hoặc test luồng qua ViewModel |
| Token màu `color/background` Light/Dark | Giá trị hex mỗi mode | Test sáng/tối bằng `captureToImage` có ngưỡng |
| Annotation/ghi chú của designer | Yêu cầu không vẽ được ("tối thiểu 76dp", "đọc được khi liếc") | Đưa vào spec như yêu cầu riêng |
| Nhiều frame cùng màn hình, khác cỡ | Breakpoint/cỡ màn hình hỗ trợ | `DeviceConfigurationOverride.ForcedSize` cho từng cỡ |

## 4. Đổi đơn vị Figma → Compose

Figma đo bằng **px của frame**. Compose đo bằng **dp/sp**.

1. Xem kích thước frame gốc. Nếu frame thiết kế theo **dp** (ví dụ 1280×720 cho màn hình xe density ~mdpi, hoặc designer ghi rõ "1x = 1dp") thì **1 px Figma = 1 dp**.
2. Nếu frame theo **px vật lý** của màn hình (ví dụ 1920×720 với density 1.5), thì dp = px / (dpi / 160). Hỏi người dùng density của màn hình xe đích, hoặc đọc trên thiết bị:
   ```bash
   adb -s <serial> shell wm density
   ```
   ```bash
   adb -s <serial> shell wm size
   ```
   (Hai lệnh này chỉ **đọc**. Không chạy `wm density <số>` hay `wm size <số>` vì sẽ đổi cài đặt hệ thống.)
3. Cỡ chữ: Figma `font-size` theo px. Đổi sang sp bằng cùng tỉ lệ như dp. Ghi vào spec dạng `24.sp`.
4. Màu: lấy hex của **token**, không lấy màu của một layer lẻ. Ghi cả hai mode.
5. Ghi **đơn vị đã đổi và tỉ lệ** vào đầu `ux-spec.md`, để người review kiểm tra được.

## 5. Dung sai

- Kích thước: Figma thường làm tròn. Với **yêu cầu tối thiểu** (vùng bấm 76dp) thì dùng `assertHeightIsAtLeast`, không dung sai. Với **kích thước đúng bằng** thì cho ±1dp.
- Màu: so bằng **ngưỡng luminance** hoặc khoảng cách màu ≤ ~3% mỗi kênh. Lý do: khử răng cưa, alpha, và tint của Material 3 làm màu điểm ảnh khác hex token một chút.
- Vị trí tuyệt đối (x=32, y=120): **không** test, vì phụ thuộc cỡ màn hình và insets. Test **quan hệ** (A trên B, A trái B, không chồng lấn, nằm trong màn hình).

## 6. Không có Figma MCP

Nếu không gọi được Figma MCP (chưa kết nối, không có quyền file):
1. Báo người dùng và đề nghị họ kết nối Figma, **hoặc** gửi: ảnh chụp từng frame/biến thể, bảng spec (Inspect panel của Figma: kích thước, text style, token màu).
2. Từ tài liệu đó lập `ux-spec.md` như bình thường, ghi nguồn là "ảnh/bảng spec do người dùng cung cấp ngày ...".
3. Không đoán số từ ảnh chụp nếu không có thước đo. Ghi `CHƯA RÕ` và hỏi.
