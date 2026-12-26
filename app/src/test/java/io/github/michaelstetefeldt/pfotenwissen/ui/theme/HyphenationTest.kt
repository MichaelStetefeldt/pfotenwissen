package io.github.michaelstetefeldt.pfotenwissen.ui.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.SamplePractice
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ConfirmDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import io.github.michaelstetefeldt.pfotenwissen.ui.navigation.AppTabBar
import io.github.michaelstetefeldt.pfotenwissen.ui.navigation.Routes
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PRACTICE_INTRO
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Running text is hyphenated by German rules, whatever language the phone is set to (here English, as in all tests): on
 * a narrow phone with the largest font, the introduction to "Üben" no longer cuts "zusammengestellt" anywhere and
 * without a hyphen. Headings, buttons, text fields, dialog titles and the tab bar keep their words whole (M1).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h711dp-420dpi", fontScale = 2.0f)
class HyphenationTest {

    @get:Rule
    val compose = createComposeRule()

    private fun layoutOf(text: String): TextLayoutResult {
        val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    @Test
    fun aLongWordOfTheIntroductionBreaksAtASyllable() {
        compose.setContent {
            PfotenwissenTheme {
                PracticeScreen(PracticeUiState(loading = false, groups = SamplePractice.groups), onOpen = {}, onLibrary = {}, onSettings = {})
            }
        }
        val layout = layoutOf(PRACTICE_INTRO)
        val start = PRACTICE_INTRO.indexOf(WORD)
        val breaks = (0 until layout.lineCount - 1).map { layout.getLineEnd(it) }.filter { it > start && it < start + WORD.length }
        assertTrue(breaks.isNotEmpty(), "\"$WORD\" is wider than the column here")
        for (end in breaks) {
            val before = PRACTICE_INTRO.substring(start, end)
            assertTrue(before in SYLLABLES, "\"$WORD\" broken after \"$before\"")
        }
    }

    @Test
    fun onlyRunningTextIsHyphenated() {
        compose.setContent {
            PfotenwissenTheme {
                Column {
                    SectionTitle("Überschrift")
                    Text("Fließtext groß", style = MaterialTheme.typography.bodyLarge)
                    Text("Fließtext", style = MaterialTheme.typography.bodyMedium)
                    Text("Fließtext klein", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {}) { Text("Knopf") }
                    OutlinedTextField(value = "Eingabe", onValueChange = {})
                    Text("Ohne eigenen Stil")
                    AppTabBar(currentRoute = Routes.PRACTICE, onSelect = {})
                }
                ConfirmDialog(title = "Dialogtitel", text = "Dialogtext", confirmLabel = "OK", onConfirm = {}, onDismiss = {})
            }
        }
        for (text in listOf("Fließtext groß", "Fließtext", "Fließtext klein", "Dialogtext")) {
            val style = layoutOf(text).layoutInput.style
            assertEquals(Hyphens.Auto, style.hyphens, text)
            assertEquals(LineBreak.Paragraph, style.lineBreak, text)
            assertEquals(LocaleList("de"), style.localeList, text)
        }
        for (text in listOf("Überschrift", "Knopf", "Eingabe", "Ohne eigenen Stil", "Dialogtitel", "OK", "Üben", "Bibliothek")) {
            assertNotEquals(Hyphens.Auto, layoutOf(text).layoutInput.style.hyphens, text)
        }
    }

    private companion object {
        const val WORD = "zusammengestellt"

        /** Where German may hyphenate it: zu-sam-men-ge-stellt. */
        val SYLLABLES = setOf("zu", "zusam", "zusammen", "zusammenge")
    }
}
