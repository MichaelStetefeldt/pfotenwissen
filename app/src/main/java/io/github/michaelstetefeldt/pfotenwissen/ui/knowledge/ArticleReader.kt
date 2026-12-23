package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

sealed interface ReaderState {
    data object Idle : ReaderState
    data object Preparing : ReaderState
    data object Speaking : ReaderState
    data class Unavailable(val message: String) : ReaderState
}

/**
 * Reads an article aloud with the device's text-to-speech engine (works offline if a German voice is
 * installed). Behaves like any audio app: takes the audio focus (music pauses or gets quieter), stops when
 * another app needs it (call, navigation) and when headphones are unplugged. Callbacks arrive on a
 * background thread, hence StateFlows.
 */
class ArticleReader(context: Context) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow<ReaderState>(ReaderState.Idle)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    /** Counts articles read aloud to the very end (for "Gelesen"). */
    private val _finished = MutableStateFlow(0)
    val finished: StateFlow<Int> = _finished.asStateFlow()

    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) stop()
        }
        .build()
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) stop()
        }
    }
    @Volatile private var noisyRegistered = false

    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var pending: List<String>? = null

    init {
        connect()
    }

    private fun connect() {
        ready = false
        tts = TextToSpeech(appContext) { status -> onInit(status) }
    }

    private fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            fail("Auf diesem Gerät ist keine Sprachausgabe eingerichtet.")
            return
        }
        val language = engine.setLanguage(Locale.GERMAN)
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
            fail("Auf diesem Gerät ist keine deutsche Stimme installiert. Du kannst sie in den Android-Einstellungen unter „Sprachausgabe“ nachladen.")
            return
        }
        engine.setAudioAttributes(attributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _state.value = ReaderState.Speaking
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == LAST) {
                    finish()
                    _finished.update { it + 1 }
                }
            }

            @Deprecated("Required override on older APIs")
            override fun onError(utteranceId: String?) {
                finish()
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                finish()
            }
        })
        ready = true
        if (_state.value is ReaderState.Unavailable) _state.value = ReaderState.Idle
        pending?.let { pending = null; speak(it) }
    }

    /** After the user installed a voice: try again instead of staying blocked. */
    fun retry() {
        if (_state.value !is ReaderState.Unavailable) return
        tts?.shutdown()
        _state.value = ReaderState.Preparing
        connect()
    }

    fun speak(parts: List<String>) {
        val engine = tts
        if (engine == null || _state.value is ReaderState.Unavailable) return
        if (!ready) {
            pending = parts
            _state.value = ReaderState.Preparing
            return
        }
        val clean = parts.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return // e.g. during a call
        if (!noisyRegistered) {
            ContextCompat.registerReceiver(appContext, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
            noisyRegistered = true
        }
        _state.value = ReaderState.Preparing
        val max = TextToSpeech.getMaxSpeechInputLength()
        val queued = clean.withIndex().all { (i, text) ->
            val mode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            engine.speak(text.take(max), mode, null, if (i == clean.lastIndex) LAST else "part-$i") == TextToSpeech.SUCCESS
        }
        if (!queued) {
            // The engine went away (e.g. updated or killed): do not hang in "Preparing".
            engine.stop()
            finish()
        }
    }

    fun stop() {
        pending = null
        if (ready) tts?.stop()
        finish()
    }

    fun shutdown() {
        pending = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        finish()
    }

    private fun finish() {
        audio.abandonAudioFocusRequest(focus)
        if (noisyRegistered) {
            runCatching { appContext.unregisterReceiver(noisy) }
            noisyRegistered = false
        }
        if (_state.value !is ReaderState.Unavailable) _state.value = ReaderState.Idle
    }

    private fun fail(message: String) {
        pending = null
        ready = false
        finish()
        _state.value = ReaderState.Unavailable(message)
    }

    companion object {
        private const val LAST = "last"

        /** What gets read: everything a sighted reader sees, without the source list. */
        fun partsFor(title: String, teaser: String, body: ArticleBody, withDeeper: Boolean): List<String> = buildList {
            add(title)
            if (teaser.isNotBlank()) add(teaser)
            if (body.summary.isNotEmpty()) {
                add("Das Wichtigste in Kürze.")
                addAll(body.summary)
            }
            body.sections.forEach { s ->
                add(s.heading)
                add(s.text)
                addAll(s.points)
            }
            if (body.tip.isNotBlank()) add("Praxistipp: ${body.tip}")
            if (withDeeper && body.deeper.isNotEmpty()) {
                add("Mehr Tiefe.")
                body.deeper.forEach { s ->
                    add(s.heading)
                    add(s.text)
                    addAll(s.points)
                }
            }
        }
    }
}
