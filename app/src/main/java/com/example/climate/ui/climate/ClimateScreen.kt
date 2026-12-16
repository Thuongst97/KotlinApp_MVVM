package com.example.climate.ui.climate

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.climate.R
import com.example.climate.data.ClimateState

// Kích thước tối thiểu cho màn hình xe: người lái bấm khi đang ngồi xa màn hình
private val MinTouchTarget = 76.dp
private val BodyTextSize = 24.sp
private val TitleTextSize = 32.sp
private val TemperatureTextSize = 120.sp
private val ValueTextSize = 48.sp

/** testTag dùng chung giữa UI và UI test, để test không phụ thuộc vào chữ hiển thị. */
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

/**
 * Màn hình "có trạng thái": nối ViewModel với phần vẽ.
 * Là chỗ DUY NHẤT trong UI biết đến ClimateViewModel.
 */
@Composable
fun ClimateScreen(vm: ClimateViewModel) {
    // Chỉ thu thập Flow khi màn hình đang hiển thị (STARTED), dừng khi app xuống nền
    val state by vm.uiState.collectAsStateWithLifecycle()

    // Truyền tham chiếu hàm (vm::onPowerClick), không gọi hàm (vm.onPowerClick())
    ClimateContent(
        state = state,
        onPowerClick = vm::onPowerClick,
        onTempChange = vm::onTempChange,
        onFanChange = vm::onFanChange,
    )
}

/**
 * Phần vẽ "không trạng thái": nhận dữ liệu qua tham số, báo sự kiện qua lambda.
 * Không biết ViewModel nên xem được bằng @Preview và test được với state cho sẵn.
 */
@Composable
fun ClimateContent(
    state: ClimateState,
    onPowerClick: () -> Unit,
    onTempChange: (Int) -> Unit,
    onFanChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Surface tô màu nền theo theme sáng/tối; fillMaxSize để không cố định kích thước màn hình
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        // safeDrawing = thanh hệ thống (trên, dưới, TRÁI, PHẢI) + vết cắt màn hình.
        // Trên xe, thanh điều hướng thường nằm ở cạnh bên, nên không thể chỉ né cạnh dưới.
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(32.dp),
        ) {
            // ===== Vùng tiêu đề: tên màn hình, nhãn "Dữ liệu giả lập", nút Bật/Tắt =====
            HeaderRow(state = state, onPowerClick = onPowerClick)

            Spacer(modifier = Modifier.height(24.dp))

            // ===== Vùng điều khiển chính: chia ngang thành 2 cột theo tỉ lệ 2:1 =====
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // ----- Cột nhiệt độ (chiếm 2 phần) -----
                TemperaturePanel(
                    state = state,
                    onTempChange = onTempChange,
                    modifier = Modifier.weight(2f),
                )
                // ----- Cột quạt (chiếm 1 phần) -----
                FanPanel(
                    state = state,
                    onFanChange = onFanChange,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeaderRow(
    state: ClimateState,
    onPowerClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ----- Khối tên màn hình + nhãn giả lập (weight(1f) đẩy nút nguồn sang phải) -----
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.climate_title),
                fontSize = TitleTextSize,
                fontWeight = FontWeight.Bold,
            )
            // Dòng nhỏ luôn hiện, để không ai nhầm đây là điều hòa thật
            Text(
                text = stringResource(R.string.simulated_data),
                fontSize = BodyTextSize,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(ClimateTestTags.SIMULATED_LABEL),
            )
        }

        // ----- Dòng trạng thái "Đang bật / Đang tắt" -----
        Text(
            text = stringResource(if (state.isOn) R.string.status_on else R.string.status_off),
            fontSize = BodyTextSize,
            modifier = Modifier
                .padding(end = 24.dp)
                .testTag(ClimateTestTags.STATUS_TEXT),
        )

        // ----- Nút nguồn: luôn bấm được, kể cả khi đang tắt -----
        Button(
            onClick = onPowerClick,
            modifier = Modifier
                .sizeIn(minWidth = 160.dp, minHeight = MinTouchTarget)
                .testTag(ClimateTestTags.POWER_BUTTON),
        ) {
            Text(
                text = stringResource(
                    if (state.isOn) R.string.power_turn_off else R.string.power_turn_on,
                ),
                fontSize = BodyTextSize,
            )
        }
    }
}

@Composable
private fun TemperaturePanel(
    state: ClimateState,
    onTempChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = stringResource(R.string.temperature_label), fontSize = BodyTextSize)

        // ----- Hàng nút chỉnh nhiệt độ: [−]  22°C  [+] -----
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            StepButton(
                text = stringResource(R.string.decrease),
                description = stringResource(R.string.temp_down_description),
                enabled = state.isOn,
                onClick = { onTempChange(-1) },
                testTag = ClimateTestTags.TEMP_DOWN,
            )

            // ----- Vùng số nhiệt độ: chữ thật lớn để liếc là đọc được -----
            Text(
                text = stringResource(R.string.temperature_value, state.temperatureC),
                fontSize = TemperatureTextSize,
                fontWeight = FontWeight.Light,
                // Làm mờ khi tắt để người dùng hiểu đây là giá trị đang "ngủ"
                color = if (state.isOn) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.38f)
                },
                modifier = Modifier.testTag(ClimateTestTags.TEMPERATURE_VALUE),
            )

            StepButton(
                text = stringResource(R.string.increase),
                description = stringResource(R.string.temp_up_description),
                enabled = state.isOn,
                onClick = { onTempChange(+1) },
                testTag = ClimateTestTags.TEMP_UP,
            )
        }
    }
}

@Composable
private fun FanPanel(
    state: ClimateState,
    onFanChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = stringResource(R.string.fan_label), fontSize = BodyTextSize)

        // ----- Vùng mức quạt -----
        Text(
            text = stringResource(R.string.fan_value, state.fanLevel),
            fontSize = ValueTextSize,
            modifier = Modifier
                .padding(vertical = 16.dp)
                .testTag(ClimateTestTags.FAN_VALUE),
        )

        // ----- Hàng nút chỉnh quạt: [−] [+] -----
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            StepButton(
                text = stringResource(R.string.decrease),
                description = stringResource(R.string.fan_down_description),
                enabled = state.isOn,
                onClick = { onFanChange(-1) },
                testTag = ClimateTestTags.FAN_DOWN,
            )
            StepButton(
                text = stringResource(R.string.increase),
                description = stringResource(R.string.fan_up_description),
                enabled = state.isOn,
                onClick = { onFanChange(+1) },
                testTag = ClimateTestTags.FAN_UP,
            )
        }
    }
}

/** Nút vuông cho "+" / "−", dùng chung cho nhiệt độ và quạt. */
@Composable
private fun StepButton(
    text: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        // 96dp > 76dp tối thiểu: nút hay bấm nhất nên to hơn mức tối thiểu
        modifier = Modifier
            .size(96.dp)
            .semantics { contentDescription = description }
            .testTag(testTag),
    ) {
        Text(text = text, fontSize = ValueTextSize)
    }
}

// ===== Theme: màu sáng/tối =====

private val LightColors = lightColorScheme()
private val DarkColors = darkColorScheme()

/**
 * Chọn bảng màu theo chế độ sáng/tối của hệ thống.
 * Khi xe đổi sáng/tối, Activity được tạo lại và hàm này chọn lại màu;
 * trạng thái điều hòa nằm trong ViewModel nên không bị mất.
 */
@Composable
fun ClimateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}

// ===== Preview: màn hình ngang cỡ màn hình xe phổ biến =====

@Preview(name = "Bật", widthDp = 1280, heightDp = 720)
@Composable
private fun ClimateContentOnPreview() {
    ClimateTheme(darkTheme = false) {
        ClimateContent(
            state = ClimateState(isOn = true, temperatureC = 22, fanLevel = 3),
            onPowerClick = {},
            onTempChange = {},
            onFanChange = {},
        )
    }
}

@Preview(name = "Tắt", widthDp = 1280, heightDp = 720)
@Composable
private fun ClimateContentOffPreview() {
    ClimateTheme(darkTheme = false) {
        ClimateContent(
            state = ClimateState(isOn = false),
            onPowerClick = {},
            onTempChange = {},
            onFanChange = {},
        )
    }
}

@Preview(
    name = "Tối",
    widthDp = 1280,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ClimateContentDarkPreview() {
    ClimateTheme(darkTheme = true) {
        ClimateContent(
            state = ClimateState(isOn = true, temperatureC = 19, fanLevel = 5),
            onPowerClick = {},
            onTempChange = {},
            onFanChange = {},
        )
    }
}
