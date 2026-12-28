package io.github.michaelstetefeldt.pfotenwissen

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The first start, while the bundled packs are imported: TalkBack hears "Pfotenwissen wird vorbereitet", not "Pfotenabdrücke". */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PreparingScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun talkBackSkipsTheEmoji() {
        compose.setContent { PfotenwissenTheme { PreparingScreen() } }
        compose.onNodeWithText("Pfotenwissen wird vorbereitet …").assertIsDisplayed()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasText("🐾", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
