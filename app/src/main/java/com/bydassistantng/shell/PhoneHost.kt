package com.bydassistantng.shell

import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import android.view.KeyEvent
import com.bydassistantng.data.PreferencesRepository
import com.bydassistantng.gemini.GeminiFunctionCall
import com.bydassistantng.gemini.VehicleFunctionDispatcher
import com.bydassistantng.navigation.CarLocation
import com.bydassistantng.navigation.CarLocationResult
import com.bydassistantng.offline.LocalAssistant
import com.bydassistantng.util.AppLogger
import com.bydassistantng.vehicle.ShellHelperVehicleController
import com.bydassistantng.vehicle.VehicleDispatchResult
import com.bydassistantng.vehicle.VehicleQuery
import com.imadbyd.link.CarServer
import com.imadbyd.link.Lan
import com.imadbyd.link.Pairing
import com.imadbyd.link.Relay
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.json.JSONObject
import java.util.concurrent.Executors

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PhoneHostEntryPoint {
    fun car(): ShellHelperVehicleController
    fun preferences(): PreferencesRepository
    fun assistant(): LocalAssistant
}

/**
 * The car's end of the phone app: gives the car its own key (the QR code), answers paired phones over the car's Wi-Fi and, when the
 * owner leaves it on, over the internet, and does what they ask through the very functions the assistant uses. Windows, the
 * sunshade and the trunk move only while the car says it is parked.
 */
object PhoneHost {
    private const val TAG = "PhoneHost"
    private const val FILE = "phone_link" // on its own, so that a backup of the settings never carries the key to another car

    private val workers = Executors.newFixedThreadPool(4)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lan: Lan.Host? = null
    private var relay: Relay? = null
    private var watcher: ConnectivityManager.NetworkCallback? = null

    private fun file(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    @JvmStatic
    @Synchronized
    fun pairing(c: Context): Pairing {
        val saved = file(c).getString("key", null)
        val key = if (saved != null) Pairing.unhex(saved) else Pairing.newKey().also { file(c).edit().putString("key", Pairing.hex(it)).apply() }
        return Pairing(key, file(c).getString("name", null) ?: "سيارتي BYD", PhoneLink.address() ?: "")
    }

    @JvmStatic
    fun setName(c: Context, name: String) = file(c).edit().putString("name", name.trim().take(40)).apply()

    /** A new key: every phone paired so far is cut off. */
    @JvmStatic
    fun resetKey(c: Context) {
        file(c).edit().remove("key").remove("phones").apply()
        if (lan != null) {
            stop(c)
            start(c)
        }
    }

    /** "model|last seen" of the phones that have asked anything. */
    @JvmStatic
    fun phones(c: Context): List<String> = try {
        val all = JSONObject(file(c).getString("phones", "{}")!!)
        all.keys().asSequence().map { all.getString(it) }.sortedByDescending { it.substringAfterLast('|') }.toList()
    } catch (_: Exception) {
        emptyList()
    }

    /** How many of the internet relays the car is connected to. */
    @JvmStatic
    fun relays(): Int = relay?.connected() ?: 0

    @JvmStatic
    @Synchronized
    fun start(context: Context) {
        if (lan != null) return
        val c = context.applicationContext
        val pairing = pairing(c)
        val server = CarServer(pairing.key) { request, internet -> handle(c, request, internet) }
        lan = Lan.Host(pairing.id(), server).also { host ->
            runCatching { host.start() }.onFailure { AppLogger.logError(TAG, "The Wi-Fi side did not start", it) }
        }
        if (Ui.prefs(c).getBoolean("phone_internet", true)) {
            val r = Relay().log { AppLogger.log(TAG, it) }
            r.start(Relay.PUBLIC, Relay.toCar(pairing.id())) { message ->
                workers.execute { server.answer(message, true)?.let { r.publish(Relay.toPhone(pairing.id(), it.phone), it.message) } }
            }
            relay = r
        }
        watcher = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { relay?.hurry() }
        }.also { w -> runCatching { c.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(w) } }
        AppLogger.log(TAG, "Ready for phones (internet: ${relay != null})")
    }

    @JvmStatic
    @Synchronized
    fun stop(context: Context) {
        watcher?.let { w -> runCatching { context.applicationContext.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(w) } }
        watcher = null
        lan?.stop()
        lan = null
        relay?.stop()
        relay = null
    }

    // ------------------------------------------------------------------ answering

    private fun handle(c: Context, q: JSONObject, internet: Boolean): JSONObject = runBlocking {
        val what = q.optString("c")
        remember(c, q.optString("p"), q.optString("m"))
        if (what != "status") AppLogger.log(TAG, "${if (internet) "internet" else "wifi"}: $what ${q.optString("f")}.${q.optString("s")}=${q.optString("v")}")
        when (what) {
            "status" -> status(c)
            "set" -> set(c, q.optString("f"), q.optString("s"), q.optString("v"), internet)
            "order" -> {
                val text = q.optString("v").take(200)
                val said = entry(c).assistant().order(text) { refusal(c, it, internet) }
                answer(said.first, said.second)
            }
            "say" -> {
                val text = q.optString("v").trim().take(200)
                if (text.isNotEmpty()) scope.launch { entry(c).assistant().speak(text) }
                answer(text.isNotEmpty(), "وصلت الرسالة، وتُقرأ الآن في السيارة")
            }
            "media" -> media(c, q.optString("v"))
            else -> answer(false, "هذا الأمر غير معروف في نسخة السيارة، حدّث التطبيق في السيارة")
        }
    }

    private fun entry(c: Context) = EntryPointAccessors.fromApplication(c, PhoneHostEntryPoint::class.java)

    private fun answer(ok: Boolean, say: String) = JSONObject().put("ok", ok).put("say", say)

    /** What a phone may set: the function and its setting. */
    private val allowed = setOf(
        "ac.power", "ac.temperature", "ac.fan", "ac.compressor", "ac.frontDefrost", "ac.rearDefrost", "ac.airSource",
        "window.driver", "window.passenger", "window.rearLeft", "window.rearRight", "sunshade.percent", "trunk.",
        "cabin.light", "ambient.color", "ambient.brightness",
        "seat.driver.heating", "seat.driver.ventilation", "seat.passenger.heating", "seat.passenger.ventilation",
    )

    private val moving = setOf("window", "sunshade", "trunk")

    private suspend fun set(c: Context, f: String, s: String, v: String, internet: Boolean): JSONObject {
        // "window.all": one press for the four of them.
        val settings = if (f == "window" && s == "all") listOf("driver", "passenger", "rearLeft", "rearRight") else listOf(s)
        if (settings.any { "$f.$it" !in allowed }) return answer(false, "هذا الأمر غير متاح من الهاتف")
        refusal(c, f, internet)?.let { return answer(false, it) }
        val e = entry(c)
        VehicleFunctionDispatcher.newUserTurn()
        var last: JsonObject? = null
        var worked = 0
        for (one in settings) {
            val r = VehicleFunctionDispatcher.dispatch(
                GeminiFunctionCall(f, buildJsonObject {
                    if (one.isNotEmpty()) put("setting", one)
                    put("value", v)
                }),
                e.preferences().vehicleControlEnabled.first(), e.car(), c,
            ) { }
            last = r
            if ((r["status"] as? JsonPrimitive)?.content == "ok") worked++
        }
        AppLogger.log(TAG, "$f.$s=$v -> $worked/${settings.size} $last")
        if (worked == settings.size) return answer(true, "تم")
        if (worked > 0) return answer(true, "نُفّذ جزء من الأمر فقط")
        return answer(false, when ((last?.get("error") as? JsonPrimitive)?.content) {
            "CLIMATE_SERVICE_OFF" -> "خدمة المكيف مطفأة في السيارة. فعّلها من هذا التطبيق: ⋮ ← تفعيل السيارة بالكابل"
            "SECURITY_DENIED" -> "السيارة لا تسمح للتطبيق بهذا الأمر"
            "HELPER_UNAVAILABLE" -> "التطبيق في السيارة لا يصل إلى أوامرها، تأكد من تفعيل ADB"
            "NOT_AVAILABLE_ON_THIS_CAR", "INVALID_ARGUMENT" -> "هذا الأمر غير متوفر في هذه السيارة"
            else -> "لم تنفّذ السيارة الأمر"
        })
    }

    /** Why [function] may not be done from a phone now; null when it may. */
    private suspend fun refusal(c: Context, function: String, internet: Boolean): String? {
        val moves = function in moving
        if (!moves && function != "ambient" && function != "app" && function != "drive_mode") return null
        if (function == "drive_mode") return "وضع القيادة يتغير من داخل السيارة فقط"
        if (moves && internet && !Ui.prefs(c).getBoolean("phone_moving_internet", true)) return "تحريك الشبابيك والصندوق عبر الإنترنت مطفأ في السيارة"
        // Parked by the car's own word; no word is not a yes.
        var now = CarData.read(c)
        var tries = 0
        while (now.gear == null && tries++ < 12) {
            kotlinx.coroutines.delay(250)
            now = CarData.read(c)
        }
        val parked = now.gear == 1 && (now.speed ?: 0.0) < 1
        return if (parked) null else if (now.gear == null) "لم تؤكد السيارة أنها متوقفة، فلم يُرسل الأمر" else "هذا الأمر يعمل والسيارة على وضع الوقوف P فقط"
    }

    @Volatile private var climate = ""
    @Volatile private var climateAt = 0L
    @Volatile private var place: JSONObject? = null
    @Volatile private var placeAt = 0L

    private suspend fun status(c: Context): JSONObject {
        var s = CarData.read(c)
        // The first question wakes the reader: give it a moment.
        var tries = 0
        while (!CarData.anyLive(s) && tries++ < 8) {
            kotlinx.coroutines.delay(250)
            s = CarData.read(c)
        }
        val clock = SystemClock.elapsedRealtime()
        if (CarData.anyLive(s) && clock - climateAt > 8_000) {
            climateAt = clock
            climate = (entry(c).car().query(VehicleQuery.CLIMATE_SET) as? VehicleDispatchResult.Success)?.note.orEmpty()
        }
        val share = Ui.prefs(c).getBoolean("phone_location", true)
        if (share && clock - placeAt > 60_000 || placeAt == 0L) {
            placeAt = clock
            if (share) scope.launch {
                (CarLocation.now(c, entry(c).car()) as? CarLocationResult.Found)?.position?.let {
                    place = JSONObject().put("lat", it.latitude).put("lon", it.longitude).put("at", System.currentTimeMillis() - it.ageMs)
                }
            }
        }
        val o = JSONObject().put("ok", true).put("at", System.currentTimeMillis()).put("name", pairing(c).name)
        fun number(k: String, v: Double?) { if (v != null) o.put(k, Math.round(v * 10) / 10.0) }
        number("speed", s.speed)
        number("soc", s.soc)
        number("ev", s.evRange)
        number("fuel", s.fuelPct)
        number("fuelRange", s.fuelRange)
        number("odo", s.odo)
        number("out", s.outTemp)
        number("volt", s.lvVolt)
        o.put("gear", s.gearLetter())
        s.driveMode?.let { o.put("mode", it) }
        climate.split(',').let { p ->
            p.getOrNull(0)?.toIntOrNull()?.let { o.put("temp", it) }
            p.getOrNull(1)?.toIntOrNull()?.let { o.put("fan", it) }
        }
        if (share) place?.let { o.put("place", it) }
        return o
    }

    private fun media(c: Context, what: String): JSONObject {
        val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val key = when (what) {
            "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "up", "down" -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (what == "up") AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                return answer(true, "تم")
            }
            else -> return answer(false, "أمر غير معروف")
        }
        val t = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, key, 0))
        return answer(true, "تم")
    }

    @Synchronized
    private fun remember(c: Context, phone: String, model: String) {
        val all = runCatching { JSONObject(file(c).getString("phones", "{}")!!) }.getOrDefault(JSONObject())
        val before = all.optString(phone).substringAfterLast('|').toLongOrNull() ?: 0
        if (System.currentTimeMillis() - before < 60_000) return
        if (before == 0L) AppLogger.log(TAG, "A new phone is paired: ${model.take(40)}")
        all.put(phone, model.take(40).replace('|', ' ') + "|" + System.currentTimeMillis())
        file(c).edit().putString("phones", all.toString()).apply()
    }
}
