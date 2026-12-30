package com.bydassistantng.features

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import com.bydassistantng.util.AppLogger
import kotlinx.coroutines.delay

/**
 * Last-resort climate control for cars that refuse the direct A/C API at the permission level
 * (DiLink 2.x: the BYDAUTO_AC_SET permission is signature-only, so the car answers SECURITY_DENIED).
 *
 * It does what a finger does, and what SmartBYD's own ClimateA11yService does on these cars: it opens
 * the car's built-in climate app (com.byd.airconditioning) and taps the real on-screen buttons through
 * [ClimateAccessibilityService]. No special permission, no car API — just the visible UI.
 *
 * Reached only from the dispatch path, and only after the direct command has already come back denied.
 */
object ClimateTapFallback {
    private const val TAG = "ClimateTapFallback"
    private const val AC_PKG = "com.byd.airconditioning"

    private fun id(name: String) = "$AC_PKG:id/$name"

    /** @return true when the requested control was carried out on the screen. */
    suspend fun run(context: Context, setting: String?, value: String?): Boolean {
        ensureServiceEnabled(context)
        val svc = awaitService(2500)
        if (svc == null) {
            AppLogger.log(TAG, "climate accessibility service not running yet — try again in a moment")
            return false
        }
        openClimate(context)
        val v = value?.trim()?.lowercase()
        val done = when (setting?.trim()?.lowercase()) {
            "power", "state", "ac", "on", "off" -> power(svc, v ?: setting)
            "defrost", "front_defrost", "defrost_front" -> tap(svc, "front_defrost_id")
            "rear_defrost", "defrost_rear" -> tap(svc, "rear_defrost_id")
            "wind", "fan", "wind_level", "wind_mode", "blower" -> fan(svc, v)
            "temperature", "temp", "temp_main" -> temp(svc, v)
            else -> false
        }
        AppLogger.log(TAG, "screen fallback setting=$setting value=$value -> $done")
        return done
    }

    private suspend fun power(svc: ClimateAccessibilityService, value: String?): Boolean {
        val power = id("front_ac_power_id")
        if (!awaitViewId(svc, power, 2500)) return false
        val wantOn = value != "off" && value != "0" && value != "false"
        val isOn = svc.isSelected(power)
        if (isOn == wantOn) {
            AppLogger.log(TAG, "AC already ${if (isOn) "on" else "off"} — nothing to tap")
            return true
        }
        return svc.tapByViewId(power)
    }

    private suspend fun fan(svc: ClimateAccessibilityService, value: String?): Boolean {
        val up = value in setOf("up", "more", "increase", "higher", "max", "maximum", "high", "raise")
        val down = value in setOf("down", "less", "decrease", "lower", "min", "minimum", "low")
        val target = when {
            up -> "wind_max_id"
            down -> "wind_min_id"
            else -> return false
        }
        if (!awaitViewId(svc, id(target), 2500)) return false
        return svc.tapByViewId(id(target))
    }

    private suspend fun temp(svc: ClimateAccessibilityService, value: String?): Boolean {
        val target = when (value) {
            "up", "more", "increase", "higher", "warmer", "raise" -> "main_arrow_plus_img"
            "down", "less", "decrease", "lower", "cooler" -> "main_arrow_minus_img"
            else -> return false   // a numeric target needs reading the current value; not handled here yet
        }
        if (!awaitViewId(svc, id(target), 2500)) return false
        return svc.tapByViewId(id(target))
    }

    private suspend fun tap(svc: ClimateAccessibilityService, viewId: String): Boolean {
        if (!awaitViewId(svc, id(viewId), 2500)) return false
        return svc.tapByViewId(id(viewId))
    }

    private fun openClimate(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(AC_PKG) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { AppLogger.logError(TAG, "could not open the climate app", it) }
    }

    private suspend fun awaitService(timeoutMs: Long): ClimateAccessibilityService? {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < end) {
            ClimateAccessibilityService.instance?.let { return it }
            delay(150)
        }
        return ClimateAccessibilityService.instance
    }

    private suspend fun awaitViewId(svc: ClimateAccessibilityService, viewId: String, timeoutMs: Long): Boolean {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < end) {
            if (svc.viewIdPresent(viewId)) return true
            delay(150)
        }
        return false
    }

    /**
     * Adds this service to the system's enabled-accessibility list using the WRITE_SECURE_SETTINGS the app
     * already holds for the wheel button — the same mechanism as [com.bydassistantng.util.WheelKeys]. The
     * head-unit's own status-bar service and any other app's service in the list are kept (appended, never
     * replaced).
     */
    private fun ensureServiceEnabled(context: Context) {
        if (ClimateAccessibilityService.instance != null) return
        if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
            AppLogger.log(TAG, "climate service is off and WRITE_SECURE_SETTINGS isn't held yet")
            return
        }
        val self = ComponentName(context, ClimateAccessibilityService::class.java).flattenToString()
        val resolver = context.contentResolver
        val current = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val already = current.split(':').any {
            ComponentName.unflattenFromString(it) == ComponentName.unflattenFromString(self)
        }
        if (already) return
        val updated = if (current.isBlank()) self else "$current:$self"
        runCatching {
            Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, updated)
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            AppLogger.log(TAG, "enabled the climate accessibility service for screen fallback")
        }.onFailure { AppLogger.logError(TAG, "could not enable the climate accessibility service", it) }
    }
}
