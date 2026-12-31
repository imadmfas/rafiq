package com.bydassistantng.shell

import android.content.Context
import android.os.SystemClock
import com.bydassistantng.data.PreferencesRepository
import com.bydassistantng.util.AdbHelper
import com.bydassistantng.util.AppLogger
import com.bydassistantng.vehicle.DrivingData
import com.bydassistantng.vehicle.ShellHelperVehicleController
import com.bydassistantng.vehicle.VehicleDispatchResult
import com.bydassistantng.vehicle.VehicleQuery
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CarFeedEntryPoint {
    fun shellHelper(): ShellHelperVehicleController
    fun preferences(): PreferencesRepository
}

/**
 * The car's readings for the screens, taken by the helper (the car refuses them to the app itself). [latest] never waits: it
 * returns the newest reading and keeps one reader going for as long as a screen goes on asking. Nothing is read while car
 * control is switched off, or after the car's "Allow USB debugging?" prompt was declined.
 */
object CarFeed {
    private const val TAG = "CarFeed"
    private const val WANTED_FOR_MS = 6_000L
    private const val FRESH_MS = 6_000L
    private const val MOVING_GAP_MS = 400L
    private const val STILL_GAP_MS = 1_000L
    private const val RETRY_MS = 30_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)

    private class Reading(val data: DrivingData, val readAt: Long, val clock: Long)

    @Volatile private var newest: Reading? = null
    @Volatile private var askedAt = 0L
    @Volatile private var pausedUntil = 0L
    private var lastLogged: String? = null

    /** The newest reading as the screens use it, or null when there is none less than a few seconds old. */
    @JvmStatic
    fun latest(context: Context): CarData.Snapshot? {
        askedAt = SystemClock.elapsedRealtime()
        if (askedAt >= pausedUntil && running.compareAndSet(false, true)) {
            val app = context.applicationContext
            scope.launch {
                try {
                    readWhileWanted(app)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    pausedUntil = SystemClock.elapsedRealtime() + RETRY_MS
                    AppLogger.logError(TAG, "Reading the car stopped", e)
                } finally {
                    running.set(false)
                }
            }
        }
        val reading = newest?.takeIf { SystemClock.elapsedRealtime() - it.readAt <= FRESH_MS }
        val data = LogReadings.complete(reading?.data, LogReadings.latest(context)) ?: return null
        return snapshot(data, reading?.clock ?: System.currentTimeMillis())
    }

    private suspend fun readWhileWanted(app: Context) {
        val entry = EntryPointAccessors.fromApplication(app, CarFeedEntryPoint::class.java)
        val helper = entry.shellHelper()
        while (SystemClock.elapsedRealtime() - askedAt < WANTED_FOR_MS) {
            if (AdbHelper.isRefused || !entry.preferences().vehicleControlEnabled.first()) {
                pausedUntil = SystemClock.elapsedRealtime() + RETRY_MS
                return
            }
            val answer = helper.query(VehicleQuery.DRIVING_DATA)
            val data = (answer as? VehicleDispatchResult.Success)?.note?.let { DrivingData.parse(it) }
            if (data == null) {
                AppLogger.log(TAG, "No readings from the car: $answer")
                pausedUntil = SystemClock.elapsedRealtime() + RETRY_MS
                return
            }
            newest = Reading(data, SystemClock.elapsedRealtime(), System.currentTimeMillis())
            // Logged when which readings there are changes, not each time a number does.
            val shape = "missing=${missing(data)} problems=${data.problems}"
            if (shape != lastLogged) {
                lastLogged = shape
                AppLogger.log(TAG, "Driving data: ${data.encode()} missing=${missing(data)}")
            }
            delay(if ((data.speed ?: 0.0) > 0.5) MOVING_GAP_MS else STILL_GAP_MS)
        }
    }

    private fun missing(d: DrivingData): String = listOf(
        "speed" to d.speed, "battery" to d.battery, "electricRange" to d.electricRange, "fuel" to d.fuel, "fuelRange" to d.fuelRange,
        "power" to d.powerKw, "gear" to d.gear, "odometer" to d.odometer, "driveMode" to d.driveMode,
    ).filter { it.second == null }.joinToString(",") { it.first }.ifEmpty { "none" }

    private fun snapshot(d: DrivingData, clock: Long) = CarData.Snapshot().apply {
        at = clock
        speed = d.speed
        soc = d.battery
        evRange = d.electricRange
        fuelRange = d.fuelRange
        fuelPct = d.fuel
        rpm = d.engineRpm
        powerKw = d.powerKw
        lvVolt = d.lowVoltage
        odo = d.odometer
        instCons = d.fuelUse
        outTemp = d.outside
        gear = d.gear
        driveMode = d.driveMode
    }
}
