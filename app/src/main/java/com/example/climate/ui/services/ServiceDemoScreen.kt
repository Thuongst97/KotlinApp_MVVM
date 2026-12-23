package com.example.climate.ui.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.climate.R
import com.example.climate.service.CabinSensorConnection
import com.example.climate.service.ServiceLog
import com.example.climate.ui.climate.ClimateTheme

private val TextSize = 24.sp
private val TitleSize = 32.sp
private val MinTouchTarget = 76.dp

object ServiceDemoTestTags {
    const val START_SELF_CHECK = "start_self_check"
    const val STOP_SELF_CHECK = "stop_self_check"
    const val START_PRECOOLING = "start_precooling"
    const val STOP_PRECOOLING = "stop_precooling"
    const val BIND = "bind"
    const val RESET_CABIN = "reset_cabin"
    const val CABIN_TEMPERATURE = "cabin_temperature"
}

/** Stateful part: collects the flows and passes plain values down. */
@Composable
fun ServiceDemoScreen(
    connection: CabinSensorConnection,
    onStartSelfCheck: () -> Unit,
    onStopSelfCheck: () -> Unit,
    onStartPreCooling: () -> Unit,
    onStopPreCooling: () -> Unit,
) {
    val log by ServiceLog.lines.collectAsStateWithLifecycle()
    val service by connection.service.collectAsStateWithLifecycle()
    // No service, no value: the temperature is only known while we are bound
    val temperatureC = service?.temperatureC?.collectAsStateWithLifecycle()?.value

    ServiceDemoContent(
        cabinTemperatureC = temperatureC,
        log = log,
        onStartSelfCheck = onStartSelfCheck,
        onStopSelfCheck = onStopSelfCheck,
        onStartPreCooling = onStartPreCooling,
        onStopPreCooling = onStopPreCooling,
        onBindClick = { if (service == null) connection.bind() else connection.unbind() },
        onResetCabin = { service?.resetCabin() },
    )
}

/** Stateless part. [cabinTemperatureC] is null while not bound. */
@Composable
fun ServiceDemoContent(
    cabinTemperatureC: Int?,
    log: List<String>,
    onStartSelfCheck: () -> Unit,
    onStopSelfCheck: () -> Unit,
    onStartPreCooling: () -> Unit,
    onStopPreCooling: () -> Unit,
    onBindClick: () -> Unit,
    onResetCabin: () -> Unit,
) {
    val isBound = cabinTemperatureC != null
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // ===== Title =====
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.service_demo_title),
                    fontSize = TitleSize,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.service_demo_simulated),
                    fontSize = TextSize,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            // ===== One column per service type =====
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                ServiceColumn(stringResource(R.string.background_title), Modifier.weight(1f)) {
                    Text(stringResource(R.string.background_text), fontSize = TextSize)
                    DemoButton(R.string.background_start, ServiceDemoTestTags.START_SELF_CHECK, onStartSelfCheck)
                    DemoButton(R.string.background_stop, ServiceDemoTestTags.STOP_SELF_CHECK, onStopSelfCheck)
                }
                ServiceColumn(stringResource(R.string.foreground_title), Modifier.weight(1f)) {
                    Text(stringResource(R.string.foreground_text), fontSize = TextSize)
                    DemoButton(R.string.precooling_start, ServiceDemoTestTags.START_PRECOOLING, onStartPreCooling)
                    DemoButton(R.string.precooling_stop, ServiceDemoTestTags.STOP_PRECOOLING, onStopPreCooling)
                }
                ServiceColumn(stringResource(R.string.bound_title), Modifier.weight(1f)) {
                    Text(
                        text = if (cabinTemperatureC != null) {
                            stringResource(R.string.bound_temperature, cabinTemperatureC)
                        } else {
                            stringResource(R.string.bound_not_connected)
                        },
                        fontSize = TextSize,
                        modifier = Modifier.testTag(ServiceDemoTestTags.CABIN_TEMPERATURE),
                    )
                    DemoButton(
                        if (isBound) R.string.bound_unbind else R.string.bound_bind,
                        ServiceDemoTestTags.BIND,
                        onBindClick,
                    )
                    DemoButton(R.string.bound_reset, ServiceDemoTestTags.RESET_CABIN, onResetCabin, enabled = isBound)
                }
            }

            // ===== Live log of lifecycle callbacks, newest first =====
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(log) { line -> Text(text = line, fontSize = TextSize) }
            }
        }
    }
}

@Composable
private fun ServiceColumn(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = title, fontSize = TextSize, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun DemoButton(textId: Int, testTag: String, onClick: () -> Unit, enabled: Boolean = true) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .testTag(testTag),
    ) {
        Text(text = stringResource(textId), fontSize = TextSize)
    }
}

@Preview(widthDp = 1280, heightDp = 720)
@Composable
private fun ServiceDemoPreview() {
    ClimateTheme(darkTheme = false) {
        ServiceDemoContent(
            cabinTemperatureC = 30,
            log = listOf("PreCooling: startForeground [main]", "PreCooling: onCreate [main]"),
            onStartSelfCheck = {},
            onStopSelfCheck = {},
            onStartPreCooling = {},
            onStopPreCooling = {},
            onBindClick = {},
            onResetCabin = {},
        )
    }
}
