package io.github.michaelstetefeldt.pfotenwissen.ui.comments

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackProfile
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer

/**
 * The once-only question for name and experience before the first comment. [asked] is true once it was answered:
 * before a comment (also with "Ohne Angaben weiter") or in the settings. Then the app never asks by itself again.
 */
@Stable
class FeedbackPrompt(
    val asked: Boolean,
    val profile: FeedbackProfile = FeedbackProfile.None,
    val onAnswer: (FeedbackProfile) -> Unit = {},
) {
    companion object {
        /** Already answered: the comment window opens right away (screenshots, previews). */
        val Answered = FeedbackPrompt(asked = true)
    }
}

/** The [FeedbackPrompt] from the settings, for the routes; their screens get it passed in. */
@Composable
fun rememberFeedbackPrompt(): FeedbackPrompt {
    val repository = LocalAppContainer.current.settings
    val settings by repository.settings.collectAsStateWithLifecycle()
    val asked = settings.feedbackProfileAsked
    val profile = settings.feedbackProfile
    return remember(repository, asked, profile) { FeedbackPrompt(asked, profile, repository::setFeedbackProfile) }
}

internal enum class CommentStep { CLOSED, ASKING, WRITING }

/**
 * The way into the comment window, the same for questions, articles and the app: the very first time it asks once
 * for name and experience, then the window opens. A screen calls [open] from its button and shows [Dialogs].
 */
@Stable
class CommentStarter internal constructor(
    private val step: MutableState<CommentStep>,
    private val prompt: State<FeedbackPrompt>,
) {
    fun open() {
        step.value = if (prompt.value.asked) CommentStep.WRITING else CommentStep.ASKING
    }

    /** After the comment was saved or the window left. */
    fun close() {
        step.value = CommentStep.CLOSED
    }

    /** The question for name and experience (only the first time), then [window] - the screen's [CommentDialog]. */
    @Composable
    fun Dialogs(window: @Composable () -> Unit) {
        when (step.value) {
            CommentStep.CLOSED -> Unit
            CommentStep.ASKING -> FeedbackProfileDialog(
                initial = prompt.value.profile,
                onSave = ::answer,
                onSkip = { answer(FeedbackProfile.None) },
                // "Zurück" leaves without a comment and without an answer: the question comes again next time.
                onDismiss = ::close,
            )
            CommentStep.WRITING -> window()
        }
    }

    private fun answer(profile: FeedbackProfile) {
        prompt.value.onAnswer(profile)
        step.value = CommentStep.WRITING
    }
}

/**
 * A [CommentStarter] that survives Android ending the app; new [inputs] (for example another question) start
 * over, as with `rememberSaveable`.
 */
@Composable
fun rememberCommentStarter(prompt: FeedbackPrompt, vararg inputs: Any?): CommentStarter {
    val step = rememberSaveable(*inputs) { mutableStateOf(CommentStep.CLOSED) }
    val current = rememberUpdatedState(prompt)
    return remember(step, current) { CommentStarter(step, current) }
}
