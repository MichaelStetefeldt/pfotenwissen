package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowTextToSpeech
import org.robolectric.util.ReflectionHelpers
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The speech engine as the tests drive it: speak() only notes the utterance, the test reports when it starts and ends,
 * in the order a real engine may do it. [noEngine]: a device without any speech engine.
 */
@Implements(TextToSpeech::class)
class ScriptedTextToSpeech : ShadowTextToSpeech() {
    @RealObject
    lateinit var real: TextToSpeech

    val utterances = mutableListOf<String>()

    @Implementation
    override fun initTts(): Int {
        if (!noEngine) return super.initTts()
        // As Android does without an engine: the listener hears ERROR at once, inside the constructor.
        ReflectionHelpers.getField<TextToSpeech.OnInitListener?>(real, "mInitListener")?.onInit(TextToSpeech.ERROR)
        return TextToSpeech.ERROR
    }

    @Implementation
    override fun speak(text: CharSequence?, queueMode: Int, params: Bundle?, utteranceId: String?): Int {
        utterances += requireNotNull(utteranceId)
        return TextToSpeech.SUCCESS
    }

    companion object {
        var noEngine = false
    }
}

/**
 * Reading aloud around the engine's callbacks: a retry after a voice was installed, a reading that replaces or
 * follows a stopped one, and a device without any engine.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], shadows = [ScriptedTextToSpeech::class])
class ArticleReaderTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val audio: AudioManager get() = context.getSystemService(AudioManager::class.java)

    private lateinit var reader: ArticleReader

    @After
    fun tearDown() {
        if (::reader.isInitialized) reader.shutdown()
        ScriptedTextToSpeech.noEngine = false
    }

    private fun engine(): ScriptedTextToSpeech = Shadow.extract(ShadowTextToSpeech.getLastTextToSpeechInstance())

    private fun listener(): UtteranceProgressListener = requireNotNull(engine().utteranceProgressListener)

    /** The engine of [reader] has started, with or without a German voice. */
    private fun initEngine() {
        engine().onInitListener.onInit(TextToSpeech.SUCCESS)
        ShadowLooper.idleMainLooper()
    }

    private fun readyReader(): ArticleReader {
        ShadowTextToSpeech.addLanguageAvailability(Locale.GERMAN)
        reader = ArticleReader(context)
        initEngine()
        return reader
    }

    /** Speaks [parts] and returns their utterance ids. */
    private fun read(vararg parts: String): List<String> {
        val before = engine().utterances.size
        reader.speak(parts.toList())
        return engine().utterances.drop(before)
    }

    private fun unplugHeadphones() {
        context.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun aRetryThatFindsAVoiceIsReadyToRead() {
        reader = ArticleReader(context)
        initEngine()
        assertIs<ReaderState.Unavailable>(reader.state.value, "no German voice yet")

        // The voice is installed now; the next tap tries again.
        ShadowTextToSpeech.addLanguageAvailability(Locale.GERMAN)
        reader.retry()
        assertEquals(ReaderState.Preparing, reader.state.value)
        initEngine()
        assertEquals(ReaderState.Idle, reader.state.value, "nothing is read, so the buttons offer reading again")

        val ids = read("Eins", "Zwei")
        assertEquals(2, ids.size)
        listener().onStart(ids[0])
        assertEquals(ReaderState.Speaking, reader.state.value)
    }

    @Test
    fun aTapBeforeTheEngineIsReadyIsReadOnceItIs() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.GERMAN)
        reader = ArticleReader(context)
        reader.speak(listOf("Eins", "Zwei"))
        assertEquals(ReaderState.Preparing, reader.state.value)
        initEngine()
        assertEquals(2, engine().utterances.size)
        assertEquals(ReaderState.Preparing, reader.state.value, "until the engine starts speaking")
    }

    @Test
    fun aRetryWithoutAVoiceStaysUnavailable() {
        reader = ArticleReader(context)
        initEngine()
        reader.retry()
        initEngine()
        assertIs<ReaderState.Unavailable>(reader.state.value)
    }

    /** Read again while it speaks: the engine flushes the first reading and reports its stop after the new start. */
    @Test
    fun aNewReadingKeepsTheAudioFocusWhenTheReplacedOneEnds() {
        readyReader()
        val first = read("Eins", "Zwei")
        listener().onStart(first[0])

        val second = read("Drei")
        listener().onStop(first[0], true)
        listener().onStart(second[0])
        listener().onDone(first[1]) // a late end of the first reading must not count as read to the end
        assertEquals(ReaderState.Speaking, reader.state.value)
        assertNull(shadowOf(audio).lastAbandonedAudioFocusRequest, "the focus stays with the new reading")
        assertEquals(0, reader.finished.value)

        // Unplugged headphones still stop it.
        unplugHeadphones()
        assertEquals(ReaderState.Idle, reader.state.value)
        assertTrue(engine().isStopped)
    }

    /** Stopped and read again at once: the stop of the first reading only arrives now. */
    @Test
    fun aLateStopOfTheLastReadingDoesNotEndTheNextOne() {
        readyReader()
        val first = read("Eins")
        listener().onStart(first[0])
        reader.stop()
        assertEquals(ReaderState.Idle, reader.state.value)

        val second = read("Zwei", "Drei")
        listener().onStart(second[0])
        listener().onStop(first[0], true)
        assertEquals(ReaderState.Speaking, reader.state.value)

        listener().onDone(second[0])
        listener().onStart(second[1])
        listener().onDone(second[1])
        assertEquals(ReaderState.Idle, reader.state.value)
        assertEquals(1, reader.finished.value, "read to the end")
        assertTrue(shadowOf(audio).lastAbandonedAudioFocusRequest != null, "the focus is given back at the end")
    }

    @Test
    fun withoutAnyEngineReadingIsUnavailableFromTheStart() {
        ScriptedTextToSpeech.noEngine = true
        reader = ArticleReader(context)
        ShadowLooper.idleMainLooper()
        assertIs<ReaderState.Unavailable>(reader.state.value)

        // A tap explains it and tries again, instead of hanging in "Preparing".
        reader.speak(listOf("Eins"))
        assertIs<ReaderState.Unavailable>(reader.state.value)
        reader.retry()
        assertIs<ReaderState.Unavailable>(reader.state.value)
    }
}
