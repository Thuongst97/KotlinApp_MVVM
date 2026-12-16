package com.example.climate.ui.climate

import com.example.climate.data.ClimateState
import com.example.climate.data.FakeClimateRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit test chạy trên JVM của máy build, không cần thiết bị.
 * Làm được vì ViewModel không phụ thuộc Android UI.
 */
class ClimateViewModelTest {

    private lateinit var repository: FakeClimateRepository
    private lateinit var viewModel: ClimateViewModel

    // Chạy trước MỖI test để các test không ảnh hưởng nhau
    @Before
    fun setUp() {
        repository = FakeClimateRepository()
        viewModel = ClimateViewModel(repository)
    }

    // Đọc giá trị hiện tại cho gọn
    private val state: ClimateState
        get() = viewModel.uiState.value

    @Test
    fun defaultState_isOff_22Degrees_fanLevel1() {
        assertEquals(ClimateState(isOn = false, temperatureC = 22, fanLevel = 1), state)
    }

    @Test
    fun powerClick_togglesOnAndOff() {
        viewModel.onPowerClick()
        assertTrue(state.isOn)

        viewModel.onPowerClick()
        assertFalse(state.isOn)
    }

    @Test
    fun powerClick_isWrittenToRepository() {
        viewModel.onPowerClick()
        assertTrue(repository.getState().isOn)
    }

    @Test
    fun tempChange_stepsByOneDegree() {
        viewModel.onPowerClick()

        viewModel.onTempChange(+1)
        assertEquals(23, state.temperatureC)

        viewModel.onTempChange(-1)
        assertEquals(22, state.temperatureC)
    }

    @Test
    fun temperature_neverAboveMax() {
        viewModel.onPowerClick()
        repeat(20) { viewModel.onTempChange(+1) }
        assertEquals(ClimateViewModel.MAX_TEMP_C, state.temperatureC)
        assertEquals(28, state.temperatureC)
    }

    @Test
    fun temperature_neverBelowMin() {
        viewModel.onPowerClick()
        repeat(20) { viewModel.onTempChange(-1) }
        assertEquals(ClimateViewModel.MIN_TEMP_C, state.temperatureC)
        assertEquals(16, state.temperatureC)
    }

    @Test
    fun fan_neverAboveMax() {
        viewModel.onPowerClick()
        repeat(10) { viewModel.onFanChange(+1) }
        assertEquals(5, state.fanLevel)
    }

    @Test
    fun fan_neverBelowMin() {
        viewModel.onPowerClick()
        repeat(10) { viewModel.onFanChange(-1) }
        assertEquals(1, state.fanLevel)
    }

    @Test
    fun whenOff_temperatureAndFanCannotChange() {
        // Mặc định đang tắt
        viewModel.onTempChange(+1)
        viewModel.onTempChange(-1)
        viewModel.onFanChange(+1)

        assertEquals(22, state.temperatureC)
        assertEquals(1, state.fanLevel)
        // Repository cũng không bị ghi
        assertEquals(ClimateState(), repository.getState())
    }

    @Test
    fun whenTurnedOffAgain_changesAreRejected() {
        viewModel.onPowerClick()
        viewModel.onTempChange(+1)
        viewModel.onPowerClick() // tắt

        viewModel.onTempChange(+1)
        viewModel.onFanChange(+1)

        assertEquals(23, state.temperatureC)
        assertEquals(1, state.fanLevel)
    }

    @Test
    fun initialState_isReadFromRepository() {
        val custom = ClimateState(isOn = true, temperatureC = 18, fanLevel = 4)
        val vm = ClimateViewModel(FakeClimateRepository(custom))
        assertEquals(custom, vm.uiState.value)
    }
}
