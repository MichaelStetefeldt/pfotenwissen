package io.github.michaelstetefeldt.pfotenwissen.ui.library

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdate
import io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState
import io.github.michaelstetefeldt.pfotenwissen.ui.SampleData
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** "Nach Updates suchen" looks for packs and for a new app version: the library says which is which. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class LibraryUpdatesTest {

    @get:Rule
    val compose = createComposeRule()

    private val dismissed = mutableListOf<String>()

    /** Searched just now: every pack is up to date. */
    private val upToDate = UpdateState.Done(listOf(SampleData.offer.copy(status = PackStatus.INSTALLED, installedVersion = 1)), emptyList(), 0)

    private fun show(state: LibraryUiState) = compose.setContent {
        PfotenwissenTheme {
            LibraryScreen(
                state = state,
                message = null,
                onMessageShown = {},
                onCheck = {},
                onInstall = {},
                onUninstall = {},
                onImportFile = {},
                onSelectTopic = {},
                onAddSource = {},
                onRemoveSource = {},
                onToggleSource = { _, _ -> },
                onSettings = {},
                onDismissAppUpdate = { dismissed += it },
            )
        }
    }

    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    @Test
    fun upToDatePacksAndANewAppVersionAreToldApart() {
        show(LibraryUiState(loading = false, update = upToDate, appUpdate = AppUpdate("0.12.0", "https://github.com/x/y/releases/tag/v0.12.0")))
        scrollTo("Alle Inhalte aktuell ✓")
        compose.onNodeWithText("Alle Inhalte aktuell ✓").assertIsDisplayed()
        scrollTo("Neue App-Version 0.12.0 verfügbar")
        compose.onNodeWithText("Später").performClick()
        assertEquals(listOf("0.12.0"), dismissed, "puts off this version, as on the start page")
    }

    @Test
    fun withTheDailySearchSwitchedOffTheLibrarySaysTheAppVersionWasNotAskedFor() {
        show(LibraryUiState(loading = false, update = upToDate, checksAppVersion = false))
        val note = "Nach einer neuen App-Version fragt die App nur, solange „Täglich nach neuen Inhalten suchen“ eingeschaltet ist."
        scrollTo(note)
        compose.onNodeWithText(note).assertIsDisplayed()
    }
}
