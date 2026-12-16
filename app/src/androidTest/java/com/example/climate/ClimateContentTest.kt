package com.example.climate

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.climate.data.ClimateState
import com.example.climate.ui.climate.ClimateContent
import com.example.climate.ui.climate.ClimateTestTags
import com.example.climate.ui.climate.ClimateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test riêng phần vẽ: không có ViewModel, không có repository.
 * Ta tự đưa state vào và ghi lại các callback được gọi.
 */
@RunWith(AndroidJUnit4::class)
class ClimateContentTest {

    // Activity rỗng chỉ để chứa Composable cần test
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // Ghi lại mọi lần callback được gọi, theo thứ tự
    private val events = mutableListOf<String>()

    private fun setContent(state: ClimateState) {
        composeRule.setContent {
            ClimateTheme {
                ClimateContent(
                    state = state,
                    onPowerClick = { events += "power" },
                    onTempChange = { delta -> events += "temp$delta" },
                    onFanChange = { delta -> events += "fan$delta" },
                )
            }
        }
    }

    @Test
    fun showsGivenState() {
        setContent(ClimateState(isOn = true, temperatureC = 19, fanLevel = 4))

        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE)
            .assertTextEquals(context.getString(R.string.temperature_value, 19))
        composeRule.onNodeWithTag(ClimateTestTags.FAN_VALUE)
            .assertTextEquals(context.getString(R.string.fan_value, 4))
    }

    @Test
    fun eachButton_callsMatchingCallback() {
        setContent(ClimateState(isOn = true))

        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_DOWN).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_UP).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_DOWN).performClick()

        assertEquals(listOf("power", "temp1", "temp-1", "fan1", "fan-1"), events)
    }

    @Test
    fun whenOff_onlyPowerCallbackFires() {
        setContent(ClimateState(isOn = false))

        // Bấm nút bị disable không gọi onClick
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_UP).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).performClick()

        assertEquals(listOf("power"), events)
    }
}
