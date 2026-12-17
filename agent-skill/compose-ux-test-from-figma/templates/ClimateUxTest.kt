package com.example.climate.ux

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.DarkMode
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.climate.R
import com.example.climate.data.ClimateState
import com.example.climate.ui.climate.ClimateContent
import com.example.climate.ui.climate.ClimateTestTags
import com.example.climate.ui.climate.ClimateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test UX/UI của màn hình điều hòa, đối chiếu với spec lấy từ Figma.
 *
 * Mỗi hằng số trong [FigmaSpec] ghi rõ node Figma mà nó đến từ đó,
 * để khi thiết kế đổi, người sửa biết phải cập nhật dòng nào.
 */
@RunWith(AndroidJUnit4::class)
class ClimateUxTest {

    /** Giá trị đọc từ Figma (frame "Climate / Landscape"). Thay bằng số thật của thiết kế. */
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

    /** Vẽ ClimateContent với state cho sẵn; callback rỗng vì test này chỉ kiểm tra giao diện. */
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

    // ===== 1. Nội dung chữ: khớp text trong Figma, lấy qua strings.xml =====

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

    // ===== 2. Trạng thái: biến thể "Off" trong Figma =====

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

    // ===== 3. Kích thước vùng bấm: tối thiểu theo Figma và quy định màn hình xe =====

    @Test
    fun size_touchTargets_meetSpec() {
        show(ClimateState(isOn = true))

        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON)
            .assertHeightIsAtLeast(FigmaSpec.MinTouchTarget)
            .assertWidthIsAtLeast(FigmaSpec.MinTouchTarget)

        listOf(
            ClimateTestTags.TEMP_UP, ClimateTestTags.TEMP_DOWN,
            ClimateTestTags.FAN_UP, ClimateTestTags.FAN_DOWN,
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertHeightIsAtLeast(FigmaSpec.StepButtonSize)
                .assertWidthIsAtLeast(FigmaSpec.StepButtonSize)
        }
    }

    // ===== 4. Typography: cỡ chữ đúng text style trong Figma =====

    @Test
    fun typography_fontSizes_matchSpec() {
        show(ClimateState(isOn = true))

        assertEquals(
            FigmaSpec.TemperatureFontSize,
            composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).fontSize(),
        )
        assertEquals(
            FigmaSpec.BodyFontSize,
            composeRule.onNodeWithTag(ClimateTestTags.STATUS_TEXT).fontSize(),
        )
        assertEquals(
            FigmaSpec.BodyFontSize,
            composeRule.onNodeWithTag(ClimateTestTags.SIMULATED_LABEL).fontSize(),
        )
    }

    // ===== 5. Giao diện tối: nền tối, chữ vẫn đọc được =====

    @Test
    fun theme_dark_backgroundIsDark() {
        show(ClimateState(isOn = true), darkTheme = true)

        val background = composeRule.onRoot().pixelAt(xFraction = 0.01f, yFraction = 0.99f)
        assertTrue("Nền phải tối, luminance = ${background.luminance()}", background.luminance() < 0.2f)
    }

    @Test
    fun theme_light_backgroundIsLight() {
        show(ClimateState(isOn = true), darkTheme = false)

        val background = composeRule.onRoot().pixelAt(xFraction = 0.01f, yFraction = 0.99f)
        assertTrue("Nền phải sáng, luminance = ${background.luminance()}", background.luminance() > 0.8f)
    }

    // ===== 6. Bố cục trên màn hình xe nhỏ nhất: không tràn, không chồng lấn =====

    @Test
    fun layout_smallestCarScreen_noOverlap() {
        show(
            ClimateState(isOn = true, temperatureC = 28, fanLevel = 5),
            override = DeviceConfigurationOverride.ForcedSize(FigmaSpec.SmallestCarScreen),
        )

        val tags = listOf(
            ClimateTestTags.POWER_BUTTON, ClimateTestTags.TEMP_DOWN,
            ClimateTestTags.TEMPERATURE_VALUE, ClimateTestTags.TEMP_UP,
            ClimateTestTags.FAN_DOWN, ClimateTestTags.FAN_UP,
        )
        tags.forEach { composeRule.onNodeWithTag(it).assertIsDisplayed() }

        val bounds = tags.associateWith { composeRule.onNodeWithTag(it).getUnclippedBoundsInRoot() }
        // Hàng nhiệt độ: [−] 28°C [+] không được đè lên nhau
        assertFalse(bounds.getValue(ClimateTestTags.TEMP_DOWN).overlaps(bounds.getValue(ClimateTestTags.TEMPERATURE_VALUE)))
        assertFalse(bounds.getValue(ClimateTestTags.TEMPERATURE_VALUE).overlaps(bounds.getValue(ClimateTestTags.TEMP_UP)))
        // Cột nhiệt độ nằm bên trái cột quạt
        assertTrue(bounds.getValue(ClimateTestTags.TEMP_UP).right <= bounds.getValue(ClimateTestTags.FAN_DOWN).left)
    }

    // ===== 7. Cỡ chữ hệ thống lớn: vẫn hiển thị đủ =====

    @Test
    fun layout_largeFontScale_stillDisplayed() {
        show(
            ClimateState(isOn = true),
            override = DeviceConfigurationOverride.FontScale(FigmaSpec.LargeFontScale) then
                DeviceConfigurationOverride.ForcedSize(DpSize(1280.dp, 720.dp)),
        )

        composeRule.onNodeWithTag(ClimateTestTags.TEMPERATURE_VALUE).assertIsDisplayed()
        composeRule.onNodeWithTag(ClimateTestTags.POWER_BUTTON).assertIsDisplayed()
        composeRule.onNodeWithTag(ClimateTestTags.FAN_UP).assertIsDisplayed()
    }

    // ===== 8. Accessibility: nút "+"/"−" có mô tả cho TalkBack và bấm được =====

    @Test
    fun accessibility_stepButtons_haveDescriptions() {
        show(ClimateState(isOn = true))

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
    }

    @Test
    fun darkMode_override_alsoWorksThroughSystemSetting() {
        // ClimateTheme mặc định đọc isSystemInDarkTheme(); DarkMode override giả lập xe chuyển sang tối
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.DarkMode(true)) {
                ClimateTheme {
                    ClimateContent(ClimateState(isOn = true), {}, {}, {})
                }
            }
        }
        val background = composeRule.onRoot().pixelAt(xFraction = 0.01f, yFraction = 0.99f)
        assertTrue(background.luminance() < 0.2f)
    }

    // ===== Hàm phụ =====

    /** Cỡ chữ thật sau khi Compose đã đo, lấy qua semantics action GetTextLayoutResult. */
    private fun SemanticsNodeInteraction.fontSize(): TextUnit {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first().layoutInput.style.fontSize
    }

    /** Màu một điểm ảnh, vị trí tính theo tỉ lệ để không phụ thuộc kích thước màn hình. */
    private fun SemanticsNodeInteraction.pixelAt(xFraction: Float, yFraction: Float): Color {
        val pixels = captureToImage().toPixelMap()
        val x = ((pixels.width - 1) * xFraction).toInt()
        val y = ((pixels.height - 1) * yFraction).toInt()
        return pixels[x, y]
    }

    private fun DpRect.overlaps(other: DpRect): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    private fun hasContentDescriptionExactly(text: String) = SemanticsMatcher(
        "ContentDescription == '$text'",
    ) { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true
    }
}
