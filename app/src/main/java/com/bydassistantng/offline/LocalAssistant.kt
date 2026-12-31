package com.bydassistantng.offline

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import com.bydassistantng.apps.AppLauncherTool
import com.bydassistantng.audio.Earcon
import com.bydassistantng.audio.Earcons
import com.bydassistantng.audio.SpeechEndpointer
import com.bydassistantng.audio.pcm16Rms
import com.bydassistantng.data.AssistantLanguage
import com.bydassistantng.data.PreferencesRepository
import com.bydassistantng.gemini.GeminiFunctionCall
import com.bydassistantng.gemini.TurnStatus
import com.bydassistantng.gemini.VehicleFunctionDispatcher
import com.bydassistantng.util.AppLogger
import com.bydassistantng.vehicle.ClimateScreenTool
import com.bydassistantng.vehicle.DriveMode
import com.bydassistantng.vehicle.DriveModeOutcome
import com.bydassistantng.vehicle.DriveModeSwitch
import com.bydassistantng.vehicle.ShellHelperVehicleController
import com.bydassistantng.vehicle.VehicleDispatchResult
import com.bydassistantng.vehicle.VehicleQuery
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.Optional
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LocalAssistant"
private const val SAMPLE_RATE = 16_000
private const val CHUNK_MS = 50
private const val MAX_SPEECH_MS = 12_000
private const val FIRST_WAIT_MS = 6_000
private const val NEXT_WAIT_MS = 4_000
private const val SILENCE_END_MS = 700
private const val MAX_MISSES = 2

/**
 * The assistant that needs neither internet nor a key: hears with [OfflineSpeech], understands with [CommandParser], and does things
 * through the very functions the online assistant calls, so the same checks stand in front of the car. A press starts it; it goes on
 * listening after each answer until nobody says anything, "شكرا", or another press.
 */
@Singleton
class LocalAssistant @Inject constructor(
    @ApplicationContext private val context: Context,
    private val speech: OfflineSpeech,
    private val earcons: Earcons,
    private val preferences: PreferencesRepository,
    private val car: ShellHelperVehicleController,
    private val driveModes: Optional<DriveModeSwitch>,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    init {
        scope.launch { preferences.offlineAssistant.collect { inUse = it } }
        scope.launch { preferences.femaleVoice.collect { speech.female = it } }
    }

    val active: Boolean get() = job?.isActive == true

    fun warmUp() {
        scope.launch {
            speech.female = preferences.femaleVoice.first()
            speech.warmUp()
        }
    }

    fun stop() {
        speech.stop()
        job?.cancel()
    }

    /** Listens and answers until the conversation is over. Returns at once. */
    fun start(onStatus: suspend (TurnStatus) -> Unit) = run(onStatus) { converse(onStatus) }

    /** Says hello with the time and how cold or hot it is outside. */
    fun greet(onStatus: suspend (TurnStatus) -> Unit) = run(onStatus) {
        val hello = if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12) "صباح الخير" else "مساء الخير"
        val outside = ask("outside_temperature")?.text("celsius")?.let { "، والجو برا $it درجة" }.orEmpty()
        say("$hello. ${timeText()}$outside", onStatus)
    }

    /** Reads [text] out in the car (a message from the owner's phone). */
    suspend fun speak(text: String) {
        val focus = Focus()
        focus.take()
        try { speech.say(text) } finally { focus.release() }
    }

    /**
     * Carries out a written order (from the owner's phone) without speaking. [refusal] is asked for every part first, with the function's
     * name, and says why not. @return whether anything was understood and done, and what to answer.
     */
    suspend fun order(text: String, refusal: suspend (String) -> String?): Pair<Boolean, String> {
        val commands = CommandParser.parse(text).ifEmpty { CommandParser.nearest(text)?.let { CommandParser.parse(it) }.orEmpty() }
            .filter { it.kind != CommandParser.Kind.END }
        AppLogger.log(TAG, "order \"$text\": $commands")
        if (commands.isEmpty()) return false to "لم أفهم الأمر"
        VehicleFunctionDispatcher.newUserTurn()
        val answers = commands.mapNotNull { c ->
            val function = when (c.kind) {
                CommandParser.Kind.CALL -> c.name
                CommandParser.Kind.APP -> "app"
                CommandParser.Kind.DRIVE_MODE -> "drive_mode"
                else -> ""
            }
            refusal(function) ?: carryOut(c) {}
        }.filter { it.isNotBlank() }.distinct()
        return true to answers.joinToString("، ").ifEmpty { "تم" }
    }

    @Synchronized
    private fun run(onStatus: suspend (TurnStatus) -> Unit, work: suspend () -> Unit) {
        if (active) return
        job = scope.launch {
            val focus = Focus()
            var failed = false
            try {
                focus.take()
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                failed = true
                AppLogger.logError(TAG, "The assistant stopped on an error", t)
                earcons.play(Earcon.ERROR)
                onStatus(TurnStatus.Failed("تعذّر تشغيل المساعد: ${t.message ?: t.javaClass.simpleName}"))
            } finally {
                focus.release()
                if (!failed) withContext(kotlinx.coroutines.NonCancellable) { onStatus(TurnStatus.Done) }
            }
        }
    }

    private suspend fun converse(onStatus: suspend (TurnStatus) -> Unit) {
        AppLogger.log(TAG, "Listening (no internet, no key)")
        var misses = 0
        var about: String? = null // a thing named without saying what to do with it
        var first = true
        car.warmUp()
        while (scope.isActive) {
            onStatus(TurnStatus.Listening)
            earcons.play(Earcon.LISTENING)
            val samples = record(if (first) FIRST_WAIT_MS else NEXT_WAIT_MS) ?: break
            first = false
            onStatus(TurnStatus.Thinking)
            val heard = speech.hear(samples)
            val verb = about?.let { CommandParser.onlyVerb(heard) }
            var commands = CommandParser.parse(if (verb != null) "$verb $about" else heard)
            if (commands.isEmpty()) CommandParser.nearest(heard)?.let {
                AppLogger.log(TAG, "taken as \"$it\"")
                commands = CommandParser.parse(it)
            }
            if (commands.isEmpty()) {
                if (heard.isNotBlank() && CommandParser.needsVerb(heard)) {
                    about = heard
                    say("$heard، أشغله لو أطفيه؟", onStatus)
                    continue
                }
                if (++misses >= MAX_MISSES) {
                    say("ما فهمت عليك، اضغط الزر وجرب مرة ثانية", onStatus)
                    return
                }
                say("ما فهمت، عيدها من فضلك", onStatus)
                continue
            }
            misses = 0
            about = null
            AppLogger.log(TAG, "understood: $commands")
            if (commands.any { it.kind == CommandParser.Kind.END }) {
                say("تدلل", onStatus)
                return
            }
            VehicleFunctionDispatcher.newUserTurn()
            val answers = commands.mapNotNull { carryOut(it, onStatus) }.filter { it.isNotBlank() }.distinct()
            say(answers.joinToString("، ").ifEmpty { "صار" }, onStatus)
        }
        earcons.play(Earcon.DONE)
    }

    private suspend fun say(text: String, onStatus: suspend (TurnStatus) -> Unit) {
        onStatus(TurnStatus.Speaking(text, AssistantLanguage.ARABIC))
        speech.say(text)
    }

    // ------------------------------------------------------------------ doing

    /** Does one thing and returns what to say about it (null: nothing). */
    private suspend fun carryOut(c: CommandParser.Cmd, onStatus: suspend (TurnStatus) -> Unit): String? = when (c.kind) {
        CommandParser.Kind.SAY -> c.say
        CommandParser.Kind.TIME -> timeText()
        CommandParser.Kind.VOICE -> {
            val female = c.name == "female"
            preferences.setFemaleVoice(female)
            speech.female = female
            if (female) "تمام، هذا صوتي الجديد" else "تمام، رجعت لصوت الرجل"
        }
        CommandParser.Kind.DATE -> "اليوم " + SimpleDateFormat("EEEE d MMMM", Locale.forLanguageTag("ar")).format(Date())
        CommandParser.Kind.READ -> read(c.name)
        CommandParser.Kind.APP -> openApp(c.name.split('|'), onStatus)
        CommandParser.Kind.DRIVE_MODE -> driveMode(c.name)
        CommandParser.Kind.VOLUME_STEP -> {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val to = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + c.step).coerceIn(0, max)
            answer(call("audio", mapOf("setting" to "volume", "value" to "$to"), onStatus), "الصوت على $to")
        }
        CommandParser.Kind.TEMP_STEP, CommandParser.Kind.FAN_STEP -> climateStep(c, onStatus)
        CommandParser.Kind.CALL -> when {
            c.name == "ac" && c.args["setting"] == "temperature" && ClimateScreenTool.isNeeded() -> {
                // This car's temperature can only be nudged, so "heating" goes up and "20" cannot be promised.
                val warmer = (c.args["value"]?.toIntOrNull() ?: 24) >= 24
                answer(call(ClimateScreenTool.FUNCTION_NAME, mapOf("action" to if (warmer) "warmer" else "cooler", "steps" to "5"), onStatus), if (warmer) "رفعت الحرارة" else "نزلت الحرارة")
            }
            c.name == "trunk" && c.args["value"] == "open" && moving() -> "ما أفتح الصندوق والسيارة تمشي"
            else -> answer(call(c.name, c.args, onStatus), c.say)
        }
        CommandParser.Kind.END -> null
    }

    private suspend fun climateStep(c: CommandParser.Cmd, onStatus: suspend (TurnStatus) -> Unit): String {
        val fan = c.kind == CommandParser.Kind.FAN_STEP
        val up = c.step > 0
        if (ClimateScreenTool.isNeeded()) {
            val action = if (fan) (if (up) "fan_up" else "fan_down") else if (up) "warmer" else "cooler"
            return answer(call(ClimateScreenTool.FUNCTION_NAME, mapOf("action" to action, "steps" to "${kotlin.math.abs(c.step)}"), onStatus), if (fan) (if (up) "زدت المروحة" else "قللت المروحة") else if (up) "رفعت الحرارة" else "نزلت الحرارة")
        }
        val parts = ((car.query(VehicleQuery.CLIMATE_SET) as? VehicleDispatchResult.Success)?.note ?: "").split(',')
        val now = parts.getOrNull(if (fan) 1 else 0)?.toIntOrNull()
            ?: return if (fan) "السيارة ما تكول لي سرعة المروحة هسه، كول رقم من واحد لسبعة" else "السيارة ما تكول لي الحرارة هسه، كول الرقم اللي تريده"
        val to = (now + c.step).coerceIn(if (fan) 1..7 else 17..33)
        if (to == now) return if (up) "هي على الأعلى" else "هي على الأدنى"
        return answer(call("ac", mapOf("setting" to if (fan) "fan" else "temperature", "value" to "$to"), onStatus), if (fan) "المروحة على $to" else "الحرارة على $to")
    }

    private suspend fun openApp(names: List<String>, onStatus: suspend (TurnStatus) -> Unit): String {
        for (name in names) {
            val result = call(AppLauncherTool.FUNCTION_NAME, mapOf("name" to name), onStatus)
            if (result.text("status") == "ok") return "فتحت ${names.last()}"
        }
        return "ما لقيت تطبيق ${names.last()}"
    }

    private suspend fun driveMode(word: String): String {
        if (!preferences.driveModesEnabled.first()) return "تغيير وضع القيادة بالصوت مطفي، شغله من إعدادات المساعد المتقدمة"
        val switch = driveModes.orElse(null) ?: return "هذه السيارة ما تسمح بتغيير وضع القيادة من التطبيق"
        val mode = DriveMode.from(word) ?: return "ما أعرف هذا الوضع"
        return when (switch.switchTo(mode)) {
            is DriveModeOutcome.Changed -> "صار وضع القيادة " + modeName(word)
            is DriveModeOutcome.Unchanged -> "السيارة ما بدلت الوضع"
            is DriveModeOutcome.Refused -> "ما كدرت أبدل وضع القيادة"
        }
    }

    private fun modeName(word: String) = when (word) { "eco" -> "اقتصادي"; "sport" -> "رياضي"; "normal" -> "عادي"; else -> word }

    private suspend fun moving(): Boolean = (ask("driving_data")?.text("speed_kmh")?.toIntOrNull() ?: 0) > 3

    private suspend fun read(what: String): String {
        val unknown = "السيارة ما أعطتني هذه القراءة"
        return when (what) {
            "outside" -> ask("outside_temperature")?.text("celsius")?.let { "الجو برا $it درجة" } ?: unknown
            "inside" -> ask("inside_temperature")?.text("celsius")?.let { "داخل السيارة $it درجة" } ?: unknown
            "tyres" -> tyres(ask("tyres")) ?: unknown
            else -> {
                val d = ask("driving_data") ?: return unknown
                when (what) {
                    "battery" -> d.text("battery_percent")?.let { b -> "البطارية $b بالمية" + (d.text("electric_range_km")?.let { "، وتمشي $it كيلومتر" } ?: "") }
                    "fuel" -> d.text("fuel_percent")?.let { f -> "البنزين $f بالمية" + (d.text("fuel_range_km")?.let { "، ويمشي $it كيلومتر" } ?: "") }
                    "range" -> listOfNotNull(d.text("electric_range_km")?.let { "على الكهرباء $it كيلومتر" }, d.text("fuel_range_km")?.let { "وعلى البنزين $it كيلومتر" }).joinToString("، ").ifEmpty { null }
                    "speed" -> d.text("speed_kmh")?.let { "السرعة $it" }
                    "odometer" -> d.text("odometer_km")?.let { "السيارة ماشية $it كيلومتر" }
                    "mode" -> d.text("drive_mode")?.let { "وضع القيادة " + modeName(it) }
                    else -> null
                } ?: unknown
            }
        }
    }

    private fun tyres(report: JsonObject?): String? {
        val wheels = (report?.get("wheels") as? JsonArray)?.map { it.jsonObject } ?: return null
        val psi = wheels.mapNotNull { it.text("psi")?.toDoubleOrNull()?.let { p -> Math.round(p).toInt() } }
        if (psi.isEmpty()) return null
        val warnings = (report["warnings"] as? JsonArray)?.size ?: 0
        return "ضغط التايرات من ${psi.min()} إلى ${psi.max()}" + if (warnings > 0) "، وأكو تحذير، افحصها" else "، وكلها زينة"
    }

    /** One of the car's readings, or null when it gave none. */
    private suspend fun ask(what: String): JsonObject? = call("read_car", mapOf("what" to what)) {}.takeIf { it.text("status") == "ok" }

    private suspend fun call(name: String, args: Map<String, String>, onStatus: suspend (TurnStatus) -> Unit): JsonObject =
        VehicleFunctionDispatcher.dispatch(
            GeminiFunctionCall(name, buildJsonObject { args.forEach { (k, v) -> put(k, v) } }),
            preferences.vehicleControlEnabled.first(), car, context,
        ) { label -> onStatus(TurnStatus.DispatchingCommand(label)) }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.content

    /** [done] when it worked, else why not, in the driver's words. */
    private fun answer(result: JsonObject, done: String): String {
        if (result.text("status") == "ok") return done
        AppLogger.log(TAG, "not done: $result")
        return when (result.text("error")) {
            "CLIMATE_SERVICE_OFF" -> "خدمة المكيف مطفية، فعلها من تطبيق الهاتف بالكابل"
            "SECURITY_DENIED" -> "السيارة ما تسمح للتطبيق بهذا الأمر"
            "HELPER_UNAVAILABLE" -> "ما كدرت أتصل بالسيارة، تأكد من تفعيل إيه دي بي"
            "NOT_AVAILABLE_ON_THIS_CAR", "INVALID_ARGUMENT" -> "هذا الأمر غير متوفر بهذه السيارة"
            else -> "ما نفذ الأمر"
        }
    }

    private fun timeText(): String = "الساعة " + SimpleDateFormat("h:mm", Locale.US).format(Date()).let { t ->
        val (h, m) = t.split(':').map { it.toInt() }
        if (m == 0) "$h" else "$h و $m دقيقة"
    }

    // ------------------------------------------------------------------ hearing

    /** What the driver says until they stop, as samples; null when nobody spoke within [waitMs]. */
    @SuppressLint("MissingPermission")
    private suspend fun record(waitMs: Int): FloatArray? = withContext(Dispatchers.IO) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) error("الميكروفون غير مسموح")
        val chunk = SAMPLE_RATE * 2 * CHUNK_MS / 1000
        val size = maxOf(AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), chunk * 8)
        // The source the online assistant hears well with on these units.
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
        if (mic.state != AudioRecord.STATE_INITIALIZED) {
            mic.release()
            error("الميكروفون مشغول")
        }
        val endpointer = SpeechEndpointer(chunkMs = CHUNK_MS, silenceEndMs = SILENCE_END_MS)
        val pcm = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(chunk)
        try {
            mic.startRecording()
            var elapsed = 0
            while (isActive && elapsed < MAX_SPEECH_MS) {
                var got = 0
                while (got < chunk) {
                    val n = mic.read(buffer, got, chunk - got)
                    if (n <= 0) error("الميكروفون توقف ($n)")
                    got += n
                }
                elapsed += CHUNK_MS
                pcm.write(buffer, 0, chunk)
                if (endpointer.onChunk(pcm16Rms(buffer))) break
                if (!endpointer.speechDetected && elapsed >= waitMs) break
            }
        } finally {
            runCatching { mic.stop() }
            mic.release()
        }
        AppLogger.log(TAG, endpointer.summary())
        if (!endpointer.speechDetected) return@withContext null
        val bytes = pcm.toByteArray()
        FloatArray(bytes.size / 2) { i -> ((bytes[2 * i + 1].toInt() shl 8) or (bytes[2 * i].toInt() and 0xFF)).toShort() / 32768f }
    }

    /** Music pauses while the assistant listens and speaks, and goes on afterwards. */
    private inner class Focus {
        private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        private var request: AudioFocusRequest? = null

        fun take() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes).build().also { audio.requestAudioFocus(it) }
        }

        fun release() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) request?.let { audio.abandonAudioFocusRequest(it) }
        }
    }

    companion object {
        /** Whether this is the assistant in use, for those that cannot wait to read the setting. */
        @Volatile var inUse = true
            private set
    }
}
