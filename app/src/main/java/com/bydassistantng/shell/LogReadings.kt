package com.bydassistantng.shell

import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import com.bydassistantng.util.AppLogger
import com.bydassistantng.vehicle.DrivingData
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The car's readings from the system log, for a car that refuses them to the app and has no ADB for the helper: BYD's device
 * classes write each value they hand to the car's own screens there ("getElecPercentageValue value is: 81.0"). Works only where the
 * owner has given the app READ_LOGS (the phone app does it over a cable); nothing but those classes' lines is asked for or kept.
 */
object LogReadings {
    private const val TAG = "LogReadings"
    private const val PERMISSION = "android.permission.READ_LOGS"
    private const val WANTED_FOR_MS = 15_000L
    private const val LIVE_MS = 10_000L // speed and gear
    private const val SLOW_MS = 15 * 60_000L // the battery, the ranges and the fuel
    private val TAGS = listOf("BYDAutoStatisticDevice", "BYDAutoSpeedDevice", "BYDAutoGearboxDevice")

    /** What a line may say: the getter, the values that make sense, and how long one is believed. */
    private class Kind(val range: ClosedFloatingPointRange<Double>, val lifeMs: Long)

    private val KINDS = mapOf(
        "getCurrentSpeed" to Kind(0.0..300.0, LIVE_MS),
        "getGearboxAutoModeType" to Kind(1.0..4.0, LIVE_MS),
        "getElecPercentageValue" to Kind(0.0..100.0, SLOW_MS),
        "getElecDrivingRangeValue" to Kind(0.0..999.0, SLOW_MS),
        "getFuelPercentageValue" to Kind(0.0..100.0, SLOW_MS),
        "getFuelDrivingRangeValue" to Kind(0.0..2000.0, SLOW_MS),
    )

    internal class Line(val getter: String, val value: Double, val atSeconds: Double)

    private class Value(val value: Double, val at: Long)

    private val values = ConcurrentHashMap<String, Value>()
    private val running = AtomicBoolean(false)
    @Volatile private var askedAt = 0L
    @Volatile private var told = ""

    @JvmStatic
    fun allowed(c: Context): Boolean = c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    // `logcat -v epoch`:  "  1767199054.265  3120  3121 D BYDAutoStatisticDevice: getElecPercentageValue value is: 81.0"
    private val LINE = Regex("""^\s*(\d+\.\d+)\s+\d+\s+\d+\s+\w\s+(BYDAuto\w+)\s*:\s*(\w+)\b.*?\bis:?\s*(-?\d+(?:\.\d+)?)\s*$""")

    internal fun parse(line: String): Line? {
        val m = LINE.find(line) ?: return null
        val (at, tag, getter, number) = m.destructured
        val kind = KINDS[getter] ?: return null
        val value = number.toDoubleOrNull() ?: return null
        return if (tag in TAGS && value in kind.range) Line(getter, value, at.toDouble()) else null
    }

    /** What is known now, or null. Never waits; reading goes on for as long as somebody keeps asking. */
    @JvmStatic
    fun latest(context: Context): DrivingData? {
        if (!allowed(context)) return null
        askedAt = SystemClock.elapsedRealtime()
        if (running.compareAndSet(false, true)) Thread({ follow() }, "log-readings").apply { isDaemon = true }.start()
        fun of(getter: String): Double? = values[getter]?.takeIf { askedAt - it.at <= KINDS.getValue(getter).lifeMs }?.value
        val d = DrivingData(
            speed = of("getCurrentSpeed"),
            battery = of("getElecPercentageValue"),
            electricRange = of("getElecDrivingRangeValue"),
            fuel = of("getFuelPercentageValue"),
            fuelRange = of("getFuelDrivingRangeValue"),
            gear = of("getGearboxAutoModeType")?.toInt(),
        )
        return d.takeIf { it != DrivingData() }
    }

    private fun follow() {
        var process: Process? = null
        try {
            process = ProcessBuilder(listOf("logcat", "-v", "epoch", "-T", "4000") + TAGS.map { "$it:D" } + "*:S").redirectErrorStream(true).start()
            val p = process
            // Reading blocks while the car is silent, so the end is watched from the side.
            Thread({
                while (SystemClock.elapsedRealtime() - askedAt < WANTED_FOR_MS) Thread.sleep(1000)
                p.destroy()
            }, "log-readings-end").apply { isDaemon = true }.start()
            p.inputStream.bufferedReader().forEachLine { text ->
                val line = parse(text) ?: return@forEachLine
                val age = (System.currentTimeMillis() - (line.atSeconds * 1000).toLong()).coerceAtLeast(0)
                values[line.getter] = Value(line.value, SystemClock.elapsedRealtime() - age)
                val known = values.keys.sorted().joinToString(",")
                if (known != told) {
                    told = known
                    AppLogger.log(TAG, "the system log gives: $known")
                }
            }
        } catch (e: java.io.IOException) {
            if (SystemClock.elapsedRealtime() - askedAt < WANTED_FOR_MS) AppLogger.logError(TAG, "the system log could not be read", e)
        } finally {
            process?.destroy()
            running.set(false)
        }
    }

    /** [car]'s readings, with what it lacks taken from the log. */
    internal fun complete(car: DrivingData?, log: DrivingData?): DrivingData? = when {
        car == null -> log
        log == null -> car
        else -> car.copy(
            speed = car.speed ?: log.speed, battery = car.battery ?: log.battery, electricRange = car.electricRange ?: log.electricRange,
            fuel = car.fuel ?: log.fuel, fuelRange = car.fuelRange ?: log.fuelRange, gear = car.gear ?: log.gear,
        )
    }
}
