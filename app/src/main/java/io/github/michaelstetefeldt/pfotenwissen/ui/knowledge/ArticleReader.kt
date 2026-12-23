package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed interface ReaderState {
    data object Idle : ReaderState
    data object Preparing : ReaderState
    data object Speaking : ReaderState
    data class Unavailable(val message: String) : ReaderState
}

/**
 * Reads an article aloud with the device's text-to-speech engine (works offline if a German voice is
 * installed). Callbacks arrive on a background thread, hence a StateFlow.
 */
class ArticleReader(context: Context) : TextToSpeech.OnInitListener {
    private val _state = MutableStateFlow<ReaderState>(ReaderState.Idle)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private val tts = TextToSpeech(context.applicationContext, this)
    @Volatile private var ready = false
    @Volatile private var pending: List<String>? = null

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            fail("Auf diesem Gerät ist keine Sprachausgabe eingerichtet.")
            return
        }
        val language = tts.setLanguage(Locale.GERMAN)
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
            fail("Auf diesem Gerät ist keine deutsche Stimme installiert. Du kannst sie in den Android-Einstellungen unter „Sprachausgabe“ nachladen.")
            return
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _state.value = ReaderState.Speaking
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == LAST) _state.value = ReaderState.Idle
            }

            @Deprecated("Required override on older APIs")
            override fun onError(utteranceId: String?) {
                _state.value = ReaderState.Idle
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                _state.value = ReaderState.Idle
            }
        })
        ready = true
        pending?.let { pending = null; speak(it) }
    }

    fun speak(parts: List<String>) {
        if (_state.value is ReaderState.Unavailable) return
        if (!ready) {
            pending = parts
            _state.value = ReaderState.Preparing
            return
        }
        val clean = parts.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        _state.value = ReaderState.Preparing
        clean.forEachIndexed { i, text ->
            val mode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts.speak(text.take(TextToSpeech.getMaxSpeechInputLength()), mode, null, if (i == clean.lastIndex) LAST else "part-$i")
        }
    }

    fun stop() {
        pending = null
        if (ready) tts.stop()
        if (_state.value !is ReaderState.Unavailable) _state.value = ReaderState.Idle
    }

    fun shutdown() {
        pending = null
        tts.stop()
        tts.shutdown()
    }

    private fun fail(message: String) {
        pending = null
        _state.value = ReaderState.Unavailable(message)
    }

    companion object {
        private const val LAST = "last"

        /** What gets read: everything a sighted reader sees, without the source list. */
        fun partsFor(title: String, teaser: String, body: ArticleBody, withDeeper: Boolean): List<String> = buildList {
            add(title)
            add(teaser)
            add("Das Wichtigste in Kürze.")
            addAll(body.summary)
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
