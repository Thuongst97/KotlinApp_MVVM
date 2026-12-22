package com.example.climate.ux

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.climate.data.ClimateState
import com.example.climate.ui.climate.ClimateContent
import com.example.climate.ui.climate.ClimateTestTags
import com.example.climate.ui.climate.ClimateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI level: does each screen state look like its Figma frame? One prepared state per test, no ViewModel. */
@RunWith(AndroidJUnit4::class)
class ClimateUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: ClimateState, darkTheme: Boolean = false) = composeRule.setContent {
        DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(FigmaSpec.DesignSize)) {
            ClimateTheme(darkTheme = darkTheme) { ClimateContent(state, {}, {}, {}) }
        }
    }

    // The expected wording is typed here on purpose: it is the Figma text. Reading it from strings.xml
    // would only prove that the app shows its own string.
    @Test
    @Covers("UI-001", "UI-002", "UI-003", "UI-004")
    fun onVariant_showsFigmaTexts() {
        show(ClimateState(isOn = true, temperatureC = 22, fanLevel = 1))

        listOf("Điều hòa", "Dữ liệu giả lập", "Nhiệt độ", "Quạt")
            .forEach { composeRule.onNodeWithText(it).assertIsDisplayed() }
        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT).assertTextEquals("Đang bật")
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).assertTextEquals("Tắt")
        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).assertTextEquals("22°C")
        composeRule.onNodeWithTag(ClimateTestTags.FAN_VALUE).assertTextEquals("Mức 1")
    }

    @Test
    @Covers("UI-002")
    fun offVariant_showsFigmaTexts() {
        show(ClimateState(isOn = false))

        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT).assertTextEquals("Đang tắt")
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).assertTextEquals("Bật")
    }

    @Test
    @Covers("UI-005", "UI-006")
    fun buttons_haveFigmaSize() {
        show(ClimateState(isOn = true))

        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON)
            .assertHeightIsAtLeast(FigmaSpec.PowerButtonMinHeight)
        STEP_BUTTONS.forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertWidthIsEqualTo(FigmaSpec.StepButtonSize)
                .assertHeightIsEqualTo(FigmaSpec.StepButtonSize)
        }
    }

    @Test
    @Covers("UI-007", "UI-008", "UI-009")
    fun texts_haveFigmaFontSize() {
        show(ClimateState(isOn = true))

        fun sizeOf(tag: String) = composeRule.onNodeWithTag(tag).textLayout().layoutInput.style.fontSize
        assertEquals(FigmaSpec.TemperatureFontSize, sizeOf(ClimateTestTags.TEMPERATURE_VALUE))
        assertEquals(FigmaSpec.BodyFontSize, sizeOf(ClimateTestTags.STATUS_TEXT))
        assertEquals(FigmaSpec.BodyFontSize, sizeOf(ClimateTestTags.SIMULATED_LABEL))
        // The title has no testTag, so it is found by its text
        assertEquals(
            FigmaSpec.TitleFontSize,
            composeRule.onNodeWithText("Điều hòa").textLayout().layoutInput.style.fontSize,
        )
    }

    @Test
    @Covers("UI-010", "UI-011")
    fun layout_followsFigmaOrderAndGaps() {
        show(ClimateState(isOn = true))

        fun bounds(tag: String) = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        val value = bounds(ClimateTestTags.TEMPERATURE_VALUE)
        val gaps = listOf(
            gapBetween(bounds(ClimateTestTags.TEMP_DOWN), value),
            gapBetween(value, bounds(ClimateTestTags.TEMP_UP)),
        )
        gaps.forEach { gap ->
            assertEquals("gap around the temperature", FigmaSpec.TemperatureRowGap.value, gap.value, 1f)
        }
        assertTrue(
            "temperature controls must be left of the fan controls",
            bounds(ClimateTestTags.TEMP_UP).right <= bounds(ClimateTestTags.FAN_DOWN).left,
        )
    }

    @Test
    @Covers("UI-012")
    fun lightTheme_hasLightBackground() {
        show(ClimateState(isOn = true), darkTheme = false)
        val luminance = composeRule.onRoot().pixelAt(0.01f, 0.99f).luminance()
        assertTrue("luminance = $luminance", luminance > 0.8f)
    }

    @Test
    @Covers("UI-013")
    fun darkTheme_hasDarkBackground() {
        show(ClimateState(isOn = true), darkTheme = true)
        val luminance = composeRule.onRoot().pixelAt(0.01f, 0.99f).luminance()
        assertTrue("luminance = $luminance", luminance < 0.05f)
    }

    @Test
    @Covers("UI-014")
    fun offVariant_dimsTheTemperature() {
        show(ClimateState(isOn = false))
        val alpha = composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).textLayout()
            .layoutInput.style.color.alpha
        assertEquals(FigmaSpec.DisabledAlpha, alpha, 0.01f)
    }

    private companion object {
        val STEP_BUTTONS = listOf(
            ClimateTestTags.TEMP_DOWN, ClimateTestTags.TEMP_UP,
            ClimateTestTags.FAN_DOWN, ClimateTestTags.FAN_UP,
        )
    }
}
