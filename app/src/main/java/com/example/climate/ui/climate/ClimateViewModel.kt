package com.example.climate.ui.climate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.climate.data.ClimateRepository
import com.example.climate.data.ClimateState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Giữ trạng thái màn hình điều hòa và quyết định thay đổi nào hợp lệ.
 *
 * Không import androidx.compose.* và không giữ Context: nhờ vậy class này
 * chạy được trong unit test trên JVM, và sống sót khi Activity bị tạo lại.
 */
class ClimateViewModel(
    // Nhận repository qua constructor để test có thể đưa vào bản giả của riêng mình
    private val repository: ClimateRepository,
) : ViewModel() {

    // Chỉ ViewModel được ghi; bên ngoài chỉ được đọc qua uiState
    private val _uiState = MutableStateFlow(repository.getState())
    val uiState: StateFlow<ClimateState> = _uiState.asStateFlow()

    fun onPowerClick() {
        val current = _uiState.value
        applyState(current.copy(isOn = !current.isOn))
    }

    /** [delta] là +1 hoặc -1: UI chỉ báo hướng, ViewModel quyết định giá trị cuối. */
    fun onTempChange(delta: Int) {
        val current = _uiState.value
        // Từ chối ngay cả khi UI quên disable nút: ViewModel là chốt chặn cuối cùng
        if (!current.isOn) return

        val newTemp = (current.temperatureC + delta * TEMP_STEP_C)
            .coerceIn(MIN_TEMP_C, MAX_TEMP_C)
        applyState(current.copy(temperatureC = newTemp))
    }

    /** [delta] là +1 hoặc -1. */
    fun onFanChange(delta: Int) {
        val current = _uiState.value
        if (!current.isOn) return

        val newLevel = (current.fanLevel + delta * FAN_STEP)
            .coerceIn(MIN_FAN_LEVEL, MAX_FAN_LEVEL)
        applyState(current.copy(fanLevel = newLevel))
    }

    private fun applyState(newState: ClimateState) {
        // Không ghi lại khi không có gì đổi (ví dụ bấm "+" lúc đã ở 28 độ)
        if (newState == _uiState.value) return
        repository.setState(newState)
        _uiState.value = newState
    }

    companion object {
        const val MIN_TEMP_C = 16
        const val MAX_TEMP_C = 28
        const val TEMP_STEP_C = 1
        const val MIN_FAN_LEVEL = 1
        const val MAX_FAN_LEVEL = 5
        const val FAN_STEP = 1

        /**
         * Cách tạo ViewModel có tham số constructor.
         * Hệ thống chỉ gọi initializer khi chưa có ViewModel; lúc Activity bị tạo lại
         * (xoay màn hình, đổi sáng/tối) nó trả về ViewModel cũ, nên trạng thái được giữ.
         */
        fun factory(repository: ClimateRepository): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { ClimateViewModel(repository) }
            }
    }
}
