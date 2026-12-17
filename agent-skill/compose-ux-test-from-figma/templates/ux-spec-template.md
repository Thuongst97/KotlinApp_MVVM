# UX spec: <Screen name>

- **Figma:** <frame link>, node `<nodeId>`, read on <YYYY-MM-DD>
- **Variants read:** <On / Off / Light / Dark / 1280×720 / 1024×600 ...>
- **Unit conversion:** <1 Figma px = 1 dp | dp = px / (dpi/160), dpi = ...>
- **Source:** `<file of the Content Composable>`, tag object `<XxxTestTags>`
- **Test file:** `app/src/androidTest/java/<package>/ux/<Screen>UxTest.kt`

## Row status

`OK` has a test · `NEEDS TAG` · `MANUAL CHECK` · `UNCLEAR` (ask the user) · `MISMATCH` (test fails because the app differs from Figma)

## Spec table

| ID | Group | Figma node / token | Requirement (Figma value) | Composable / testTag | Assertion | Test | Status |
|---|---|---|---|---|---|---|---|
| UX-01 | Content | `Text/Status` | On: status_on text · Off: status_off text | `HeaderRow` / `status_text` | `assertTextEquals(R.string.status_*)` | `content_matchesFigmaTexts_whenOn`, `state_offVariant_disablesAdjustButtons` | OK |
| UX-02 | State | Variant `Off` | +/− buttons disabled, power button enabled | `StepButton` / `temp_up`... | `assertIsNotEnabled()` | `state_offVariant_disablesAdjustButtons` | OK |
| UX-03 | Size | `Button/Power` | Height ≥ 76dp | `HeaderRow` / `power_button` | `assertHeightIsAtLeast(76.dp)` | `size_touchTargets_meetSpec` | OK |
| UX-04 | Typography | `Display/Temperature` | 120sp | `TemperaturePanel` / `temperature_value` | `fontSize() == 120.sp` | `typography_fontSizes_matchSpec` | OK |
| UX-05 | Color | `color/background` Dark = `#121212` | Dark background | `Surface` / root | `luminance < 0.2` | `theme_dark_backgroundIsDark` | OK |
| UX-06 | Layout | Frame 1024×600 | No overlap, temperature left of fan | several tags | bounds | `layout_smallestCarScreen_noOverlap` | OK |
| UX-07 | Accessibility | Annotation "icon buttons have labels" | +/− buttons have descriptions | `StepButton` | `ContentDescription` | `accessibility_stepButtons_haveDescriptions` | OK |
| UX-08 | Motion | Prototype "Smart animate 200ms" | Smooth transition | — | — | — | MANUAL CHECK: smoothness cannot be measured through semantics |

## Where the app differs from Figma

| ID | Expected (Figma) | Actual (app) | Source location |
|---|---|---|---|
| | | | |

## Open questions

- 
