package com.bydassistantng.shell

import com.bydassistantng.vehicle.DrivingData
import com.bydassistantng.vehicle.ScreenOnlyCar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogReadingsTest {
    /** The wording is from a car's own log (2026-12-31). */
    private fun value(tag: String, text: String) = LogReadings.parse("  1767199054.265  3120  3121 D $tag: $text")?.let { it.getter to it.value }

    @Test
    fun theCarsOwnLinesAreRead() {
        assertEquals("getElecPercentageValue" to 81.0, value("BYDAutoStatisticDevice", "getElecPercentageValue value is: 81.0"))
        assertEquals("getElecDrivingRangeValue" to 82.0, value("BYDAutoStatisticDevice", "getElecDrivingRangeValue value is: 82"))
        assertEquals("getCurrentSpeed" to 0.0, value("BYDAutoSpeedDevice", "getCurrentSpeed: speed is 0.0"))
        assertEquals("getGearboxAutoModeType" to 1.0, value("BYDAutoGearboxDevice", "getGearboxAutoModeType type is: 1"))
        assertEquals(1767199054.265, LogReadings.parse("1767199054.265  1  2 D BYDAutoSpeedDevice: getCurrentSpeed: speed is 12.5")!!.atSeconds, 0.001)
    }

    @Test
    fun whatIsNotAReadingIsLeftOut() {
        assertNull(value("BYDAutoStatisticDevice", "getElecPercentageValue value is: 255"))
        assertNull(value("BYDAutoStatisticDevice", "getElecDrivingRangeValue value is: 65535"))
        assertNull(value("BYDAutoBodyworkDevice", "getAutoVIN is:1234567"))
        assertNull(value("SomeApp", "getElecPercentageValue value is: 50"))
        assertNull(LogReadings.parse("--------- beginning of main"))
    }

    @Test
    fun theLogOnlyFillsWhatTheCarDidNotSay() {
        val both = LogReadings.complete(DrivingData(battery = 80.0, odometer = 100.0), DrivingData(battery = 50.0, gear = 1))!!
        assertEquals(DrivingData(battery = 80.0, odometer = 100.0, gear = 1), both)
    }

    @Test
    fun theLockedCarIsKnownByItsOwnName() {
        assertTrue(ScreenOnlyCar.matches("Di2.1H_4.0UI"))
        for (other in listOf("Di5.0_5.0UI", "Di3.0_3.5UI", "DiLink50_5.0UI", "DiLink150", null)) assertFalse(ScreenOnlyCar.matches(other))
    }
}
