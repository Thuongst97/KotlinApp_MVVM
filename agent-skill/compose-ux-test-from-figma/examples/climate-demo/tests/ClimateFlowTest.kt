package com.example.climate.ux

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.climate.MainActivity
import com.example.climate.ui.climate.ClimateTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Flow level: walks the prototype edges through the real Activity, ViewModel and repository. */
@RunWith(AndroidJUnit4::class)
class ClimateFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    // Small "robot": tests read like the scenario, and a changed tag is fixed in one place
    private fun tap(tag: String, times: Int = 1) = repeat(times) { composeRule.onNodeWithTag(tag).performClick() }
    private fun assertText(tag: String, text: String) { composeRule.onNodeWithTag(tag).assertTextEquals(text) }
    private fun assertOff() = assertText(ClimateTestTags.STATUS_TEXT, "Đang tắt")
    private fun assertOn() = assertText(ClimateTestTags.STATUS_TEXT, "Đang bật")

    @Test
    @Covers("FLOW-001", "FLOW-002")
    fun power_togglesBetweenOffAndOn() {
        assertOff()
        tap(ClimateTestTags.POWER_BUTTON)
        assertOn()
        tap(ClimateTestTags.POWER_BUTTON)
        assertOff()
    }

    @Test
    @Covers("FLOW-003", "FLOW-004")
    fun temperature_stepsUpAndDown() {
        tap(ClimateTestTags.POWER_BUTTON)
        tap(ClimateTestTags.TEMP_UP)
        assertText(ClimateTestTags.TEMPERATURE_VALUE, "23°C")
        tap(ClimateTestTags.TEMP_DOWN, times = 2)
        assertText(ClimateTestTags.TEMPERATURE_VALUE, "21°C")
    }

    @Test
    @Covers("FLOW-005", "FLOW-006")
    fun fan_stepsUpAndDown() {
        tap(ClimateTestTags.POWER_BUTTON)
        tap(ClimateTestTags.FAN_UP, times = 2)
        assertText(ClimateTestTags.FAN_VALUE, "Mức 3")
        tap(ClimateTestTags.FAN_DOWN)
        assertText(ClimateTestTags.FAN_VALUE, "Mức 2")
    }

    @Test
    @Covers("FLOW-007")
    fun whenOff_touchingPlusChangesNothing() {
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).assertIsNotEnabled().performTouchInput { click() }
        assertOff()
        assertText(ClimateTestTags.TEMPERATURE_VALUE, "22°C")
    }

    @Test
    @Covers("UX-006")
    fun values_stopAtTheirLimits() {
        tap(ClimateTestTags.POWER_BUTTON)
        tap(ClimateTestTags.TEMP_UP, times = 10)
        assertText(ClimateTestTags.TEMPERATURE_VALUE, "28°C")
        tap(ClimateTestTags.TEMP_DOWN, times = 20)
        assertText(ClimateTestTags.TEMPERATURE_VALUE, "16°C")
        tap(ClimateTestTags.FAN_UP, times = 10)
        assertText(ClimateTestTags.FAN_VALUE, "Mức 5")
        tap(ClimateTestTags.FAN_DOWN, times = 10)
        assertText(ClimateTestTags.FAN_VALUE, "Mức 1")
    }

    @Test
    @Covers("UX-007")
    fun activityRecreation_keepsState() {
        tap(ClimateTestTags.POWER_BUTTON)
        tap(ClimateTestTags.TEMP_UP)
        tap(ClimateTestTags.FAN_UP)

        // What the system does when the car switches between day and night
        composeRule.activityRule.scenario.recreate()

        assertOn()
        assertText(ClimateTestTags.TEMPERATURE_VALUE, "23°C")
        assertText(ClimateTestTags.FAN_VALUE, "Mức 2")
    }
}
