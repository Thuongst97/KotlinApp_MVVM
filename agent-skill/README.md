# agent-skill

Các skill cho AI agent (Claude Code và các agent đọc được định dạng `SKILL.md`) dùng trong project này.

| Skill | Làm gì |
|---|---|
| [`compose-ux-test-from-figma`](compose-ux-test-from-figma/SKILL.md) | Đọc thiết kế Figma và source Compose, lập bảng spec UX/UI, viết Compose UI test kiểm tra app khớp thiết kế, build và chạy test (kể cả trên AAOS nhiều user) |

## Cấu trúc một skill

```
compose-ux-test-from-figma/
├─ SKILL.md                      # điểm vào: khi nào dùng, quy tắc, quy trình 9 bước
├─ references/
│  ├─ 01-doc-figma.md            # lấy spec từ Figma MCP, đổi px → dp/sp, dung sai
│  ├─ 02-doc-source.md           # tìm Composable, state, testTag, strings, thư viện test
│  ├─ 03-viet-compose-test.md    # chi tiết từng loại test, API, bảng import, lỗi hay gặp
│  └─ 04-build-va-chay.md        # build, chạy qua Gradle hoặc am instrument --user current
├─ templates/
│  ├─ ux-spec-template.md        # mẫu bảng spec Figma → test
│  └─ ClimateUxTest.kt           # test mẫu đã build thành công với ClimateDemo
└─ scripts/
   └─ run-ux-tests.sh            # build; có serial thì cài --user current và chạy
```

## Cài skill cho Claude Code

Claude Code đọc skill của project ở `.claude/skills/<tên>/SKILL.md`. Chọn **một** cách:

Liên kết (sửa ở `agent-skill/` là có hiệu lực ngay):

```bash
mkdir -p .claude/skills && ln -s ../../agent-skill/compose-ux-test-from-figma .claude/skills/compose-ux-test-from-figma
```

Hoặc chép:

```bash
mkdir -p .claude/skills && cp -r agent-skill/compose-ux-test-from-figma .claude/skills/
```

Dùng cho mọi project trên máy (skill cá nhân):

```bash
mkdir -p ~/.claude/skills && cp -r agent-skill/compose-ux-test-from-figma ~/.claude/skills/
```

Sau đó mở phiên Claude Code mới trong project, rồi yêu cầu, ví dụ:

> Đọc Figma https://www.figma.com/design/XXXX/Climate?node-id=12-345 và viết compose test kiểm tra UX/UI màn hình điều hòa.

hoặc gọi thẳng `/compose-ux-test-from-figma`.

## Yêu cầu

- **Figma MCP** đã kết nối và có quyền xem file thiết kế. Không có thì skill sẽ xin ảnh chụp và bảng spec.
- JDK 17+, Android SDK (xem `README.md` ở thư mục gốc).
- Thiết bị hoặc emulator để **chạy** UI test. Không có thì skill chỉ build và báo rõ test chưa chạy.

## Đã kiểm chứng gì

- `templates/ClimateUxTest.kt` (10 test) và các đoạn API trong `references/03-viet-compose-test.md` **biên dịch thành công** với ClimateDemo: AGP 9.5.3, Kotlin 2.4.21, Compose BOM 2026.12.00 (Compose UI 1.13.1).
- `scripts/run-ux-tests.sh` đã chạy thử ở chế độ chỉ build, và với serial không tồn tại (dừng đúng chỗ).
- **Chưa** chạy các test trên thiết bị thật hay emulator. Các ngưỡng (luminance, vị trí điểm ảnh) cần xác nhận lần đầu chạy trên AAOS.
