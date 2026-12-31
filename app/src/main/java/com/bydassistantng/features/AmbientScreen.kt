package com.bydassistantng.features

import android.content.Context
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.view.Display
import com.bydassistantng.util.AdbHelper
import com.bydassistantng.util.AppLogger
import com.bydassistantng.vehicle.VehicleController
import com.bydassistantng.vehicle.VehicleDispatchResult
import com.bydassistantng.vehicle.VehicleQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The ambient light's colour and brightness on a car that refuses the typed setter to this app (a DiLink 5.0 car, 2026-12-31):
 * the car's own ambient light page is opened, the colour strip or the brightness bar is touched where a finger would, the car is
 * asked what it is set to now, and what was on the screen before comes back.
 *
 * Where to touch, and which colour is where, was measured from that car's own log while its owner used the page: its strip has 31
 * colours (not the 127 of the typed setter's documentation), evenly spaced. Nothing is touched unless the page has said in the
 * system log that it is showing, and only on a screen of the size it was measured on.
 */
object AmbientScreen {
    private const val TAG = "AmbientScreen"
    private const val PAGE = "mycar://byd.car.ambientlight"
    private const val PAGE_PACKAGE = "com.byd.mycar"
    private const val PAGE_LOG_TAG = "AmbientLightView3D"
    private const val WIDTH = 1920
    private const val HEIGHT = 1080
    private const val STRIP_Y = 893
    private const val BAR_Y = 783

    /** The registry's colour names on this strip, 1..31. */
    internal val COLOURS = mapOf(
        "magenta" to 1, "purple" to 2, "dark_blue" to 3, "blue" to 4, "sky_blue" to 6, "cyan" to 8, "mint" to 12,
        "green" to 14, "light_green" to 15, "lime" to 16, "warm_white" to 18, "yellow" to 21, "gold" to 22, "amber" to 23,
        "orange" to 24, "deep_orange" to 25, "red" to 26, "crimson" to 27, "pink" to 28, "coral" to 28, "cold_white" to 29, "ice_blue" to 31,
    )

    /** The middle of each brightness level on the bar, 1..6. */
    private val LEVELS = intArrayOf(715, 795, 903, 1000, 1095, 1300)

    /** The middle of a colour on the strip: the line that every touch in the log lies within half a colour of. */
    internal fun stripX(colour: Int): Int = 711 + Math.round((colour - 1) * 16.6f)

    internal data class Touch(val fromX: Int, val x: Int, val y: Int, val colour: Int? = null, val level: Int? = null)

    internal fun touchFor(setting: String?, value: String?): Touch? = when (setting) {
        "color" -> COLOURS[value?.trim()?.lowercase()]?.let { Touch(stripX(it), stripX(it), STRIP_Y, colour = it) }
        // A short slide, as the bar is used; it ends on the level.
        "brightness" -> value?.trim()?.toIntOrNull()?.takeIf { it in 1..6 }?.let { Touch(LEVELS[it - 1] + if (it == 1) 60 else -60, LEVELS[it - 1], BAR_Y, level = it) }
        else -> null
    }

    private val lock = Mutex()

    /** @return true when the car reports the colour or the level that was asked for. */
    suspend fun run(context: Context, car: VehicleController, setting: String?, value: String?): Boolean {
        val touch = touchFor(setting, value) ?: return false
        val size = Point().also { @Suppress("DEPRECATION") context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(it) }
        if (size.x != WIDTH || size.y != HEIGHT) {
            AppLogger.log(TAG, "not used on a ${size.x}x${size.y} screen")
            return false
        }
        return lock.withLock { withContext(Dispatchers.IO) { work(context, car, touch) } }
    }

    private suspend fun work(context: Context, car: VehicleController, touch: Touch): Boolean {
        val started = SystemClock.elapsedRealtime()
        val adb = AdbHelper.connect(context, timeoutMs = 5_000L)
        if (adb == null) {
            AppLogger.log(TAG, "no ADB connection")
            return false
        }
        var before: String? = null
        var opened = false
        try {
            fun top() = topPackage(adb.shell("dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'").output)
            before = top()
            // The page writes its log line when it opens, so an open one is left first.
            if (before == PAGE_PACKAGE) adb.shell("input keyevent 3").also { delay(400) }
            val since = adb.shell("date +'%m-%d %H:%M:%S.000'").output.trim()
            val said = adb.shell("am start -a android.intent.action.CAR -c android.intent.category.DEFAULT -d '$PAGE' -n $PAGE_PACKAGE/.activity.EntryActivity 2>&1").output.trim()
            if ("Error" in said || "Exception" in said || "Denial" in said) {
                AppLogger.log(TAG, "the page did not open: ${said.take(300)}")
                return false
            }
            opened = true
            val deadline = SystemClock.elapsedRealtime() + 5_000
            while (adb.shell("logcat -d -T '$since' -s $PAGE_LOG_TAG:V").output.let { "setCarModel" !in it } || top() != PAGE_PACKAGE) {
                if (SystemClock.elapsedRealtime() > deadline) {
                    AppLogger.log(TAG, "the page did not show itself; nothing was touched")
                    return false
                }
                delay(200)
            }
            delay(500)
            adb.shell("input swipe ${touch.fromX} ${touch.y} ${touch.x} ${touch.y} ${if (touch.fromX == touch.x) 120 else 350}")
            var now = ""
            var done = false
            for (attempt in 1..6) {
                delay(250)
                now = (car.query(VehicleQuery.AMBIENT) as? VehicleDispatchResult.Success)?.note.orEmpty()
                done = matches(now, touch)
                if (done) break
            }
            AppLogger.log(TAG, "touched ${touch.x},${touch.y} for colour=${touch.colour} level=${touch.level}; the car now has $now -> $done")
            return done
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.logError(TAG, "could not work the ambient light page", e)
            return false
        } finally {
            runCatching { if (opened) adb.shell(backTo(before)) }
            runCatching { adb.close() }
            AppLogger.log(TAG, "finished in ${SystemClock.elapsedRealtime() - started} ms, back to $before")
        }
    }

    /** `colour,brightness` as the car reports them; the colour beside the one asked for counts, a level has to be the one. */
    internal fun matches(now: String, touch: Touch): Boolean {
        val parts = now.split(',').map { it.toIntOrNull() }
        touch.colour?.let { want -> return parts.getOrNull(0)?.let { kotlin.math.abs(it - want) <= 1 } ?: false }
        return touch.level != null && parts.getOrNull(1) == touch.level
    }

    internal fun topPackage(line: String): String? = Regex("""([A-Za-z][\w.]+)/[\w.$]+""").find(line)?.groupValues?.get(1)

    /** Brings what was on the screen back: that app, or the home screen. */
    internal fun backTo(app: String?): String =
        if (app == null || app == PAGE_PACKAGE || "launcher" in app) "input keyevent 3"
        else "monkey -p $app -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || input keyevent 3"
}
