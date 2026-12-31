package com.bydassistantng.features

import com.bydassistantng.vehicle.VehicleCommandRegistry
import com.bydassistantng.vehicle.VehicleParameter
import com.bydassistantng.vehicle.toVehicleCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AmbientScreenTest {
    /** Where the owner's finger was on the strip and the colour the car then reported (car's log, 2026-12-31). */
    private val measured = listOf(715 to 1, 761 to 4, 789 to 6, 827 to 8, 848 to 9, 910 to 13, 935 to 15, 980 to 17, 1042 to 21, 1089 to 24, 1134 to 26, 1157 to 28, 1213 to 31, 725 to 2)

    @Test
    fun aColourIsTouchedWhereTheCarGaveIt() {
        for ((x, colour) in measured) assertTrue("$colour", abs(AmbientScreen.stripX(colour) - x) <= 9)
    }

    @Test
    fun everyColourTheAssistantOffersIsOnTheStrip() {
        val offered = (VehicleCommandRegistry.entries.first { it.id == "ambient.color" }.toVehicleCommand().parameter as VehicleParameter.FixedEnum).options.keys
        assertEquals(offered, AmbientScreen.COLOURS.keys)
    }

    @Test
    fun onlyTheCarsOwnWordCountsAsDone() {
        val red = AmbientScreen.touchFor("color", "red")!!
        assertTrue(AmbientScreen.matches("26,1", red))
        assertFalse(AmbientScreen.matches("2,6", red))
        assertFalse(AmbientScreen.matches(",", red))
        assertTrue(AmbientScreen.matches("2,6", AmbientScreen.touchFor("brightness", "6")!!))
        assertNull(AmbientScreen.touchFor("brightness", "7"))
        assertNull(AmbientScreen.touchFor("dynamic", "on"))
    }

    @Test
    fun whatWasOnTheScreenComesBack() {
        assertEquals("com.waze", AmbientScreen.topPackage("  topResumedActivity=ActivityRecord{1a2b u0 com.waze/.MainActivity t12}"))
        assertTrue("com.waze" in AmbientScreen.backTo("com.waze"))
        assertEquals("input keyevent 3", AmbientScreen.backTo("com.android.launcher3"))
    }
}
