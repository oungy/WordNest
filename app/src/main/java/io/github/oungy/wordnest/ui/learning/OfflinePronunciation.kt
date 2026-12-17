package io.github.oungy.wordnest.ui.learning

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.oungy.wordnest.ui.theme.LocalOptions
import java.util.Locale

internal enum class PronunciationStatus { Preparing, Ready, Unavailable, Incompatible }
internal enum class SpeechPart { Word, Example, FurtherExample, Article }
private const val SpeechLogTag = "WordNestSpeech"

// The API 26 x86 emulator image ships a Pico engine that can crash inside its
// native synthesizer even on plain English words. Other engines remain usable.
internal fun unsupportedSynth(sdk: Int, hardware: String, abis: List<String>, engine: String?): Boolean =
    sdk == 26 && hardware in listOf("ranchu", "goldfish") && "x86" in abis && engine == "com.svox.pico"

@Composable
internal fun rememberOfflinePronunciation(): OfflinePronunciation? {
    val context = LocalContext.current.applicationContext
    val country = LocalOptions.current.voice
    var speech by remember(context) { mutableStateOf<OfflinePronunciation?>(null) }
    LifecycleResumeEffect(context, country) {
        val active = OfflinePronunciation(context, country)
        speech = active
        onPauseOrDispose {
            active.close()
            speech = null
        }
    }
    return speech
}

internal class OfflinePronunciation(context: Context, private val country: String = "") {
    var status by mutableStateOf(PronunciationStatus.Preparing)
        private set
    var playing by mutableStateOf<SpeechPart?>(null)
        private set
    var playbackFailed by mutableStateOf(false)
        private set

    // The engine can call back from a binder thread or during construction.
    private val main = Handler(Looper.getMainLooper())
    private var currentId: String? = null
    private var sequence = 0L
    private var remaining = emptyList<String>().iterator()
    private val prepareTimeout = Runnable {
        if (status == PronunciationStatus.Preparing) status = PronunciationStatus.Unavailable
    }
    private var engine: TextToSpeech? = try {
        main.postDelayed(prepareTimeout, 12_000L)
        TextToSpeech(context) { result -> main.post { prepare(result) } }
    } catch (_: RuntimeException) {
        status = PronunciationStatus.Unavailable
        null
    }

    private fun prepare(result: Int) {
        main.removeCallbacks(prepareTimeout)
        val tts = engine ?: return
        try {
            if (Build.VERSION.SDK_INT == 26 && unsupportedSynth(
                    Build.VERSION.SDK_INT, Build.HARDWARE, Build.SUPPORTED_ABIS.asList(),
                    tts.defaultEngine ?: tts.engines.singleOrNull()?.name,
                )) {
                status = PronunciationStatus.Incompatible
                return
            }
            configure(tts, result)
        } catch (_: RuntimeException) {
            status = PronunciationStatus.Unavailable
        }
    }

    private fun configure(tts: TextToSpeech, result: Int) {
        val available = result == TextToSpeech.SUCCESS &&
            offlineEnglishVoices(tts.voices.orEmpty(), tts.defaultVoice?.name, country)
                .any { tts.setVoice(it) == TextToSpeech.SUCCESS }
        if (!available) {
            status = PronunciationStatus.Unavailable
            return
        }
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) {
                main.post { if (utteranceId == currentId) trace("Started $utteranceId") }
            }

            override fun onDone(utteranceId: String) = finish(utteranceId)

            override fun onStop(utteranceId: String, interrupted: Boolean) = finish(utteranceId, stopped = true)

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onError(utteranceId: String) = finish(utteranceId, TextToSpeech.ERROR)

            override fun onError(utteranceId: String, errorCode: Int) = finish(utteranceId, errorCode)
        })
        status = PronunciationStatus.Ready
    }

    fun play(text: String, part: SpeechPart) {
        val tts = engine ?: return
        if (status != PronunciationStatus.Ready || text.isBlank()) return
        remaining = speechChunks(text, TextToSpeech.getMaxSpeechInputLength() - 1).iterator()
        playing = part
        playbackFailed = false
        next(tts, part)
    }

    private fun next(tts: TextToSpeech, part: SpeechPart) {
        val id = "${part.name}-${++sequence}"
        currentId = id
        val result = runCatching {
            tts.speak(remaining.next(), TextToSpeech.QUEUE_FLUSH, null, id)
        }.getOrDefault(TextToSpeech.ERROR)
        if (result != TextToSpeech.SUCCESS) finish(id, TextToSpeech.ERROR)
    }

    fun stop() {
        val stopped = currentId
        remaining = emptyList<String>().iterator()
        currentId = null
        playing = null
        playbackFailed = false
        if (stopped != null) {
            runCatching { engine?.stop() }
            trace("Stopped $stopped")
        }
    }

    fun close() {
        stop()
        main.removeCallbacks(prepareTimeout)
        runCatching { engine?.shutdown() }
        engine = null
    }

    private fun finish(id: String, error: Int? = null, stopped: Boolean = false) {
        main.post {
            if (currentId != id) return@post
            val active = engine
            val section = playing
            if (!stopped && error == null && remaining.hasNext() && active != null && section != null) {
                next(active, section)
                return@post
            }
            remaining = emptyList<String>().iterator()
            currentId = null
            playing = null
            if (error == TextToSpeech.ERROR_NOT_INSTALLED_YET) {
                status = PronunciationStatus.Unavailable
            } else {
                playbackFailed = error != null
            }
            trace(if (stopped) "Interrupted $id" else "Finished $id, error=$error")
        }
    }

    private fun trace(message: String) {
        if (Log.isLoggable(SpeechLogTag, Log.DEBUG)) Log.d(SpeechLogTag, message)
    }
}

internal fun offlineEnglishVoices(voices: Set<Voice>, preferredName: String?, country: String = ""): List<Voice> = voices
    .filter {
        it.locale.language == Locale.ENGLISH.language && !it.isNetworkConnectionRequired &&
            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
    }
    .sortedWith(compareByDescending<Voice> { country.isNotEmpty() && it.locale.country == country }
        .thenByDescending { it.name == preferredName }
        .thenByDescending { it.locale.country == Locale.US.country }
        .thenByDescending { it.quality }
        .thenBy { it.name })
