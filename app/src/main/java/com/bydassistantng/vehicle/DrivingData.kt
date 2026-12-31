package com.bydassistantng.vehicle

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

/**
 * What the car says of itself while driving, for the dashboard and the assistant: read by the helper, because the car refuses
 * these readings to an ordinary app. A reading the car did not give is null. [problems] says, for the log only, which of the
 * car's device classes could not be used and why.
 */
@Serializable
data class DrivingData(
    val speed: Double? = null,
    val battery: Double? = null,
    val electricRange: Double? = null,
    val fuelRange: Double? = null,
    val fuel: Double? = null,
    val engineRpm: Double? = null,
    val powerKw: Double? = null,
    val lowVoltage: Double? = null,
    val odometer: Double? = null,
    val fuelUse: Double? = null,
    val outside: Double? = null,
    val gear: Int? = null,
    val driveMode: String? = null,
    val problems: String? = null,
) {
    fun encode(): String = json.encodeToString(serializer(), this)

    /** The answer for the assistant: only what the car reported, with its unit in the name. */
    fun report(): JsonObject {
        val body = buildJsonObject {
            speed?.let { put("speed_kmh", it.roundToInt()) }
            battery?.let { put("battery_percent", it.roundToInt()) }
            electricRange?.let { put("electric_range_km", it.roundToInt()) }
            fuel?.let { put("fuel_percent", it.roundToInt()) }
            fuelRange?.let { put("fuel_range_km", it.roundToInt()) }
            odometer?.let { put("odometer_km", it.roundToInt()) }
            fuelUse?.let { put("fuel_use_litres_per_100km", it) }
            engineRpm?.let { put("engine_rpm", it.roundToInt()) }
            powerKw?.let { put("power_kw", it.roundToInt()) }
            lowVoltage?.let { put("low_voltage_battery_volts", it) }
            GEARS[gear]?.let { put("gear", it) }
            driveMode?.let { put("drive_mode", it) }
        }
        return buildJsonObject {
            if (body.isEmpty()) {
                put("status", "error")
                put("error", "NOT_AVAILABLE")
                put("detail", "The car did not report any driving data.")
            } else {
                put("status", "ok")
                body.forEach { (key, value) -> put(key, value) }
                put("note", "Anything asked for that is not listed here was not reported by the car.")
            }
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val GEARS = mapOf(1 to "P", 2 to "R", 3 to "N", 4 to "D")

        fun parse(text: String): DrivingData? = try {
            json.decodeFromString(serializer(), text)
        } catch (_: Exception) {
            null
        }

        /** Device types whose readings may be looked at for the log, by the group their names are in. */
        private val LOOKED_AT = mapOf("Energy" to 1006, "Instrument" to 1007, "Statistic" to 1014, "Power" to 1005)
        private val WORDS = Regex("SOC|ELEC_PERCENT|MILEAGE|DRIVING_RANGE|FUEL_PERCENT|REMAIN|GEAR|VOLTAGE|_POWER_VALUE|CURRENT_SPEED")
        private const val MAX_NAMES = 60

        /**
         * For the log: the states of the car's own table that look like driving data, with their raw numbers, so that a reading the
         * device classes refuse can later be taken from the car's service. Only reads.
         */
        internal fun scan(table: Map<String, Int>, read: (deviceType: Int, id: Int) -> Int?): String? =
            table.entries.asSequence()
                .filter { (name, _) -> !name.endsWith("_SET") && !name.endsWith("_hal_only") && WORDS.containsMatchIn(name.substringAfter('.')) }
                .mapNotNull { (name, id) -> LOOKED_AT[name.substringBefore('.', "")]?.let { type -> Triple(name, type, id) } }
                .sortedBy { it.first }
                .mapNotNull { (name, type, id) -> read(type, id)?.takeIf { it != 65535 && it >= 0 }?.let { "$name:$it" } }
                .take(MAX_NAMES)
                .toList()
                .takeIf { it.isNotEmpty() }
                ?.joinToString(",")
    }
}
