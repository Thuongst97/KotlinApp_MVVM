# 05. Writing the Compose tests

Complete, working tests are in [`../examples/climate-demo/tests/`](../examples/climate-demo/tests/): `ClimateUiTest.kt`, `ClimateUxTest.kt`, `ClimateFlowTest.kt`, and the helpers in `UxTestSupport.kt`. Copy their structure, not their numbers. This file explains each technique. The snippets compile with Compose BOM 2026.12.00 (Compose UI 1.13.1).

## 0. Link every test to the inventory

Copy [`../templates/Covers.kt`](../templates/Covers.kt) into the test package and change its `package` line. Then:

```kotlin
    @Test
    @Covers("UX-008")
    fun neighbouringButtons_areFarEnoughApart() {
```

- List only IDs the test **really asserts**. Showing a screen does not cover it.
- Write the IDs as plain strings. The script reads the source text, so constants are not resolved.
- Prefer few IDs per test. A test stops at its first failure, so all of its items become `FAILING`.
- Tests that are `@Ignore`d, commented out or contain no assertion do not count.

---

## 1. How Compose tests work

- Alongside the UI tree, Compose builds a **semantics tree**: each node carries information such as text, testTag, enabled state, description, click action, and size.
- A test **finds a node** in the semantics tree (finder), **checks** its properties (assertion), and **acts** on it (action).
- Before every assertion/action, the test rule **waits for the UI to be idle** (recomposition and layout done). No `Thread.sleep` needed.
- Tests normally run on a **device/emulator** (the `androidTest` source set) as instrumentation tests. They can also run on the JVM with Robolectric: see [`06-build-and-run.md`](06-build-and-run.md).

```
finder                     →  assertion / action
onNodeWithTag("temp_up")   →  .assertIsNotEnabled()
                           →  .performClick()
```

---

## 2. Skeleton of a test file

```kotlin
package com.example.climate.ux

@RunWith(AndroidJUnit4::class)
class ClimateUxTest {

    /** Values read from Figma (frame "Climate / Landscape"). Replace with the real design values. */
    private object FigmaSpec {
        val MinTouchTarget = 76.dp          // node "Button/Power": min height 76
        val StepButtonSize = 96.dp          // node "Button/Step": 96 x 96
        val BodyFontSize = 24.sp            // text style "Body/Large"
        val TemperatureFontSize = 120.sp    // text style "Display/Temperature"
        val SmallestCarScreen = DpSize(1024.dp, 600.dp)
        const val LargeFontScale = 1.3f
    }

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun string(id: Int, vararg args: Any): String = context.getString(id, *args)
```

Key points:
- **`FigmaSpec`** holds every number from Figma, each line commented with the node/token name. When the design changes, only this block changes.
- **Do not** import size constants from the app's source (e.g. `MinTouchTarget` in `ClimateScreen.kt`). If you do, the test stays green when both the app and the test are wrong.
- **`createComposeRule()`** from `androidx.compose.ui.test.junit4.v2` opens an empty Activity and you call `setContent` yourself. Use it for UX tests with a prepared state.
- **`createAndroidComposeRule<MainActivity>()`** (also from `.v2`) opens the real Activity. Use it only for **flow** tests through the ViewModel, e.g. turn on, tap "+", see 23°C, or `activityRule.scenario.recreate()`.
- The `v2` rules use `StandardTestDispatcher`: coroutines are **queued** instead of run immediately. Assertions still wait for idle. But if you read a value with plain Kotlin code (not through an assertion) right after an action, call `composeRule.waitForIdle()` first.

### Content helper

```kotlin
    private fun show(
        state: ClimateState,
        darkTheme: Boolean = false,
        override: DeviceConfigurationOverride? = null,
    ) {
        composeRule.setContent {
            val content = @Composable {
                ClimateTheme(darkTheme = darkTheme) {
                    ClimateContent(
                        state = state,
                        onPowerClick = {},
                        onTempChange = {},
                        onFanChange = {},
                    )
                }
            }
            if (override == null) content() else DeviceConfigurationOverride(override) { content() }
        }
    }
```

- **Always wrap in the app's theme** (`ClimateTheme`). Without it, colors and text use Material defaults and color/typography tests are wrong.
- Call `setContent` only **once per test**. To change state mid-test, use `mutableStateOf` (section 6.3).

---

## 3. Finders: locating nodes

| API | When to use |
|---|---|
| `onNodeWithTag(tag)` | **Default.** Finds exactly one node with the tag |
| `onAllNodesWithTag(tag)` | Repeated items with the same tag → `.assertCountEquals(n)`, `[i]` |
| `onNodeWithText(text)` | Only if you cannot add a tag. Breaks when wording changes, and is ambiguous if two buttons both say "+" |
| `onNodeWithContentDescription(desc)` | Find an icon button by its TalkBack description |
| `onRoot()` | The whole screen, for `captureToImage()` and `printToLog()` |
| `onNode(matcher)` | Complex conditions: `hasTestTag("a") and isEnabled()` |
| `.onChildren()`, `.onChildAt(i)`, `.onParent()` | Walk the tree from a node you already found |

### Merged and unmerged trees

`Button`, clickable `Card` and similar **merge** their children's semantics into themselves. By default, tests search the **merged tree**:
- `onNodeWithTag(POWER_BUTTON)` finds the Button, and the label inside it becomes **the Button's text**: `assertTextEquals(...)` works on the Button.
- To find **the inner `Text` itself** (e.g. to read its font size), use the unmerged tree:
  ```kotlin
  composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON, useUnmergedTree = true)
      .onChildren()
      .onFirst()
  ```
  or give the `Text` its own tag and search with `useUnmergedTree = true`.

### Debugging when a node is not found

```kotlin
composeRule.onRoot().printToLog("UX")                          // merged tree
composeRule.onRoot(useUnmergedTree = true).printToLog("UX")    // full tree
```

Then read the log:

```bash
adb -s <serial> logcat -s UX
```

---

## 4. UX test types and how to write them

### 4.1 Text content

Figma: a text layer. To check the **wording**, type the Figma text in the test:

```kotlin
        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT).assertTextEquals("On")
```

If the expected value came from `strings.xml`, the test would only prove that the app shows its own string. For an app with several languages, force the language of the Figma frame with `DeviceConfigurationOverride.Locales(LocaleList("en"))`.

In tests that are about **something else** (state, flow), reading `strings.xml` is fine and survives wording changes:

```kotlin
    @Test
    fun content_matchesFigmaTexts_whenOn() {
        show(ClimateState(isOn = true, temperatureC = 22, fanLevel = 3))

        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT)
            .assertTextEquals(string(R.string.status_on))
        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE)
            .assertTextEquals(string(R.string.temperature_value, 22))
        composeRule.onNodeWithTag(ClimateTestTags.FAN_VALUE)
            .assertTextEquals(string(R.string.fan_value, 3))
        composeRule.onNodeWithTag(ClimateTestTags.SIMULATED_LABEL)
            .assertTextEquals(string(R.string.simulated_data))
            .assertIsDisplayed()
    }
```

- `assertTextEquals` compares the **whole** text. `assertTextContains("22")` checks only part of it.

### 4.2 State (On/Off, Enabled/Disabled variants)

```kotlin
    @Test
    fun state_offVariant_disablesAdjustButtons() {
        show(ClimateState(isOn = false))

        listOf(
            ClimateTestTags.TEMP_UP, ClimateTestTags.TEMP_DOWN,
            ClimateTestTags.FAN_UP, ClimateTestTags.FAN_DOWN,
        ).forEach { tag -> composeRule.onNodeWithTag(tag).assertIsNotEnabled() }

        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).assertIsEnabled()
        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT)
            .assertTextEquals(string(R.string.status_off))
    }
```

Other state assertions: `assertIsOn()` / `assertIsOff()` (Switch, Checkbox), `assertIsSelected()` (Tab, FilterChip), `assertIsFocused()`.

### 4.3 Interaction: a tap triggers the right action

Figma: a prototype interaction. Test: record the callbacks.

```kotlin
private val events = mutableListOf<String>()

composeRule.setContent {
    ClimateTheme {
        ClimateContent(
            state = ClimateState(isOn = true),
            onPowerClick = { events += "power" },
            onTempChange = { delta -> events += "temp$delta" },
            onFanChange = { delta -> events += "fan$delta" },
        )
    }
}
composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()
composeRule.waitForIdle()
assertEquals(listOf("temp1"), events)
```

Tapping a disabled button must **not** fire the callback. That deserves a test too.

Other actions: `performTouchInput { swipeLeft() }`, `performScrollTo()`, `performTextInput("...")`, `performSemanticsAction(SemanticsActions.OnLongClick)`.

### 4.4 Touch target size

Figma: component width/height, plus any project requirement. Platform minimums are in [`07-automotive-checklist.md`](07-automotive-checklist.md).

```kotlin
    @Test
    fun size_touchTargets_meetSpec() {
        show(ClimateState(isOn = true))

        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON)
            .assertHeightIsAtLeast(FigmaSpec.MinTouchTarget)
            .assertWidthIsAtLeast(FigmaSpec.MinTouchTarget)
```

| API | Use when |
|---|---|
| `assertHeightIsAtLeast(x)`, `assertWidthIsAtLeast(x)` | A **minimum** requirement (touch target) |
| `assertHeightIsEqualTo(x)`, `assertWidthIsEqualTo(x)` | A **fixed** size in Figma. Has a small built-in tolerance (about 0.5dp) |
| `getUnclippedBoundsInRoot()` → `DpRect` | Compute it yourself: `right - left`, compare with your own tolerance |
| `assertTouchHeightIsEqualTo`, `assertTouchWidthIsEqualTo` | The **touch** area (can be larger than what is drawn, because of `minimumInteractiveComponentSize`) |

Tag the **Button**, not its child `Text`, to measure the touch target.

### 4.5 Typography: font size

Font size is not exposed as a semantics property. Read it through the `GetTextLayoutResult` action: Compose returns the Text's layout result, including the actual `TextStyle`.

```kotlin
    /** The real font size after Compose has measured the text, read through the GetTextLayoutResult semantics action. */
    private fun SemanticsNodeInteraction.fontSize(): TextUnit {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first().layoutInput.style.fontSize
    }
```

```kotlin
        assertEquals(
            FigmaSpec.TemperatureFontSize,
            composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).fontSize(),
        )
```

- The node must be **the Text itself** (tag on the `Text`), or found in the unmerged tree.
- You can also read `style.fontWeight`, `style.color`, `style.lineHeight`, and `results.first().lineCount`. For example, check text does not wrap: `lineCount == 1`.
- `fontSize` comes back in **sp** (before font scale is applied), so compare it directly with the Figma `24.sp`.
- To check text is **not cut off**, use `isCutOff()` from `UxTestSupport.kt`. Do **not** use `hasVisualOverflow`: read through semantics it was `true` for text that is fully visible but narrower than its parent.
  ```kotlin
  fun TextLayoutResult.isCutOff(): Boolean =
      lineCount > 1 || didOverflowHeight || isLineEllipsized(0) ||
          multiParagraph.intrinsics.maxIntrinsicWidth > size.width + 1
  ```

### 4.6 Colors and light/dark theme

Figma: color tokens, Light/Dark modes. Test: capture the node and read pixels.

```kotlin
    /** Color of one pixel; the position is a fraction so it does not depend on the screen size. */
    private fun SemanticsNodeInteraction.pixelAt(xFraction: Float, yFraction: Float): Color {
        val pixels = captureToImage().toPixelMap()
        val x = ((pixels.width - 1) * xFraction).toInt()
        val y = ((pixels.height - 1) * yFraction).toInt()
        return pixels[x, y]
    }
```

```kotlin
    @Test
    fun theme_dark_backgroundIsDark() {
        show(ClimateState(isOn = true), darkTheme = true)

        val background = composeRule.onRoot().pixelAt(xFraction = 0.01f, yFraction = 0.99f)
        assertTrue("Background must be dark, luminance = ${background.luminance()}", background.luminance() < 0.2f)
    }
```

Rules:
- Pick a pixel that is **definitely background** (a corner, the padding area), not one covered by text.
- Compare with a **threshold** (`luminance() < 0.2f`) or a per-channel tolerance, never `==` against a hex value. To compare with a Figma token:
  ```kotlin
  fun Color.closeTo(other: Color, tol: Float = 0.03f) =
      abs(red - other.red) < tol && abs(green - other.green) < tol && abs(blue - other.blue) < tol
  ```
- Exercise the "system switched to dark" path with `DeviceConfigurationOverride.DarkMode(true)`. It is closer to reality than passing `darkTheme = true`, because it goes through `isSystemInDarkTheme()`.
- Text/background contrast: take both colors from pixels (`textColor()` in `UxTestSupport.kt`), because `layoutInput.style.color` is `Unspecified` when the text inherits its color. Then compute the WCAG contrast ratio `(L1 + 0.05) / (L2 + 0.05)` with `Color.luminance()`. Normal text needs ≥ 4.5, large text ≥ 3.
- `captureToImage()` needs API 26+ and the **screen turned on**.

### 4.7 Layout and multiple screen sizes

Figma: auto-layout, order, frames per size. Test: **relations** between bounds, at a forced screen size.

```kotlin
    @Test
    fun layout_smallestCarScreen_noOverlap() {
        show(
            ClimateState(isOn = true, temperatureC = 28, fanLevel = 5),
            override = DeviceConfigurationOverride.ForcedSize(FigmaSpec.SmallestCarScreen),
        )
```

```kotlin
        val bounds = tags.associateWith { composeRule.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        // Temperature row: [−] 28°C [+] must not overlap
        assertFalse(bounds.getValue(ClimateTestTags.TEMP_DOWN).overlaps(bounds.getValue(ClimateTestTags.TEMPERATURE_VALUE)))
```

- `DeviceConfigurationOverride.ForcedSize(DpSize(w, h))` forces the drawing area to the Figma screen size. If the device is smaller, Compose lowers the density to fit.
- Use the "longest" state: the largest number (28°C), the longest text. That is when overflow is most likely.
- Check: `assertIsDisplayed()`, no overlap, A left of/above B, distance ≥ the Figma gap (`b.left - a.right >= 32.dp`).
- **Do not** test absolute coordinates.
- Combine overrides with `then`:
  ```kotlin
  DeviceConfigurationOverride.FontScale(1.3f) then
      DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 720.dp))
  ```
- Other built-in overrides: `DeviceConfigurationOverride.LayoutDirection(LayoutDirection.Rtl)`, `.Locales(LocaleList("ar"))`, `.FontWeightAdjustment(...)`, `.RoundScreen(...)`.

### 4.8 Large system font scale

```kotlin
    @Test
    fun layout_largeFontScale_stillDisplayed() {
        show(
            ClimateState(isOn = true),
            override = DeviceConfigurationOverride.FontScale(FigmaSpec.LargeFontScale) then
                DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 720.dp)),
        )

        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).assertIsDisplayed()
```

Add `isCutOff()` (section 4.5): `assertIsDisplayed()` alone passes even when the text is cut in half.

### 4.9 Accessibility

```kotlin
        mapOf(
            ClimateTestTags.TEMP_UP to R.string.temp_up_description,
            ClimateTestTags.TEMP_DOWN to R.string.temp_down_description,
            ClimateTestTags.FAN_UP to R.string.fan_up_description,
            ClimateTestTags.FAN_DOWN to R.string.fan_down_description,
        ).forEach { (tag, descriptionId) ->
            composeRule.onNodeWithTag(tag)
                .assertHasClickAction()
                .assert(hasContentDescriptionExactly(string(descriptionId)))
        }
```

```kotlin
    private fun hasContentDescriptionExactly(text: String) = SemanticsMatcher(
        "ContentDescription == '$text'",
    ) { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true
    }
```

- Buttons that show only an icon or symbol ("+", "−") **must** have a `contentDescription`.
- `assertHasClickAction()` confirms TalkBack sees the element as clickable.
- You can write a `SemanticsMatcher` for any condition and check it with `.assert(matcher)`.
- The library already has `hasContentDescription(text)`. The sample above only shows how to write your own matcher.

### 4.10 Rotary and keyboard focus

Buttons take focus only outside touch mode, so switch the input mode first (inside `setContent`, read `LocalInputModeManager.current`):

```kotlin
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }

        (STEP_BUTTONS + ClimateTestTags.POWER_BUTTON).forEach { tag ->
            composeRule.onNodeWithTag(tag).requestFocus().assertIsFocused()
        }
```

This proves each button **can** take focus. It does not prove the traversal order or that the highlight is visible: keep those as `manual` items, checked with a real rotary controller or the emulator panel.

### 4.11 Flow and Activity recreation

One test per journey, with every edge it walks in `@Covers`. Assert after **each** step, not only at the end. Hide the finders behind small functions (`tap`, `assertOn`) so the test reads like its scenario.

Use this when Figma describes a flow ("tap On → tap + → shows 23°C"), or when state must survive a light/dark switch:

```kotlin
@get:Rule
val composeRule = createAndroidComposeRule<MainActivity>()

composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).performClick()
composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()
composeRule.activityRule.scenario.recreate()
composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE)
    .assertTextEquals(composeRule.activity.getString(R.string.temperature_value, 23))
```

- With several screens, assert something unique to the destination, **and** that the previous screen is gone.
- System back: `composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }`.
- Flows that depend on the vehicle (signal lost, value changed from the rear seat) need a fake data source. Drive the fake from the test; never depend on a real vehicle signal in an automated test.

---

## 5. Import table (which line `Unresolved reference` is usually missing)

Many APIs are **extension functions**: the IDE may not suggest them when the import is missing.

| Using | Import |
|---|---|
| `createComposeRule`, `createAndroidComposeRule` | `androidx.compose.ui.test.junit4.v2.createComposeRule` / `...v2.createAndroidComposeRule` |
| `onNodeWithTag`, `onRoot`, `onAllNodesWithTag` | `androidx.compose.ui.test.onNodeWithTag`, `...onRoot`, ... |
| `assertTextEquals`, `assertIsDisplayed`, `assertIsEnabled`, `assertIsNotEnabled`, `assertHasClickAction`, `assertHeightIsAtLeast`, `assertWidthIsAtLeast`, `assert` | `androidx.compose.ui.test.<name>` |
| `performClick` | `androidx.compose.ui.test.performClick` |
| `getUnclippedBoundsInRoot` | `androidx.compose.ui.test.getUnclippedBoundsInRoot` |
| `captureToImage` | `androidx.compose.ui.test.captureToImage` |
| `toPixelMap` | `androidx.compose.ui.graphics.toPixelMap` |
| `luminance` | `androidx.compose.ui.graphics.luminance` |
| `DeviceConfigurationOverride` + `ForcedSize`, `FontScale`, `DarkMode`, `then` | `androidx.compose.ui.test.DeviceConfigurationOverride`, `androidx.compose.ui.test.ForcedSize`, `...FontScale`, `...DarkMode`, `...then` |
| `SemanticsMatcher`, `SemanticsNodeInteraction` | `androidx.compose.ui.test.SemanticsMatcher`, `...SemanticsNodeInteraction` |
| `SemanticsActions`, `SemanticsProperties`, `getOrNull` | `androidx.compose.ui.semantics.SemanticsActions`, `...SemanticsProperties`, `...getOrNull` |
| `TextLayoutResult` | `androidx.compose.ui.text.TextLayoutResult` |
| `DpRect`, `DpSize`, `dp`, `sp`, `TextUnit` | `androidx.compose.ui.unit.<name>` |

---

## 6. Advanced patterns

### 6.1 Several Figma variants

`setContent` can be called **only once per test**. For variants (On/Off, Light/Dark, screen sizes):
- **Prefer** one test per variant (`state_onVariant_...`, `state_offVariant_...`). When one fails, the test name says which variant is wrong.
- When only the state changes and everything else must stay the same, use `mutableStateOf` within one test (section 6.3).

### 6.2 Checking spacing from Figma

```kotlin
val minus = composeRule.onNodeWithTag(ClimateTestTags.TEMP_DOWN).getUnclippedBoundsInRoot()
val value = composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).getUnclippedBoundsInRoot()
val gap = value.left - minus.right
assertTrue("Gap = $gap, Figma = 32dp", gap >= 31.dp)
```

### 6.3 Changing state within one test

```kotlin
var state by mutableStateOf(ClimateState(isOn = false))
composeRule.setContent { ClimateTheme { ClimateContent(state, {}, {}, {}) } }
composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).assertIsNotEnabled()

state = ClimateState(isOn = true)
composeRule.waitForIdle()
composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).assertIsEnabled()
```

### 6.4 Animation

If the screen animates, control the clock:

```kotlin
composeRule.mainClock.autoAdvance = false
composeRule.onNodeWithTag(TAG).performClick()
composeRule.mainClock.advanceTimeBy(300)    // animation duration from Figma (ms)
composeRule.onNodeWithTag(TAG).assertIsDisplayed()
```

---

## 7. Common mistakes when writing tests

| Symptom | Cause | Fix |
|---|---|---|
| `Expected at most 1 node but found 2 nodes that satisfy ...` | Two nodes share the text/tag (two "+" buttons) | Find by a unique tag, not by text |
| Node not found (or "is not displayed") when the tag is inside a Button | The child's tag was merged into the Button | `useUnmergedTree = true` |
| Font size comes back as `TextUnit.Unspecified` | Reading the wrong node (Button instead of Text), or the text takes its size from the theme without setting `fontSize` | Tag the Text. Compare against `MaterialTheme.typography` if Figma uses a theme text style |
| Flaky color tests | Comparing `==` with a hex value, or sampling a pixel on text/borders | Use thresholds, sample the background area |
| `captureToImage` fails or returns a black image | Screen off/locked, or API < 26 | Turn on and unlock the screen |
| Test passes even though the app is wrong | The test imports the app's constants, or uses a loose tolerance | Take numbers from `FigmaSpec` |
| Fails only in the car, not on a phone emulator | Different insets, density, screen size | `ForcedSize` to the Figma size. Check `wm density` (read only) |
| `IllegalStateException: ... has already set content` | Two `setContent` calls in one test | Use `mutableStateOf` (6.3) or split the test |
| Value read right after `performClick` is stale | The v2 rule queues coroutines | `composeRule.waitForIdle()` before reading with plain code |
