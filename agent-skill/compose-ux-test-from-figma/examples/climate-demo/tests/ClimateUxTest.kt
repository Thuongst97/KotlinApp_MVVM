package com.example.climate.ux

import androidx.compose.runtime.Composable
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.then
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.climate.data.ClimateState
import com.example.climate.ui.climate.ClimateContent
import com.example.climate.ui.climate.ClimateTestTags
import com.example.climate.ui.climate.ClimateTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UX level: is every state usable? Affordance, reach, legibility, accessibility, worst-case content. */
@RunWith(AndroidJUnit4::class)
class ClimateUxTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        state: ClimateState,
        override: DeviceConfigurationOverride = DeviceConfigurationOverride.ForcedSize(FigmaSpec.DesignSize),
        darkTheme: Boolean = false,
        extra: @Composable () -> Unit = {},
    ) = composeRule.setContent {
        DeviceConfigurationOverride(override) {
            ClimateTheme(darkTheme = darkTheme) {
                extra()
                ClimateContent(state, {}, {}, {})
            }
        }
    }

    @Test
    @Covers("UX-001")
    fun whenOff_onlyPowerIsEnabled() {
        show(ClimateState(isOn = false))
        STEP_BUTTONS.forEach { composeRule.onNodeWithTag(it).assertIsNotEnabled() }
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).assertIsEnabled()
    }

    @Test
    @Covers("UX-002")
    fun symbolButtons_areDescribedForTalkBack() {
        show(ClimateState(isOn = true))
        mapOf(
            ClimateTestTags.TEMP_UP to "Increase temperature",
            ClimateTestTags.TEMP_DOWN to "Decrease temperature",
            ClimateTestTags.FAN_UP to "Increase fan level",
            ClimateTestTags.FAN_DOWN to "Decrease fan level",
        ).forEach { (tag, description) ->
            composeRule.onNodeWithTag(tag).assertHasClickAction().assertContentDescriptionEquals(description)
        }
    }

    @Test
    @Covers("UX-003")
    fun smallestScreen_nothingOverlapsOrLeavesTheScreen() {
        show(LONGEST, DeviceConfigurationOverride.ForcedSize(FigmaSpec.SmallestScreen))
        assertEverythingFits()
    }

    @Test
    @Covers("UX-004")
    fun largestFontScale_nothingOverlapsOrIsCutOff() {
        show(
            LONGEST,
            DeviceConfigurationOverride.ForcedSize(FigmaSpec.DesignSize) then
                DeviceConfigurationOverride.FontScale(FigmaSpec.LargestFontScale),
        )
        assertEverythingFits()
    }

    @Test
    @Covers("UX-005")
    fun lightTheme_textContrastIsReadable() = assertContrast(darkTheme = false)

    @Test
    @Covers("UX-005")
    fun darkTheme_textContrastIsReadable() = assertContrast(darkTheme = true)

    @Test
    @Covers("UX-008")
    fun neighbouringButtons_areFarEnoughApart() {
        show(ClimateState(isOn = true))
        val gap = gapBetween(bounds(ClimateTestTags.FAN_DOWN), bounds(ClimateTestTags.FAN_UP))
        assertTrue("gap between fan buttons = $gap", gap >= FigmaSpec.MinTargetSpacing)
    }

    @Test
    @Covers("UX-009")
    fun rotaryOrKeyboard_canFocusEveryEnabledButton() {
        lateinit var inputMode: InputModeManager
        show(ClimateState(isOn = true), extra = { inputMode = LocalInputModeManager.current })
        // Buttons only take focus outside touch mode, which is what a rotary controller switches to
        composeRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }

        (STEP_BUTTONS + ClimateTestTags.POWER_BUTTON).forEach { tag ->
            composeRule.onNodeWithTag(tag).requestFocus().assertIsFocused()
        }
    }

    private fun bounds(tag: String) = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()

    private fun assertEverythingFits() {
        val screen = composeRule.onRoot().getUnclippedBoundsInRoot()
        val all = ALL_ELEMENTS.associateWith {
            composeRule.onNodeWithTag(it).assertIsDisplayed()
            bounds(it)
        }
        all.forEach { (tag, b) ->
            assertTrue(
                "$tag leaves the screen: $b outside $screen",
                b.left >= screen.left && b.top >= screen.top && b.right <= screen.right && b.bottom <= screen.bottom,
            )
        }
        val entries = all.entries.toList()
        for (i in entries.indices) for (j in i + 1 until entries.size) {
            val (a, b) = entries[i] to entries[j]
            assertFalse("${a.key} ${a.value} overlaps ${b.key} ${b.value}", a.value.overlaps(b.value))
        }
        listOf(ClimateTestTags.TEMPERATURE_VALUE, ClimateTestTags.FAN_VALUE, ClimateTestTags.STATUS_TEXT).forEach {
            assertFalse("$it is cut off or wraps", composeRule.onNodeWithTag(it).textLayout().isCutOff())
        }
    }

    private fun assertContrast(darkTheme: Boolean) {
        show(ClimateState(isOn = true), darkTheme = darkTheme)
        val background = composeRule.onRoot().pixelAt(0.01f, 0.99f)
        listOf(ClimateTestTags.TEMPERATURE_VALUE, ClimateTestTags.STATUS_TEXT, ClimateTestTags.SIMULATED_LABEL)
            .forEach { tag ->
                val ratio = contrast(composeRule.onNodeWithTag(tag).textColor(), background)
                assertTrue("$tag contrast = $ratio", ratio >= FigmaSpec.MinContrast)
            }
    }

    private companion object {
        /** Widest values the screen can show. */
        val LONGEST = ClimateState(isOn = true, temperatureC = 28, fanLevel = 5)
        val STEP_BUTTONS = listOf(
            ClimateTestTags.TEMP_DOWN, ClimateTestTags.TEMP_UP,
            ClimateTestTags.FAN_DOWN, ClimateTestTags.FAN_UP,
        )
        val ALL_ELEMENTS = STEP_BUTTONS + listOf(
            ClimateTestTags.POWER_BUTTON, ClimateTestTags.STATUS_TEXT, ClimateTestTags.SIMULATED_LABEL,
            ClimateTestTags.TEMPERATURE_VALUE, ClimateTestTags.FAN_VALUE,
        )
    }
}
