package com.bydassistantng.shell

import android.content.Context
import com.bydassistantng.audio.ExteriorVolume
import com.bydassistantng.audio.LiveBroadcast
import com.bydassistantng.vehicle.DriveMode
import com.bydassistantng.vehicle.DriveModeOutcome
import com.bydassistantng.vehicle.DriveModeSwitch
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Optional

/** Lets the shell's Java screens reach the assistant's own car services (the drive mode switch). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ShellEntryPoint {
    fun driveModeSwitch(): Optional<DriveModeSwitch>
    fun liveBroadcast(): LiveBroadcast
}

object ShellBridge {
    fun interface Done {
        fun result(text: String)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Asks the car for a drive mode ("eco", "normal", "sport") and reports, in Arabic, what the car did. */
    @JvmStatic
    fun switchDriveMode(context: Context, word: String, done: Done) {
        val mode = DriveMode.from(word)
        if (mode == null) {
            done.result("وضع غير معروف")
            return
        }
        val switch = try {
            EntryPointAccessors.fromApplication(context.applicationContext, ShellEntryPoint::class.java)
                .driveModeSwitch().orElse(null)
        } catch (_: Exception) {
            null
        }
        if (switch == null) {
            done.result("هذه السيارة لا تتيح تغيير وضع القيادة من التطبيق")
            return
        }
        scope.launch {
            val text = when (val out = switch.switchTo(mode)) {
                is DriveModeOutcome.Changed -> "تم التبديل إلى ${out.now}"
                is DriveModeOutcome.Unchanged -> "لم تبدّل السيارة الوضع، الوضع الحالي ${out.current ?: "غير معروف"}"
                is DriveModeOutcome.Refused -> "لم يُرسل الطلب: ${out.reason}"
            }
            done.result(text)
        }
    }

    private fun live(context: Context): LiveBroadcast =
        EntryPointAccessors.fromApplication(context.applicationContext, ShellEntryPoint::class.java).liveBroadcast()

    /** Gets the exterior speaker ready in the background, so a later start is quick. */
    @JvmStatic
    fun broadcastPrepare(context: Context) {
        try { live(context).prepare() } catch (_: Exception) { }
    }

    /** Starts speaking through the car's exterior speaker: null when it started, otherwise why it could not, in Arabic. */
    @JvmStatic
    fun broadcastStart(context: Context): String? = try {
        when (live(context).start()) {
            null -> null
            LiveBroadcast.Refusal.NOT_ON_THIS_CAR -> "هذه السيارة لا تتيح مكبّر الصوت الخارجي، أو لم يُفعَّل بعد من إعدادات المساعد المتقدمة"
            LiveBroadcast.Refusal.NO_MIC_PERMISSION -> "اسمح للتطبيق باستخدام الميكروفون أولًا"
            LiveBroadcast.Refusal.BUSY -> "البث يعمل الآن"
        }
    } catch (e: Exception) {
        "تعذّر البدء: ${e.message}"
    }

    @JvmStatic
    fun broadcastStop(context: Context) {
        try { live(context).stop() } catch (_: Exception) { }
    }

    @JvmStatic
    fun broadcastActive(context: Context): Boolean = try { live(context).isBroadcasting } catch (_: Exception) { false }

    /** "low", "medium" or "high". */
    @JvmStatic
    fun broadcastLoudness(context: Context, word: String) {
        val level = ExteriorVolume.from(word) ?: return
        try { live(context).setLoudness(level) } catch (_: Exception) { }
    }
}
