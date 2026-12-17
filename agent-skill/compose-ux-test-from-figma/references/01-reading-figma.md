# 01. Reading Figma to get the spec

Goal: from a Figma link, extract a **list of measurable requirements**, each with a number and a node name.

## 1. Parse the link

| URL shape | fileKey | nodeId |
|---|---|---|
| `figma.com/design/:fileKey/:fileName?node-id=12-345` | `:fileKey` | `12:345` (replace `-` with `:`) |
| `figma.com/design/:fileKey/branch/:branchKey/:fileName` | `:branchKey` | as above |
| `figma.com/make/:makeFileKey/...` | `:makeFileKey` | |
| `figma.com/board/...` | A FigJam board, not an app screen. Ask the user for the design link | |

A link without `node-id` points at the whole file. Use `get_metadata` to list the frames, then ask the user which frame is the screen to test.

## 2. Order of Figma MCP calls

1. **`create_session`** with the `fileKey` and a short task description, e.g. "Read climate screen spec to write Compose UI tests". Keep the returned `sessionId` and pass it to later calls.
2. **`get_metadata`** with the frame's `nodeId`: the layer tree (name, type, size, x/y). This is the main source for **sizes** and **layout**.
3. **`get_variable_defs`**: design tokens (colors, font sizes, spacing, radius), often with **Light/Dark modes**. This is the main source for **colors** and **typography**.
4. **`get_screenshot`**: an image of the frame, and of each variant if there are any. Use it for the overall picture and to compare against after testing.
5. **`get_design_context`**: only when you need more style detail (padding, font weight, auto-layout). **Before calling it, load the `figma-design-to-code` skill** (or `Figma:figma-design-to-code` if the MCP server provides it). The Figma MCP server requires this. Here you only **read** the spec. The code it returns is a reference and must **not** be pasted into the app.

If you had to correct or fill in data Figma returned, call `send_feedback` once with a short description of the problem and how you worked around it.

## 3. Extracting requirements from each kind of node

| In Figma | What to take | Becomes |
|---|---|---|
| Text layer | Content, text style (size, weight), color | `assertTextEquals`, font size via `GetTextLayoutResult` |
| Component instance "Button/..." | Width/height, variant (Enabled/Disabled) | `assertHeightIsAtLeast`, `assertIsEnabled`/`assertIsNotEnabled` |
| Auto-layout frame | Direction (horizontal/vertical), gap, padding, child order | Compare bounds: A left of B, distance ≥ gap |
| Variant set (On/Off, Light/Dark) | What differs per variant | At least one test per variant |
| Prototype interaction (On click → ...) | Action on tap | Callback test, or flow test through the ViewModel |
| Color token `color/background` Light/Dark | Hex value per mode | Light/dark test with `captureToImage` and a threshold |
| Designer annotation/note | Requirements that are not drawn ("min 76dp", "readable at a glance") | Add to the spec as their own requirement |
| Several frames of the same screen at different sizes | Supported breakpoints/screen sizes | `DeviceConfigurationOverride.ForcedSize` per size |

## 4. Converting Figma units to Compose

Figma measures in **frame px**. Compose measures in **dp/sp**.

1. Look at the root frame size. If the frame is designed in **dp** (e.g. 1280×720 for a ~mdpi car display, or the designer states "1x = 1dp"), then **1 Figma px = 1 dp**.
2. If the frame uses the display's **physical px** (e.g. 1920×720 at density 1.5), then dp = px / (dpi / 160). Ask the user for the target display density, or read it from the device:
   ```bash
   adb -s <serial> shell wm density
   ```
   ```bash
   adb -s <serial> shell wm size
   ```
   (These two commands only **read**. Never run `wm density <n>` or `wm size <n>`: they change system settings.)
3. Font size: Figma `font-size` is in px. Convert to sp with the same ratio as dp. Write it in the spec as `24.sp`.
4. Colors: take the hex value of the **token**, not the color of a single layer. Record both modes.
5. Write the **conversion and ratio** at the top of the spec so reviewers can check it.

## 5. Tolerances

- Sizes: Figma often rounds. For **minimum requirements** (touch target 76dp) use `assertHeightIsAtLeast` with no tolerance. For **exact sizes** allow ±1dp.
- Colors: compare with a **luminance threshold**, or a color distance of about ≤ 3% per channel. Anti-aliasing, alpha and Material 3 tonal tints make pixel colors differ slightly from the token hex.
- Absolute positions (x=32, y=120): do **not** test them, because they depend on screen size and insets. Test **relations** instead: A above B, A left of B, no overlap, inside the screen.

## 6. Without the Figma MCP server

If you cannot call the Figma MCP server (not connected, no access to the file):
1. Tell the user and suggest connecting Figma, **or** ask them to send screenshots of each frame/variant and a spec table (from Figma's Inspect panel: sizes, text styles, color tokens).
2. Build the spec from those as usual, and record the source as "screenshots/spec provided by the user on <date>".
3. Do not guess numbers from a screenshot without a reference measurement. Mark them `UNCLEAR` and ask.
