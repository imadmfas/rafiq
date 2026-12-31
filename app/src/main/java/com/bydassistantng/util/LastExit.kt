package com.bydassistantng.util

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Says in the log why the app's process ended the last time: a crash, a kill by the car, memory, an update. */
object LastExit {
    fun log(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            val manager = context.getSystemService(ActivityManager::class.java) ?: return
            manager.getHistoricalProcessExitReasons(context.packageName, 0, 3).forEach { exit ->
                val at = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(exit.timestamp))
                AppLogger.log("LastExit", "$at ${name(exit.reason)} status=${exit.status} importance=${exit.importance} ${exit.description.orEmpty().take(200)}")
            }
            val crash = CrashLogger.logFile(context).takeIf { it.exists() }?.readText()?.trim()?.split("\n\n\n")?.lastOrNull()
            if (!crash.isNullOrBlank()) AppLogger.log("LastExit", "Last recorded crash: " + crash.lines().take(CRASH_LINES).joinToString(" | ") { it.trim() })
        } catch (e: Exception) {
            AppLogger.logError("LastExit", "Could not read why the app ended", e)
        }
    }

    private const val CRASH_LINES = 25

    private fun name(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_ANR -> "not responding"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        ApplicationExitInfo.REASON_SIGNALED -> "killed by a signal"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "stopped by request"
        ApplicationExitInfo.REASON_EXIT_SELF -> "ended itself"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission change"
        else -> "reason $reason"
    }
}
