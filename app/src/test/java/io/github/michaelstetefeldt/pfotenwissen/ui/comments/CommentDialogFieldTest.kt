package io.github.michaelstetefeldt.pfotenwissen.ui.comments

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * What someone types into a comment stays as typed. The dialog passes its running text on to the field (hyphens, and
 * lines broken for the whole paragraph), which would put hyphens into their words and move the lines above the cursor
 * while they type. The field breaks its lines simply, as Android's own text fields do.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CommentDialogFieldTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theFieldBreaksItsLinesSimply() {
        compose.setContent {
            PfotenwissenTheme {
                CommentDialog(title = "Kommentar zum Artikel", context = "Ein Titel", initialText = "Ein Kommentar", onSave = { _, _ -> }, onDismiss = {})
            }
        }
        val field = compose.onNode(hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        field.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val style = layouts.single().layoutInput.style
        assertNotEquals(Hyphens.Auto, style.hyphens)
        assertEquals(LineBreak.Simple, style.lineBreak)
    }
}
