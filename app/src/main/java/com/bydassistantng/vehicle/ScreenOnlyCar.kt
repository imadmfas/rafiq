package com.bydassistantng.vehicle

import com.bydassistantng.BuildConfig

/**
 * A car whose service refuses the climate commands to everyone but the car's own apps, the ADB shell included (a DiLink 2.1 unit,
 * Android 9: `ac.power` came back SECURITY_DENIED from the helper, 2026-12-30). There the car's own climate screen is the way, so
 * it is used at once, and the car is recognised by what it says of itself, without the helper: that needs ADB, which such a car
 * often does not offer.
 */
object ScreenOnlyCar {
    // Debug builds only: `adb shell setprop debug.bydassistant.dilink2 1` makes an emulator count as such a car.
    private const val DEBUG_PROPERTY = "debug.bydassistant.dilink2"
    private val DI_2 = Regex("^Di(Link)?[ _-]?2\\.", RegexOption.IGNORE_CASE)

    val isIt: Boolean by lazy {
        matches(HeadUnitProperties.read("ro.vehicle.type")) || (BuildConfig.DEBUG && HeadUnitProperties.read(DEBUG_PROPERTY) == "1")
    }

    internal fun matches(vehicleType: String?): Boolean = vehicleType != null && DI_2.containsMatchIn(vehicleType)
}
