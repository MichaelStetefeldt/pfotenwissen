package io.github.michaelstetefeldt.pfotenwissen.ui.components

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The cards of "Lernen" and "Spiele": their emoji is decoration, as in InfoNote and EmptyState. TalkBack reads the card
 * as one button and starts with its title ("Lernrunde starten, 10 Fragen …"), not with "Volltreffer".
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ActionCardTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun talkBackSkipsTheEmoji() {
        var clicks = 0
        compose.setContent {
            PfotenwissenTheme {
                ActionCard(emoji = "🎯", title = "Lernrunde starten", subtitle = "10 Fragen · etwa 5 Minuten", onClick = { clicks++ })
            }
        }
        val card = compose.onNode(hasClickAction())
        assertEquals(listOf("Lernrunde starten", "10 Fragen · etwa 5 Minuten"), card.fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text })
        assertEquals(0, compose.onAllNodes(hasText("🎯", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
        card.performClick()
        assertEquals(1, clicks)
    }
}
