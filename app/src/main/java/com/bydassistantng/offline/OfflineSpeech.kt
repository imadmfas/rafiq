package com.bydassistantng.offline

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import com.bydassistantng.util.AppLogger
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "OfflineSpeech"
private const val SAMPLE_RATE = 16_000

/** Speech to text and text to speech inside the car: the models are in the APK, and nothing leaves the unit. */
@Singleton
class OfflineSpeech @Inject constructor(@ApplicationContext private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val hearing = Mutex()
    private val speaking = Mutex()
    private var recognizer: OfflineRecognizer? = null
    private var voice: OfflineTts? = null
    private var voiceIsFemale = false

    /** Which of the two voices to speak with; the other is loaded when it is next needed. */
    @Volatile var female = true
    @Volatile private var track: AudioTrack? = null

    /** Loads both models in the background, so that the first press does not wait for them. */
    fun warmUp() {
        scope.launch {
            try {
                hearing.withLock { recognizer() }
                speaking.withLock { voice() }
            } catch (t: Throwable) {
                AppLogger.logError(TAG, "Could not load the offline speech models", t)
            }
        }
    }

    // Half the cores and no more than four: the rest of the unit goes on working while it listens.
    private val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)

    private fun recognizer(): OfflineRecognizer = recognizer ?: run {
        val started = SystemClock.elapsedRealtime()
        val dir = "offline/asr"
        val made = OfflineRecognizer(
            context.assets,
            OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig("$dir/encoder.int8.onnx", "$dir/decoder.int8.onnx", "$dir/joiner.int8.onnx"),
                    tokens = "$dir/tokens.txt",
                    modelType = "nemo_transducer",
                    numThreads = threads,
                ),
            ),
        )
        AppLogger.log(TAG, "Recogniser loaded in ${SystemClock.elapsedRealtime() - started}ms ($threads threads)")
        made.also { recognizer = it }
    }

    private fun voice(): OfflineTts {
        val wanted = female
        voice?.let { if (voiceIsFemale == wanted) return it }
        voice?.release()
        voice = null
        return load(wanted).also {
            voice = it
            voiceIsFemale = wanted
        }
    }

    private fun load(female: Boolean): OfflineTts {
        val started = SystemClock.elapsedRealtime()
        // The pronunciation data is read as files, so it is unpacked once per version of the app.
        val data = File(context.filesDir, "offline-voice")
        val stamp = File(data, "version")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()
        if (!stamp.exists() || stamp.readText() != version) {
            data.deleteRecursively()
            copy("offline/tts/espeak-ng-data", File(data, "espeak-ng-data"))
            stamp.writeText(version)
        }
        val dir = if (female) "offline/tts-female" else "offline/tts"
        val made = OfflineTts(
            context.assets,
            OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = "$dir/voice.onnx",
                        tokens = "$dir/tokens.txt",
                        dataDir = File(data, "espeak-ng-data").absolutePath,
                    ),
                    numThreads = threads,
                ),
            ),
        )
        AppLogger.log(TAG, "Voice loaded in ${SystemClock.elapsedRealtime() - started}ms (${if (female) "female" else "male"})")
        return made
    }

    private fun copy(asset: String, to: File) {
        val inside = context.assets.list(asset).orEmpty()
        if (inside.isEmpty()) {
            to.parentFile?.mkdirs()
            context.assets.open(asset).use { from -> to.outputStream().use { from.copyTo(it) } }
        } else {
            to.mkdirs()
            inside.forEach { copy("$asset/$it", File(to, it)) }
        }
    }

    /** What was said in [samples] (16 kHz, -1..1); empty when nothing was understood. */
    suspend fun hear(samples: FloatArray): String = withContext(Dispatchers.Default) {
        hearing.withLock {
            val engine = recognizer()
            val started = SystemClock.elapsedRealtime()
            val stream = engine.createStream()
            try {
                stream.acceptWaveform(samples, SAMPLE_RATE)
                engine.decode(stream)
                engine.getResult(stream).text.trim().also {
                    AppLogger.log(TAG, "heard: \"$it\" (${samples.size * 1000L / SAMPLE_RATE}ms of speech in ${SystemClock.elapsedRealtime() - started}ms)")
                }
            } finally {
                stream.release()
            }
        }
    }

    /** Says [text] and returns when it has been heard, or as soon as [stop] is called. */
    suspend fun say(text: String) = withContext(Dispatchers.Default) {
        speaking.withLock {
            val started = SystemClock.elapsedRealtime()
            val audio = voice().generate(text, 0, 1.0f)
            val samples = audio.samples
            if (samples.isEmpty()) return@withLock
            AppLogger.log(TAG, "said: \"$text\" (made in ${SystemClock.elapsedRealtime() - started}ms)")
            val out = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(audio.sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build(),
                )
                .setBufferSizeInBytes(samples.size * 4)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            try {
                out.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
                track = out
                out.play()
                val until = SystemClock.elapsedRealtime() + samples.size * 1000L / audio.sampleRate + 400
                while (track === out && out.playbackHeadPosition < samples.size && SystemClock.elapsedRealtime() < until) delay(30)
            } finally {
                track = null
                runCatching { out.stop() }
                out.release()
            }
        }
    }

    /** Cuts off what is being said. */
    fun stop() {
        track = null
    }
}
