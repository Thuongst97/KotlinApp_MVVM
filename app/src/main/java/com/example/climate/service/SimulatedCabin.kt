package com.example.climate.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Stand-in for the car's cabin. PreCoolingService cools it, CabinSensorService reads it.
 * SIMULATED: nothing here touches a real vehicle.
 */
object SimulatedCabin {
    const val HOT_TEMP_C = 35
    const val TARGET_TEMP_C = 22

    private val _temperatureC = MutableStateFlow(HOT_TEMP_C)
    val temperatureC: StateFlow<Int> = _temperatureC.asStateFlow()

    /** Lowers the temperature by one degree, but never below the target. */
    fun coolByOneDegree() {
        _temperatureC.update { (it - 1).coerceAtLeast(TARGET_TEMP_C) }
    }

    /** As if the car had been standing in the sun again. */
    fun reset() {
        _temperatureC.value = HOT_TEMP_C
    }
}
