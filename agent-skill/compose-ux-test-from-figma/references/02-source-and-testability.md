# 02. Source map and testability

Goal: for each inventory item, know **which Composable** draws it, **which tag** finds it, and **how to set it up** in a test.

## 1. Find the screen

```bash
grep -rn "@Composable" app/src/main/java | grep -i "fun .*\(Screen\|Content\)"
```

```bash
grep -rn "setContent" app/src/main/java
```

Common pattern (and the one used by the ClimateDemo sample):

| Composable | Traits | Use in tests |
|---|---|---|
| `XxxScreen(vm: XxxViewModel)` | Collects state with `collectAsStateWithLifecycle()`, wires callbacks to the ViewModel | **Flow** tests through the Activity (`createAndroidComposeRule<MainActivity>()`) |
| `XxxContent(state, onA, onB, modifier)` | Only draws, does not know the ViewModel | **Main UX tests**: `createComposeRule()` + `setContent { XxxContent(preparedState, ...) }` |
| `@Preview` | The sample states the designer cares about | Hints at **which variants to test** |

If the screen has **no** separate Content (e.g. the Composable calls the ViewModel internally), tell the user. UX tests can still go through the Activity, but arbitrary states are hard to set up. Suggest extracting `XxxContent` (state hoisting) and ask before changing it.

## 2. Read the Content parameters

ClimateDemo example (`app/src/main/java/com/example/climate/ui/climate/ClimateScreen.kt`):

```kotlin
@Composable
fun ClimateContent(
    state: ClimateState,
    onPowerClick: () -> Unit,
    onTempChange: (Int) -> Unit,
    onFanChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
```

From this you learn:
- The state is `ClimateState`. Open `data/ClimateState.kt` for its fields and defaults. Each field is a dimension of variants to test.
- Three callbacks for interaction tests: record calls into a `mutableListOf<String>()`.

## 3. Find existing testTags

```bash
grep -rn "testTag" app/src/main/java
```

```bash
grep -rn "object .*TestTags" app/src/main/java
```

ClimateDemo has:

```kotlin
object ClimateTestTags {
    const val POWER_BUTTON = "power_button"
    const val STATUS_TEXT = "status_text"
    const val SIMULATED_LABEL = "simulated_label"
    const val TEMPERATURE_VALUE = "temperature_value"
    const val TEMP_UP = "temp_up"
    const val TEMP_DOWN = "temp_down"
    const val FAN_VALUE = "fan_value"
    const val FAN_UP = "fan_up"
    const val FAN_DOWN = "fan_down"
}
```

Note which elements **already have a tag** and which **need one**.

Note **where** each tag is attached:
- `power_button` is on the `Button`, so the touch target can be measured.
- `temperature_value` is on the `Text`, so the text and font size can be read.
- A tag on a `Button` does **not** let you read the font size of its inner `Text`. You need a separate tag on the `Text`, or `onChildren()` (see file 05).

### No testTag? You can still write the test

Use the first option that identifies **exactly one** node:

| Order | Finder | Notes |
|---|---|---|
| 1 | `onNodeWithTag("temp_up")` | Most stable |
| 2 | `onNodeWithContentDescription("Increase temperature")` | Good for icon buttons. Also proves TalkBack has something to say |
| 3 | `onNodeWithText("Climate")` | Breaks when the wording or language changes |
| 4 | `onNode(hasText("+") and hasAnyAncestor(hasTestTag("fan_panel")))` | When the text appears twice |
| 5 | `onAllNodesWithText("+")[1]` | Last resort: breaks when the layout order changes |

`composeRule.onRoot(useUnmergedTree = true).printToLog("UX")` shows what can be found. Suggest a tag when only options 4 and 5 work. Adding `testTag`s changes the app source, so list every one you add. If the user does not allow source changes, use the table and say which tests are fragile.

## 4. Displayed text

```bash
cat app/src/main/res/values/strings.xml
```

Match each Figma text with an `R.string.xxx`. If Figma has text that `strings.xml` lacks, or the wording differs (accents, casing), that is a **design mismatch**: keep the Figma wording in the inventory and the test will catch it.

For strings with arguments (`%1$d°C`), tests that are **not** about wording may use `context.getString(R.string.temperature_value, 22)`.

## 5. Theme, colors, sizes

```bash
grep -rn "colorScheme\|darkColorScheme\|lightColorScheme\|isSystemInDarkTheme" app/src/main/java
```

```bash
grep -rn "\.dp\b\|\.sp\b" app/src/main/java
```

- If the theme has a `darkTheme: Boolean = isSystemInDarkTheme()` parameter, tests can pass `darkTheme = true/false` directly, **or** use `DeviceConfigurationOverride.DarkMode(true)` to exercise the "system switched to dark" path.
- Size constants in the source (e.g. `MinTouchTarget = 76.dp`) are for **reference only**. Tests must take numbers from **Figma** (step 1), never import the app's constants. If they do, the tests stay green even when the app is wrong.

## 6. Test libraries

Open `app/build.gradle.kts` and `gradle/libs.versions.toml`. You need:

```kotlin
androidTestImplementation(platform(libs.androidx.compose.bom))
androidTestImplementation(libs.androidx.compose.ui.test.junit4)
androidTestImplementation(libs.androidx.test.ext.junit)
androidTestImplementation(libs.androidx.test.runner)
debugImplementation(libs.androidx.compose.ui.test.manifest)
```

and `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"` in `defaultConfig`.

- `ui-test-manifest` provides the empty Activity used by `createComposeRule()`. Without it tests fail at runtime ("No activities found" / cannot resolve `ComponentActivity`).
- `DeviceConfigurationOverride` and `captureToImage` ship in `ui-test` (pulled in by `ui-test-junit4`). No extra library needed.
- Screenshot testing libraries (Roborazzi, Paparazzi, Compose Preview Screenshot Testing) are **not** assumed. Only use them if the project already has them, or the user agrees to add one.

## 7. Output of this step

A map used while writing the tests:

| Figma element | Composable | testTag | Exists? | Set up with |
|---|---|---|---|---|
| Button/Power | `HeaderRow` → `Button` | `power_button` | ✔ | `ClimateContent` |
| Text/Temperature | `TemperaturePanel` → `Text` | `temperature_value` | ✔ | `ClimateContent` |
| Text/Title | `HeaderRow` → `Text` | — | ✘ find by text, or add `TITLE` | `ClimateContent` |

Then update the `method` of each item in `inventory.json`: can a Compose test really check it (`auto`), or does it need a reference image (`screenshot`), a person or a vehicle (`manual`), a source change that was not approved (`blocked`), or an answer (`unclear`)? See [`04-coverage.md`](04-coverage.md).

Also compare the two directions:
- **In Figma, not in the app:** a missing feature. Keep the item; its test will fail.
- **In the app, not in Figma:** a screen, dialog, error or button nobody designed. Report it to the user and add an `unclear` item.
