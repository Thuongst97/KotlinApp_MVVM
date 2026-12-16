package com.example.climate

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.climate.ui.climate.ClimateTestTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI test toàn màn hình: chạy MainActivity thật trên thiết bị/emulator,
 * đi qua đủ ba tầng View -> ViewModel -> FakeClimateRepository.
 */
@RunWith(AndroidJUnit4::class)
class ClimateScreenTest {

    // Mở MainActivity trước mỗi test và cho phép tìm phần tử Compose bên trong nó
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    // Lấy chữ từ strings.xml thay vì gõ cứng, để đổi ngôn ngữ không làm hỏng test
    private fun string(id: Int, vararg args: Any): String =
        composeRule.activity.getString(id, *args)

    @Test
    fun whenOff_showsOffStatus_andAdjustButtonsDisabled() {
        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT)
            .assertTextEquals(string(R.string.status_off))
        composeRule.onNodeWithTag(ClimateTestTags.SIMULATED_LABEL).assertIsDisplayed()

        composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).assertIsNotEnabled()
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_DOWN).assertIsNotEnabled()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_UP).assertIsNotEnabled()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_DOWN).assertIsNotEnabled()
        // Nút nguồn thì phải luôn bấm được
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).assertIsEnabled()
    }

    @Test
    fun turnOn_thenPressPlus_shows23Degrees() {
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()

        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE)
            .assertTextEquals(string(R.string.temperature_value, 23))
    }

    @Test
    fun recreateActivity_keepsState() {
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.TEMP_UP).performClick()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_UP).performClick()

        // Giống lúc xe đổi sáng/tối: Activity bị hủy và tạo mới, ViewModel được giữ
        composeRule.activityRule.scenario.recreate()

        composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT)
            .assertTextEquals(string(R.string.status_on))
        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE)
            .assertTextEquals(string(R.string.temperature_value, 23))
        composeRule.onNodeWithTag(ClimateTestTags.FAN_VALUE)
            .assertTextEquals(string(R.string.fan_value, 2))
    }
}
