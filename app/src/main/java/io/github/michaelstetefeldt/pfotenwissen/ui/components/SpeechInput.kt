package io.github.michaelstetefeldt.pfotenwissen.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * Asks the phone's speech recognition for one spoken text in German. That app records by itself, so Pfotenwissen
 * needs no microphone permission and never hears anything.
 */
object RecognizeSpeech : ActivityResultContract<Unit, String?>() {
    fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-DE")
        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Wonach suchst du?")
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)

    override fun createIntent(context: Context, input: Unit): Intent = intent()

    /** The best guess, or null if nothing was understood or speech input was cancelled. */
    override fun parseResult(resultCode: Int, intent: Intent?): String? =
        intent?.takeIf { resultCode == Activity.RESULT_OK }
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    /** Whether some app takes the request. On Android 11 and newer this needs the <queries> entry in the manifest. */
    fun isAvailable(context: Context): Boolean = intent().resolveActivity(context.packageManager) != null
}

/**
 * Starts speech input, or null if the phone has no speech recognition (then no microphone button is shown).
 * If starting fails after all - no app takes it any more, or the speech app does not let others start it - the
 * button goes away and [onUnavailable] can say so. A second tap while speech input is starting does nothing.
 */
@Composable
fun rememberSpeechInput(onResult: (String) -> Unit, onUnavailable: () -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    var available by remember { mutableStateOf(RecognizeSpeech.isAvailable(context)) }
    // Until the answer comes back (or the page is in front again): a quick double tap would start two dialogs.
    var listening by remember { mutableStateOf(false) }
    val currentOnResult by rememberUpdatedState(onResult)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    val launcher = rememberLauncherForActivityResult(RecognizeSpeech) { text ->
        listening = false
        if (text != null) currentOnResult(text)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { listening = false }
    val start: () -> Unit = remember(launcher) {
        fun giveUp() {
            listening = false
            available = false
            currentOnUnavailable()
        }
        start@{
            if (listening) return@start
            listening = true
            try {
                launcher.launch(Unit)
            } catch (_: ActivityNotFoundException) {
                giveUp()
            } catch (_: SecurityException) {
                // A speech app whose screen others may only start with a permission.
                giveUp()
            }
        }
    }
    return if (available) start else null
}
