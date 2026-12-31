package com.bydassistantng.features

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import com.bydassistantng.service.WheelKeyService
import com.bydassistantng.util.AdbHelper
import com.bydassistantng.util.AppLogger
import com.bydassistantng.util.WheelKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Climate control for cars that refuse the direct A/C commands (seen on a DiLink 2.1 unit): it opens the car's own climate
 * screen and presses the visible buttons. Used only after the car has refused the direct command, or for the step controls of
 * [ClimateScreenTool].
 *
 * Two ways to press, tried in this order:
 *  1. [ClimateAccessibilityService], when the system has it running.
 *  2. The app's own ADB shell link: read the screen (`uiautomator dump`), find the button by its id, `input tap` its centre.
 *     This is what was tried by hand on that DiLink 2.1 unit, and worked.
 *
 * Every step is logged, so that one log says where it stopped.
 */
object ClimateTapFallback {
    private const val TAG = "ClimateTapFallback"
    private const val AC_PKG = "com.byd.airconditioning"
    private const val DUMP_PATH = "/sdcard/byd_mosul_climate.xml"
    private const val STEP_GAP_MS = 350L

    private val lock = Mutex()

    /** Whether the accessibility service that presses the screen is running. */
    val isReady: Boolean get() = ClimateAccessibilityService.instance != null

    /** Whether the climate screen has a button for this setting and value. */
    fun covers(setting: String?, value: String?): Boolean = pressFor(setting, value) != null

    /** At a wake, on a car that is worked through its screen: puts the service back (the car's cleaner takes it off the list). */
    suspend fun ensureService(context: Context): Boolean = runningService(context) != null

    /** Where the step buttons were last found: reading the screen again for each press would be slow. */
    private val places = HashMap<String, Button>()

    /** What to press, and for the power button the state that is wanted (null: just press). */
    internal data class Press(val viewId: String, val times: Int = 1, val wantOn: Boolean? = null)

    /** A registry A/C setting and value as button presses; null for what the screen cannot do (a fan level or a temperature as a number). */
    internal fun pressFor(setting: String?, value: String?): Press? {
        val on = when (value?.trim()?.lowercase()) {
            "on", "1", "true" -> true
            "off", "0", "false" -> false
            else -> null
        } ?: return null
        return when (setting?.trim()?.lowercase()) {
            "power" -> Press("front_ac_power_id", wantOn = on)
            "compressor" -> Press("ac_compressor_id", wantOn = on)
            "frontdefrost" -> Press("front_defrost_id", wantOn = on)
            "reardefrost" -> Press("rear_defrost_id", wantOn = on)
            else -> null
        }
    }

    /** @return true when the control was pressed (or was already as wanted). */
    suspend fun run(context: Context, setting: String?, value: String?): Boolean {
        val press = pressFor(setting, value)
        if (press == null) {
            AppLogger.log(TAG, "no button on the climate screen for $setting=$value")
            return false
        }
        return perform(context, press)
    }

    internal suspend fun perform(context: Context, press: Press): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            val started = SystemClock.elapsedRealtime()
            val service = runningService(context)
            var done = false
            if (service != null) {
                done = pressWithService(context, service, press)
                AppLogger.log(TAG, "accessibility: ${press.viewId} x${press.times} -> $done")
            } else {
                AppLogger.log(TAG, "accessibility service is not running — using the ADB shell")
            }
            if (!done) {
                done = pressWithShell(context, press)
                AppLogger.log(TAG, "shell: ${press.viewId} x${press.times} -> $done")
            }
            AppLogger.log(TAG, "finished in ${SystemClock.elapsedRealtime() - started} ms -> $done")
            done
        }
    }

    // ── Accessibility ───────────────────────────────────────────────────────────────────────

    private suspend fun pressWithService(context: Context, service: ClimateAccessibilityService, press: Press): Boolean {
        val id = "$AC_PKG:id/${press.viewId}"
        val intent = context.packageManager.getLaunchIntentForPackage(AC_PKG)
        if (intent == null) {
            AppLogger.log(TAG, "the climate app has no launcher entry for this app")
            return false
        }
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { AppLogger.logError(TAG, "could not open the climate app", it); return false }
        val deadline = SystemClock.elapsedRealtime() + 3000
        while (!service.viewIdPresent(id)) {
            if (SystemClock.elapsedRealtime() >= deadline) {
                AppLogger.log(TAG, "the climate screen did not show ${press.viewId}")
                return false
            }
            delay(150)
        }
        delay(200)
        if (press.wantOn != null && service.isSelected(id) == press.wantOn) return true
        repeat(press.times) {
            if (!service.tapByViewId(id)) return false
            delay(STEP_GAP_MS)
        }
        return true
    }

    /** The service when it is running; switched on, or nudged when it is on the list but the system has not started it. */
    private suspend fun runningService(context: Context): ClimateAccessibilityService? {
        ClimateAccessibilityService.instance?.let { return it }
        if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
            AppLogger.log(TAG, "WRITE_SECURE_SETTINGS isn't held, so the service cannot be switched on")
            return null
        }
        val self = ComponentName(context, ClimateAccessibilityService::class.java)
        val resolver = context.contentResolver
        val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        return runCatching {
            // The other services on the list (the car's own, the wheel button's) are always kept.
            val listed = Settings.Secure.getString(resolver, key).orEmpty().split(':').filter { it.isNotBlank() }
            val others = listed.filter { ComponentName.unflattenFromString(it) != self }
            if (others.size != listed.size) {
                // On the list but not running: the system starts it again only when the list changes.
                AppLogger.log(TAG, "the service is on the list but not running — nudging it")
                Settings.Secure.putString(resolver, key, others.joinToString(":"))
                delay(300)
            }
            Settings.Secure.putString(resolver, key, (others + self.flattenToString()).joinToString(":"))
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            val deadline = SystemClock.elapsedRealtime() + 2000
            while (ClimateAccessibilityService.instance == null && SystemClock.elapsedRealtime() < deadline) delay(100)
            ClimateAccessibilityService.instance
        }.onFailure { AppLogger.logError(TAG, "could not switch the service on", it) }.getOrNull()
    }

    // ── ADB shell ───────────────────────────────────────────────────────────────────────────

    private suspend fun pressWithShell(context: Context, press: Press): Boolean {
        val adb = AdbHelper.connect(context, timeoutMs = 5_000L)
        if (adb == null) {
            AppLogger.log(TAG, "no ADB connection")
            return false
        }
        return try {
            adb.shell("monkey -p $AC_PKG -c android.intent.category.LAUNCHER 1")
            // A button whose state matters is always looked up; a step button stays where it was.
            var button: Button? = if (press.wantOn == null) places[press.viewId] else null
            if (button != null) delay(1000)
            var tries = 0
            while (button == null && tries < 3) {
                tries++
                delay(500)
                adb.shell("uiautomator dump $DUMP_PATH")
                button = findButton(adb.shell("cat $DUMP_PATH").output, press.viewId)
            }
            adb.shell("rm -f $DUMP_PATH")
            if (button == null) {
                AppLogger.log(TAG, "shell: ${press.viewId} was not found on the screen after $tries tries")
                return false
            }
            places[press.viewId] = button
            if (press.wantOn != null && button.selected == press.wantOn) return true
            repeat(press.times) {
                if (adb.shell("input tap ${button.x} ${button.y}").exitCode != 0) return false
                delay(STEP_GAP_MS)
            }
            true
        } catch (e: java.io.IOException) {
            AppLogger.logError(TAG, "the ADB shell failed", e)
            false
        } catch (e: IllegalStateException) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            AppLogger.logError(TAG, "the ADB connection closed", e)
            false
        } finally {
            runCatching { adb.close() }
            // Reading the screen makes Android pause the accessibility services: make sure the wheel button came back.
            if (WheelKeyService.instance == null) runCatching { WheelKeys.ensureServiceRunning(context) }
        }
    }

    internal data class Button(val x: Int, val y: Int, val selected: Boolean)

    private val BOUNDS = Regex("""bounds="\[(-?\d+),(-?\d+)]\[(-?\d+),(-?\d+)]"""")

    /** The button of the climate app with this id in a `uiautomator` dump: its centre and whether it is lit. */
    internal fun findButton(dump: String, viewId: String): Button? {
        val node = Regex("""<node [^>]*resource-id="${Regex.escape("$AC_PKG:id/$viewId")}"[^>]*>""").find(dump)?.value ?: return null
        val (left, top, right, bottom) = BOUNDS.find(node)?.destructured ?: return null
        val x1 = left.toInt()
        val y1 = top.toInt()
        val x2 = right.toInt()
        val y2 = bottom.toInt()
        if (x2 <= x1 || y2 <= y1) return null
        return Button((x1 + x2) / 2, (y1 + y2) / 2, "selected=\"true\"" in node)
    }
}
