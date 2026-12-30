package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** A finger always means the field below it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w320dp-h480dp-xhdpi")
class PilesTouchTest {

    @get:Rule
    val compose = createComposeRule()

    private val saves = mutableListOf<String>()

    private fun play(stored: String) {
        val session = RelaxSession(seed = 1, PilesGame.variants.first(), stored, onSave = { saves += it })
        compose.setContent { PfotenwissenTheme { PilesGame.Play(session, GameSettings(reduceMotion = true, haptics = false)) } }
    }

    /** Whatever can be tapped reaches up to 48 dp, so the closed fields would reach into the open ones beside them. */
    @Test
    fun aFieldWithNothingToDoKeepsItsTouches() {
        play(storedMeadow("COCCCCCC", "cooooooo"))
        val fields = mapOf(
            "Reihe 1, Spalte 2" to "Häufchen, hineingetreten",
            "Reihe 2, Spalte 2" to "offen, 3 Häufchen rundherum",
            "Reihe 3, Spalte 1" to "offen, nichts rundherum",
        )
        for ((place, state) in fields) {
            val field = compose.onNodeWithContentDescription(place)
            assertEquals(state, field.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
            field.performTouchInput {
                for (edge in listOf(topCenter + Offset(0f, 2f), centerRight - Offset(2f, 0f), bottomCenter - Offset(0f, 2f), centerLeft + Offset(2f, 0f))) {
                    click(edge)
                    longClick(edge)
                }
            }
            compose.waitForIdle()
            assertEquals(emptyList(), saves, state)
        }
    }

    /** Where everything fits there is nothing to scroll, so a finger that moves a little still means the field it came down on. */
    @Test
    fun aTremblingFingerStillTapsAndHolds() {
        play(storedMeadow("CCCCCCCC", "cccccccc"))
        for ((place, held) in listOf("Reihe 2, Spalte 1" to 0L, "Reihe 2, Spalte 3" to 1_000L)) {
            compose.onNodeWithContentDescription(place).performTouchInput {
                down(topCenter + Offset(0f, height * 0.1f))
                repeat(8) {
                    advanceEventTime(20)
                    moveBy(Offset(0f, height * 0.1f))
                }
                advanceEventTime(held)
                up()
            }
            compose.waitForIdle()
        }
        assertEquals(listOf(storedMeadow("CCCCCCCC", "occccccc"), storedMeadow("CCCCCCCC", "ocbccccc")), saves)
    }
}
