package com.breakthebarriers.unbar.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoMtuDisplayTest {
    @Test
    fun disconnectedShowsMeasuredForNextConnectionOnly() {
        assertEquals(0 to 1492, autoMtuDisplayValues(applied = 0, measured = 1492))
    }

    @Test
    fun connectedSameValueShowsAppliedOnly() {
        assertEquals(1492 to 0, autoMtuDisplayValues(applied = 1492, measured = 1492))
    }

    @Test
    fun networkChangeBeforeReconnectShowsBoth() {
        assertEquals(1500 to 1400, autoMtuDisplayValues(applied = 1500, measured = 1400))
    }

    @Test
    fun noMeasurementShowsNothing() {
        assertEquals(0 to 0, autoMtuDisplayValues(applied = 0, measured = 0))
        assertEquals(1500 to 0, autoMtuDisplayValues(applied = 1500, measured = 0))
    }
}
