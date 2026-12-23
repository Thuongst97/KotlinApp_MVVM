package com.example.climate.service

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SimulatedCabinTest {

    // SimulatedCabin is a singleton, so every test must start from a known value
    @Before
    fun setUp() = SimulatedCabin.reset()

    @Test
    fun coolByOneDegree_lowersTemperatureByOne() {
        SimulatedCabin.coolByOneDegree()
        assertEquals(34, SimulatedCabin.temperatureC.value)
    }

    @Test
    fun coolByOneDegree_neverGoesBelowTarget() {
        repeat(100) { SimulatedCabin.coolByOneDegree() }
        assertEquals(SimulatedCabin.TARGET_TEMP_C, SimulatedCabin.temperatureC.value)
    }
}
