# 01. Figma inventory: UI, UX and flow

Goal: turn the design into a **complete** list of checkable items, and be able to prove it is complete. The number of items is the denominator of every coverage percentage, so an item you forget here makes the coverage look better than it is.

Write the result to `<spec-dir>/inventory.json` (start from [`../templates/inventory.template.json`](../templates/inventory.template.json)).

## 1. Parse the link

| URL shape | fileKey | nodeId |
|---|---|---|
| `figma.com/design/:fileKey/:fileName?node-id=12-345` | `:fileKey` | `12:345` (replace `-` with `:`) |
| `figma.com/design/:fileKey/branch/:branchKey/:fileName` | `:branchKey` | as above |
| `figma.com/make/:makeFileKey/...` | `:makeFileKey` | |
| `figma.com/board/...` | A FigJam board, not an app screen. Ask the user for the design link | |

A link without `node-id` points at the whole file. Use `get_metadata` to list the frames, then ask the user which frame is the screen to test.

## 2. Order of Figma MCP calls

1. **`create_session`** with the `fileKey` and a short task description. Pass the returned `sessionId` to every later call.
2. **`get_metadata`** without `nodeId`: the list of pages. Then once per frame in scope: the layer tree with IDs, types, names, positions and sizes. **Save the raw XML** of each frame to `<spec-dir>/figma/<frame>.xml`. The coverage script reads these files to find forgotten nodes.
3. **`get_interaction_context`**: every prototype connection ("tap this → go to that frame"). This is the source for flows. It covers the whole subtree of the node you give it.
   - Start with `mode: "overview"`, then use `mode: "detail"` for triggers, destinations and transitions.
   - The default `limit` is 100 and the maximum 1000. If the result may have been cut off, query frame by frame.
   - Save the output to `<spec-dir>/figma/interactions.json`, and put the number of connections in `figma.interaction_count`.
4. **`get_variable_defs`**: design tokens (colors, type, spacing), for each mode such as Light/Dark or brand.
5. **`get_screenshot`** per frame. Look at it. Layer names lie; the picture does not.
6. **`get_comments`** with `resolved: false`: open designer questions often change the requirement.
7. **`get_motion_context`** for layers marked `hasMotion="true"`: durations and easing.
8. **`get_design_context`**, only when you need style details. **Load the `figma-design-to-code` skill first**; the Figma MCP server requires it. Use its output as a reference and do not paste it into the app.

Record the file URL, the version or last-modified date, and the day you read it. A coverage number is only valid for one version of the design.

## 3. UI, UX and FLOW items

| Type | Question it answers | Examples |
|---|---|---|
| **UI** | Does it **look** like the design? | Text, size, font, color, gap, order, theme |
| **UX** | Can people **use** it in every situation? | Disabled and error states, touch targets, spacing, contrast, TalkBack, rotary focus, font scale, smallest display, limits, state kept after a day/night switch |
| **FLOW** | Does an action **lead** to the right place? | Every prototype connection, back, cancel, timeout, vehicle events |

An arrow from a button to a frame in Figma is a FLOW item. Most UX items are **not drawn** in Figma: get them from annotations, comments, the OEM HMI guide and [`07-automotive-checklist.md`](07-automotive-checklist.md), and record that source. When a state is missing from the design (for example "no signal from the vehicle"), add the item as `unclear` with the question for the designer.

Splitting rules:
- One item = one thing that can be right or wrong by itself. "Button is 96x96dp and says OK" is two items.
- The same rule on repeated components (four step buttons) may be one item that lists all four nodes.
- Give stable IDs (`UI-001`, `UX-001`, `FLOW-001`). Never reuse the ID of a deleted item.

### What each kind of node gives you

| In Figma | What to take | Becomes |
|---|---|---|
| Text layer | Content, text style (size, weight), color | `assertTextEquals`, font size via `GetTextLayoutResult` |
| Component instance "Button/..." | Width/height, variant (Enabled/Disabled) | `assertHeightIsAtLeast`, `assertIsEnabled`/`assertIsNotEnabled` |
| Auto-layout frame | Direction (horizontal/vertical), gap, padding, child order | Compare bounds: A left of B, distance ≥ gap |
| Variant set (On/Off, Light/Dark) | What differs per variant | At least one test per variant |
| Prototype interaction (On click → ...) | Trigger, source, destination | One FLOW item and one edge; a flow test through the real Activity |
| Color token `color/background` Light/Dark | Hex value per mode | Light/dark test with `captureToImage` and a threshold |
| Designer annotation/note | Requirements that are not drawn ("min 76dp", "readable at a glance") | Its own UX item, with the annotation as its source |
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
3. Font size: Figma `font-size` is in px. Convert to sp with the same ratio as dp. Write it in the inventory as `24.sp`.
4. Colors: take the hex value of the **token**, not the color of a single layer. Record both modes.
5. Write the **conversion and ratio** in `figma.unit_conversion` so reviewers can check it.

## 5. Tolerances

- Sizes: Figma often rounds. For **minimum requirements** (touch target 76dp) use `assertHeightIsAtLeast` with no tolerance. For **exact sizes** allow ±1dp.
- Colors: compare with a **luminance threshold**, or a color distance of about ≤ 3% per channel. Anti-aliasing, alpha and Material 3 tonal tints make pixel colors differ slightly from the token hex.
- Absolute positions (x=32, y=120): do **not** test them, because they depend on screen size and insets. Test **relations** instead: A above B, A left of B, no overlap, inside the screen.

## 6. Prove the inventory is complete

1. **Every visible node** in `figma/*.xml` must be listed in the `figma_nodes` of an item, or in `excluded_nodes` with a real reason (decorative, redline, covered through its parent). For a component instance, inspect the instance; its inner layers belong to the design system.
2. **Every prototype connection** must be an edge with `"origin": "figma"` that points at a FLOW item. Edges that Figma does not draw (system back, disabled button, vehicle event) get `"origin": "derived"`.
3. Run the check and fix every error:
   ```bash
   python3 <skill-dir>/scripts/ux_coverage.py check <spec-dir>
   ```

The script proves that no **drawn** node or connection was forgotten. It cannot prove that an item describes the node correctly, or that the design itself has all the states it needs. That is what the user's review of the plan is for.

Do not list large groups of nodes as excluded just to make the check pass.

## 7. Without the Figma MCP server

If you cannot call the Figma MCP server (not connected, no access to the file):
1. Tell the user and suggest connecting Figma, **or** ask them to send screenshots of each frame/variant and a spec table (from Figma's Inspect panel: sizes, text styles, color tokens).
2. Build the inventory from those as usual, and record the source as "screenshots/spec provided by the user on <date>".
3. Without the XML files the script reports that completeness is unproven. Leave that warning in the report.
4. Do not guess numbers from a screenshot without a reference measurement. Use method `unclear` and ask.
