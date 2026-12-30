package io.github.michaelstetefeldt.pfotenwissen.games.relax

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every game "Zum Abschalten", in every variant: it starts on every kind of screen, and a stored state it cannot read
 * (from another app version, say) means a new game instead of a crash. Nothing ends before the player did something.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RelaxGamesPlayTest {

    @get:Rule
    val compose = createComposeRule()

    private data class Case(val game: RelaxGame, val variant: RelaxVariant?, val saved: String?) {
        override fun toString() = "${game.id}/${variant?.id}/${saved?.take(20)}"
    }

    private val cases = RelaxGames.all.flatMap { game ->
        game.variants.ifEmpty { listOf(null) }.flatMap { variant -> UNREADABLE.map { Case(game, variant, it) } }
    }

    private fun startAll(fontScale: Float, dark: Boolean = false, reduceMotion: Boolean = false) {
        var case by mutableStateOf(cases.first())
        val ended = mutableListOf<Case>()
        val stored = mutableListOf<Case>()
        val sessions = cases.associateWith {
            RelaxSession(seed = 7, variant = it.variant, saved = it.saved, onSave = { _ -> stored += it }, onFinish = { _ -> ended += it })
        }
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PfotenwissenTheme(darkTheme = dark) {
                    // As in RelaxHostScreen: the top bar takes its share of a small screen.
                    Scaffold(topBar = { AppTopBar(case.game.title, onBack = {}) }) { padding ->
                        Box(Modifier.padding(padding).fillMaxSize()) {
                            key(case) { case.game.Play(sessions.getValue(case), GameSettings(reduceMotion, haptics = false)) }
                        }
                    }
                }
            }
        }
        for (next in cases) {
            runCatching {
                compose.runOnIdle { case = next }
                compose.waitForIdle()
            }.onFailure { throw AssertionError("$next", it) }
        }
        assertEquals(emptyList(), ended)
        assertEquals(emptyList(), stored, "stored without a move: a game left earlier would be lost")
        assertTrue(cases.size > RelaxGames.all.size)
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun onASmallPhoneWithTheLargestFont() = startAll(fontScale = 2f)

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun onASmallPhoneInLandscape() = startAll(fontScale = 1.3f, dark = true, reduceMotion = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun onATablet() = startAll(fontScale = 1f)

    private companion object {
        val UNREADABLE = listOf(null, "", "kaputt", "1", "1|", "99|1|2|3", "|||||", "1|-1|-1|-1|-1", "1|999999999999999999999|x;y;z", "{\"a\":1}")
    }
}
