package com.bydassistantng.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DrivingDataTest {
    @Test
    fun aReadingSurvivesTheWayFromTheHelper() {
        val data = DrivingData(speed = 0.0, battery = 63.0, electricRange = 70.0, gear = 1, driveMode = "eco", problems = "engine: refused")
        assertEquals(data, DrivingData.parse(data.encode()))
        assertFalse(data.encode().contains('\n'))
        assertNull(DrivingData.parse("not json"))
    }

    @Test
    fun theAssistantHearsOnlyWhatTheCarReported() {
        val report = DrivingData(battery = 63.4, gear = 1, problems = "engine: refused").report().toString()
        assertEquals(true, report.contains("\"battery_percent\":63") && report.contains("\"gear\":\"P\""))
        assertFalse(report.contains("fuel") || report.contains("refused"))
        assertEquals(true, DrivingData().report().toString().contains("NOT_AVAILABLE"))
    }

    @Test
    fun theScanReadsStatesOnlyAndLeavesOutWhatHasNoValue() {
        val table = mapOf("Statistic.STATISTIC_SOC" to 1, "Statistic.STATISTIC_SOC_SET" to 2, "Statistic.STATISTIC_FUEL_PERCENTAGE" to 3, "Audio.AUDIO_SOC" to 4)
        val asked = ArrayList<Int>()
        val line = DrivingData.scan(table) { _, id -> asked += id; if (id == 1) 63 else 65535 }
        assertEquals("Statistic.STATISTIC_SOC:63", line)
        assertEquals(listOf(3, 1), asked)
    }
}
