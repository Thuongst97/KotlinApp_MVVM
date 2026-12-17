---
name: compose-ux-test-from-figma
description: Read a Figma design and the Jetpack Compose source of an Android app, build a UX/UI spec table (text, states, touch target sizes, font sizes, light/dark colors, layout across screen sizes, accessibility), then write Compose UI tests that check the app matches the design, and build and run them (including on Android Automotive with multiple users). Use when the user shares a figma.com link and asks to "write UI/UX tests", "check the screen matches Figma", "write Compose tests from the design", or wants a Compose screen verified against a spec.
---

# Write Compose tests that check UX/UI against Figma + source

This skill turns a **Figma design** into **runnable Compose UI tests**. Every requirement in the design gets an assertion, and every assertion names the Figma node it comes from.

Deliverables:
1. `docs/ux/<screen>-ux-spec.md`: a spec table linking each Figma node → Composable → assertion → test name.
2. Test files in `app/src/androidTest/java/<package>/ux/`.
3. Small source changes if needed (mostly adding `testTag`s), listed explicitly.
4. A report: commands run, results, and what was not verified.

Read the reference files when you reach the matching step:
- [`references/01-reading-figma.md`](references/01-reading-figma.md): getting data from Figma through the Figma MCP server, unit conversion.
- [`references/02-reading-source.md`](references/02-reading-source.md): finding Composables, state, testTags and strings in the source.
- [`references/03-writing-compose-tests.md`](references/03-writing-compose-tests.md): **how to write each kind of test in detail**, APIs, sample code, common mistakes.
- [`references/04-build-and-run.md`](references/04-build-and-run.md): building, running on a device or emulator, AAOS multi-user, reading results.
- [`templates/ux-spec-template.md`](templates/ux-spec-template.md): spec table template.
- [`templates/ClimateUxTest.kt`](templates/ClimateUxTest.kt): a sample test file that **compiles** against the ClimateDemo sample app (Compose BOM 2026.12.00). Copy its structure, not its numbers.
- [`scripts/run-ux-tests.sh`](scripts/run-ux-tests.sh): builds, and, when allowed, runs the tests on one specific device serial.

The examples use the ClimateDemo sample app (package `com.example.climate`, screen `ClimateContent`, tag object `ClimateTestTags`). Replace these names with the ones in the project you are working on.

---

## Mandatory rules

1. **Never guess the spec.** Every number (dp, sp, color, text) must come from Figma or from the user. If it is missing, mark it `UNCLEAR` in the spec and ask. Do not invent values.
2. **Tests encode the design, not the current code.** If the code differs from Figma, the test must **fail**. Report the mismatch to the user. **Do not** change numbers in the test to match the code.
3. **Change the source as little as possible.** Adding `Modifier.testTag(...)` and tag constants is fine. Ask before changing layout, colors or logic.
4. **Find nodes by `testTag`**, not by displayed text. Text is for **checking** (`assertTextEquals`), not for **finding**.
5. **Read text from `strings.xml`** with `context.getString(R.string.xxx)`. Do not hard-code it.
6. **Device safety:** ask the user before installing the app or running tests on a device. Always use `adb -s <serial>`. Never root, remount, reboot, force-stop or uninstall other apps, or change system settings. On AAOS install with `--user current`.
7. **With no device, still build** (`./gradlew assembleDebugAndroidTest`) and state clearly that the tests were **NOT run**.

---

## Workflow

### Step 0: Check inputs

You need:
- A **Figma link** to the frame/screen (`figma.com/design/<fileKey>/...?node-id=<a-b>`). Ask if it is missing. If the Figma MCP server is not available, ask the user for screenshots and a spec table (see "Without the Figma MCP server" in `references/01-reading-figma.md`).
- **Which screen** in the source it maps to (Composable name or file). If unclear, find it with step 2 and confirm with the user.
- **A build environment:** run `java -version`, check `ANDROID_HOME` or `local.properties`, and run `adb devices -l`. Report anything missing to the user. **Do not install anything yourself.**

### Step 1: Read Figma → list of requirements

Follow `references/01-reading-figma.md`. In short:
1. Extract `fileKey` and `nodeId` from the URL (replace `-` with `:` in node-id).
2. Call the Figma MCP `create_session` with the `fileKey` before any other file tool.
3. `get_metadata`: node tree, layer names, sizes, positions.
4. `get_variable_defs`: design tokens (colors, font sizes, spacing) for both Light/Dark modes.
5. `get_screenshot`: an image to compare against visually.
6. `get_design_context` when you need style details. You **must** load the `figma-design-to-code` skill (or `Figma:figma-design-to-code`) before calling this tool, as the Figma MCP server requires.
7. Find **all variants**: On/Off, Enabled/Disabled, Light/Dark, screen sizes. Each variant is usually a group of tests.

Write down a **list of testable requirements**, grouped:

| Group | Example requirement from Figma |
|---|---|
| Content | Title "Climate", label "Simulated data", format "22°C" |
| State | Off variant: +/− buttons disabled, text "Off" |
| Size | Power button height ≥ 76dp, step buttons 96×96dp |
| Typography | Temperature number 120sp, body text 24sp |
| Color / theme | Light/Dark background from token `surface/background` |
| Layout | Temperature column left of the fan column, 2:1 ratio, no overlap at 1024×600 |
| Interaction | Tapping "+" triggers the right action |
| Accessibility | Icon buttons have a TalkBack description |

### Step 2: Read the source → Composable map

Follow `references/02-reading-source.md`. You need to find:
- The **stateless** Composable, shaped like `XxxContent(state, onXxx...)`, to test with `createComposeRule()` and a prepared state. This is the main target of UX tests.
- The **stateful** Composable, shaped like `XxxScreen(vm)`, or the Activity, for end-to-end flow tests.
- An existing `object XxxTestTags` or `testTag("...")` calls.
- `res/values/strings.xml` for all text.
- The theme (`XxxTheme(darkTheme = ...)`) for light/dark tests.
- Test libraries in `app/build.gradle.kts`: `ui-test-junit4`, `ui-test-manifest` (debugImplementation), `androidx.test.ext:junit`, `androidx.test:runner`. Tell the user before adding any that are missing.

### Step 3: Write the spec

Use `templates/ux-spec-template.md`. Each row:

| ID | Figma node | Requirement | Composable / testTag | Assertion | Test |
|---|---|---|---|---|---|
| UX-03 | `Button/Power` (12:345) | Height ≥ 76dp | `HeaderRow` / `power_button` | `assertHeightIsAtLeast(76.dp)` | `size_touchTargets_meetSpec` |

Mark rows without a `testTag` as `NEEDS TAG`. Mark rows that cannot be tested automatically (motion, smoothness, feel) as `MANUAL CHECK` with the reason.

### Step 4: Add missing `testTag`s

- Add constants to the existing tag object (for example `ClimateTestTags`). If there is none, create one next to the Composable.
- Attach `Modifier.testTag(Tag.X)` to the **right element**. To measure a button, tag the Button, not the Text inside it. To read a font size, tag the Text.
- Put `testTag` **last** in the modifier chain, after `size`/`padding`, so the measured bounds are those of the sized element.
- Rebuild (`./gradlew assembleDebug`) and rerun the existing tests to make sure nothing broke.

### Step 5: Write the tests

Read `references/03-writing-compose-tests.md` carefully. File layout:

```
app/src/androidTest/java/<package>/ux/
├─ <Screen>UxTest.kt          # tests the Content Composable with prepared state (most tests)
└─ <Screen>UxFlowTest.kt      # (optional) real flow through Activity + ViewModel
```

In each file:
1. `private object FigmaSpec { ... }`: **every** number from Figma, each line with a comment naming the Figma node/token.
2. `@get:Rule val composeRule = createComposeRule()`, imported from `androidx.compose.ui.test.junit4.v2`. The non-`v2` version is deprecated as of Compose 1.13.
3. A `show(state, darkTheme, override)` helper that sets the content, optionally wrapped in `DeviceConfigurationOverride`.
4. One or a few tests per requirement group. Name tests `group_condition_result`, for example `size_touchTargets_meetSpec`.
5. Assertion messages must include the **actual value** so readers can see how far off it is.

Write in this order, from most robust to most fragile:
1. Text content and enabled/disabled state.
2. Callbacks on tap.
3. Touch target sizes (`assertHeightIsAtLeast`, `assertWidthIsAtLeast`).
4. Font sizes (through `GetTextLayoutResult`).
5. Relative layout (bounds, no overlap) on several screen sizes (`DeviceConfigurationOverride.ForcedSize`).
6. Large font scale (`DeviceConfigurationOverride.FontScale`).
7. Accessibility (`contentDescription`, `hasClickAction`).
8. Colors / light and dark (`captureToImage`). Use a threshold (luminance) or a tolerance. **Never** compare bit for bit.

### Step 6: Build

```bash
./gradlew assembleDebug assembleDebugAndroidTest
```

Fix every compile error. `Unresolved reference` usually means a missing extension import: see the import table in `references/03-writing-compose-tests.md`. Also run `./gradlew lintDebug` to make sure no lint errors were added.

### Step 7: Run the tests

Follow `references/04-build-and-run.md`.
- **Ask the user** first, and ask which serial to use if several devices are connected.
- On AAOS: check `getprop ro.build.version.sdk` and `pm list features | grep automotive`. Try `connectedDebugAndroidTest`. If it fails because of multiple users, install manually with `--user current` and run `am instrument --user current`.
- You can use `scripts/run-ux-tests.sh <serial>`.

### Step 8: Handle failing tests

Classify each failure **before fixing anything**:

| Kind | Sign | What to do |
|---|---|---|
| **Code differs from Figma** | Actual value differs from spec (e.g. height 64dp, spec 76dp) | **Keep the test failing.** Report to the user: Figma node, expected value, actual value, source file:line |
| **Test is wrong** | Wrong tag, wrong unit, measuring the wrong element, color threshold too strict | Fix the test and explain why in the report |
| **Spec is unclear** | Figma has two conflicting values, or a missing variant | Mark `UNCLEAR` and ask the user |
| **Environment** | Screen off/locked, wrong user, test APK not installed | Fix the environment following `references/04-build-and-run.md`, then rerun |

Do not use `@Ignore`, do not delete assertions, and do not loosen tolerances just to get green.

### Step 9: Report

Keep it short:
- Commands run and results (tests passed/failed, path to the HTML report).
- List of **places where the app differs from Figma**: spec ID, Figma node, expected/actual, file:line.
- Source changes (new tags).
- What was not verified: tests not run because no device was available, `MANUAL CHECK` and `UNCLEAR` rows.
