package io.github.michaelstetefeldt.pfotenwissen.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** "Lizenztexte": the notices the build copies from THIRD_PARTY_NOTICES.md, complete to the last line. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class LicensesScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theLinesOfAParagraphAreJoined() {
        val text = "# Titel\n\nerste Zeile\n   zweite Zeile\n\n- eins\n- zwei\n  weiter\n\n#### Klein\n```\n   Lizenz\n   Text\n```\nEnde\n"
        assertEquals(
            listOf(
                NoticeBlock("Titel", 1),
                NoticeBlock("erste Zeile zweite Zeile", 0),
                NoticeBlock("• eins\n• zwei weiter", 0),
                NoticeBlock("Klein", 3),
                NoticeBlock("Lizenz Text", 0),
                NoticeBlock("Ende", 0),
            ),
            parseNotices(text),
        )
        assertEquals(emptyList(), parseNotices("\n\n"))
    }

    @Test
    fun theWholeFileIsShown() {
        compose.setContent { PfotenwissenTheme { LicensesRoute(onBack = {}) } }
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Fremde Bestandteile und ihre Lizenzen").assertIsDisplayed()
        for (part in listOf("Copyright (c) 2021 Alex Barceló", "Permission is hereby granted", "limitations under the License.")) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(part, substring = true))
            compose.onNodeWithText(part, substring = true).assertIsDisplayed()
        }
    }
}
