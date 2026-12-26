package io.github.michaelstetefeldt.pfotenwissen.ui.components

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** An empty page: its emoji is decoration, TalkBack starts with the title ("Noch keine Übungen", not "Pfotenabdrücke"). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class EmptyStateTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun talkBackSkipsTheEmoji() {
        compose.setContent {
            PfotenwissenTheme {
                EmptyState(emoji = "🐾", title = "Noch keine Übungen", text = "Lade ein Paket mit Übungen.", action = { Button(onClick = {}) { Text("Zur Bibliothek") } })
            }
        }
        compose.onNodeWithText("Noch keine Übungen").assertIsDisplayed()
        compose.onNodeWithText("Lade ein Paket mit Übungen.").assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasText("🐾", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)

        // What TalkBack reads, in order: the emoji is not part of it.
        val texts = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().let { root ->
            buildList {
                fun walk(node: SemanticsNode) {
                    node.config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
                    node.children.forEach(::walk)
                }
                walk(root)
            }
        }
        assertEquals(listOf("Noch keine Übungen", "Lade ein Paket mit Übungen.", "Zur Bibliothek"), texts)
    }
}
