package com.bydassistantng.vehicle

import com.bydassistantng.features.ClimateTapFallback
import com.bydassistantng.features.ClimateTapFallback.Button
import com.bydassistantng.features.ClimateTapFallback.Press
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The climate screen as a DiLink 2.1 unit showed it (`uiautomator dump`, 2026-12-30). */
class ClimateScreenTest {
    private fun node(id: String, bounds: String, selected: Boolean) =
        """<node index="0" text="" resource-id="com.byd.airconditioning:id/$id" class="android.widget.ImageView" """ +
            """package="com.byd.airconditioning" clickable="false" selected="$selected" bounds="$bounds" />"""

    private val dump = "<hierarchy rotation=\"0\">" +
        node("front_ac_power_id", "[267,127][367,175]", true) +
        node("main_arrow_plus_img", "[219,234][267,298]", true) +
        node("main_arrow_minus_img", "[219,478][267,542]", true) +
        node("front_defrost_id", "[723,127][823,175]", false) + "</hierarchy>"

    @Test
    fun findsTheButtonsThatWorkedByHand() {
        assertEquals(Button(243, 266, true), ClimateTapFallback.findButton(dump, "main_arrow_plus_img"))
        assertEquals(Button(243, 510, true), ClimateTapFallback.findButton(dump, "main_arrow_minus_img"))
        assertEquals(Button(773, 151, false), ClimateTapFallback.findButton(dump, "front_defrost_id"))
        assertNull(ClimateTapFallback.findButton(dump, "wind_max_id"))
        assertNull(ClimateTapFallback.findButton("", "front_ac_power_id"))
    }

    @Test
    fun usesTheSettingNamesOfTheRegistry() {
        assertEquals(Press("front_ac_power_id", wantOn = true), ClimateTapFallback.pressFor("power", "on"))
        assertEquals(Press("front_defrost_id", wantOn = false), ClimateTapFallback.pressFor("frontDefrost", "off"))
        assertNull(ClimateTapFallback.pressFor("fan", "3"))
        assertNull(ClimateTapFallback.pressFor("power", null))
    }

    @Test
    fun stepsAreLimited() {
        assertEquals(Press("main_arrow_plus_img", 1), ClimateScreenTool.pressFor("warmer", null))
        assertEquals(Press("wind_min_id", 5), ClimateScreenTool.pressFor("fan_down", "40"))
        assertNull(ClimateScreenTool.pressFor("hotter", "1"))
    }
}
