package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import kotlin.test.assertTrue

/** "Langer Dackel" on the screen, played by a test: what the tests of both variants need. */
abstract class DachshundOnScreen {

    @get:Rule
    val compose = createComposeRule()

    protected val stored = mutableListOf<String>()
    protected val outcomes = mutableListOf<RelaxOutcome>()
    protected val vibrations = mutableListOf<HapticFeedbackType>()
    private var session by mutableStateOf<RelaxSession?>(null)
    protected var size by mutableStateOf(DpSize(400.dp, 800.dp))
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    protected fun game(variant: String, saved: String? = null) =
        RelaxSession(seed = 7, DachshundGame.variants.single { it.id == variant }, saved, onSave = { stored += it }, onFinish = { outcomes += it })

    protected fun play(variant: String, saved: String? = null, reduceMotion: Boolean = false, haptics: Boolean = false) {
        session = game(variant, saved)
        appIs(Lifecycle.State.RESUMED)
        compose.setContent {
            val feedback = object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                    vibrations += hapticFeedbackType
                }
            }
            CompositionLocalProvider(LocalLifecycleOwner provides owner, LocalHapticFeedback provides feedback) {
                PfotenwissenTheme {
                    Box(Modifier.requiredSize(size)) {
                        session?.let { key(it) { DachshundGame.Play(it, GameSettings(reduceMotion, haptics)) } }
                    }
                }
            }
        }
    }

    /** In front, half hidden or gone. */
    protected fun appIs(state: Lifecycle.State) = compose.runOnUiThread { owner.lifecycle.currentState = state }

    /** Another game, or none: the player has left it. */
    protected fun show(next: RelaxSession?) {
        session = next
        compose.waitForIdle()
        time(50)
    }

    protected val gardenNode = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
    protected fun description(): String = compose.onNode(gardenNode).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
    protected fun news(): String {
        val region = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        return compose.onNode(region).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
    }

    /** As TalkBack does it: from the list of actions of the garden. */
    protected fun act(way: Direction) {
        val action = compose.onNode(gardenNode).fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == way.label }
        compose.runOnUiThread { assertTrue(action.action()) }
        compose.waitForIdle()
    }

    protected fun act(letters: String) = ways(letters).forEach(::act)

    protected fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    protected fun time(ms: Long) = compose.mainClock.advanceTimeBy(ms)
}
