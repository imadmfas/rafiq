package com.bydassistantng.vehicle

import android.content.Context
import com.bydassistantng.features.ClimateTapFallback
import com.bydassistantng.gemini.GeminiFunctionCall
import com.bydassistantng.gemini.GeminiFunctionDeclaration
import com.bydassistantng.gemini.GeminiSchema
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * "Warmer" and "more fan" on a car whose temperature command is not available (seen on a DiLink 2.1 unit, where the registry
 * withholds `ac.temperature`): presses the arrows of the car's own climate screen. That screen draws its temperature as a
 * picture, so it cannot be read, and only steps are offered, never "set it to 22".
 */
object ClimateScreenTool {
    const val FUNCTION_NAME = "climate_step"
    private const val MAX_STEPS = 5

    private val buttons = mapOf(
        "warmer" to "main_arrow_plus_img",
        "cooler" to "main_arrow_minus_img",
        "fan_up" to "wind_max_id",
        "fan_down" to "wind_min_id",
    )

    /** Offered only where the car's own temperature command is not. */
    fun isNeeded(): Boolean = ScreenOnlyCar.isIt || "ac.temperature" in VehicleCommandRegistry.unavailable

    val declaration = GeminiFunctionDeclaration(
        name = FUNCTION_NAME,
        description = "Make the car's air warmer or cooler, or its fan stronger or weaker, step by step. This car cannot be set to " +
            "an exact temperature or fan level and cannot be asked what they are now: if the user names a number, say so and " +
            "offer to go up or down.",
        parameters = GeminiSchema(
            type = "OBJECT",
            properties = mapOf(
                "action" to GeminiSchema(type = "STRING", enum = buttons.keys.toList(), description = "What to change."),
                "steps" to GeminiSchema(type = "INTEGER", description = "How many steps, 1 to $MAX_STEPS; 1 unless the user says more."),
            ),
            required = listOf("action"),
        ),
    )

    internal fun pressFor(action: String?, steps: String?): ClimateTapFallback.Press? {
        val button = buttons[action?.trim()?.lowercase()] ?: return null
        val times = steps?.trim()?.toDoubleOrNull()?.toInt() ?: 1
        return ClimateTapFallback.Press(button, times.coerceIn(1, MAX_STEPS))
    }

    suspend fun handle(context: Context, call: GeminiFunctionCall): JsonObject {
        fun arg(name: String) = (call.args[name] as? JsonPrimitive)?.content
        val press = pressFor(arg("action"), arg("steps")) ?: return buildJsonObject {
            put("status", "error")
            put("error", "INVALID_ARGUMENT")
            put("detail", "Use one of: ${buttons.keys.joinToString(", ")}.")
        }
        val pressed = ClimateTapFallback.perform(context, press)
        return buildJsonObject {
            put("status", if (pressed) "ok" else "error")
            if (pressed) {
                put("note", "The button was pressed ${press.times} time(s). The car does not report the result.")
            } else {
                put("error", if (ClimateTapFallback.isReady) "INVOCATION_FAILED" else "CLIMATE_SERVICE_OFF")
                put("detail", "The car's climate screen could not be operated.")
            }
        }
    }
}
