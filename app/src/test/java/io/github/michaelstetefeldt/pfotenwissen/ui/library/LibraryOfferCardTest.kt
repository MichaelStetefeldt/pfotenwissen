package io.github.michaelstetefeldt.pfotenwissen.ui.library

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackOffer
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * An offer in the library says what it brings: a pack that is new, a newer version, or the rest of the version that is
 * installed already - what an older app left out of it. The last one has no step between versions to show.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp")
class LibraryOfferCardTest {

    @get:Rule
    val compose = createComposeRule()

    private val installed = mutableListOf<String>()

    private fun offer(id: String, version: Int, status: PackStatus, installedVersion: Int?) = PackOffer(
        entry = IndexEntry(id, "hundeerziehung", "Angebot $id", version = version, file = "packs/$id.json", questions = 28, gameItems = 24),
        sourceUrl = "https://example.org/index.json",
        packUrl = "https://example.org/packs/$id.json",
        status = status,
        installedVersion = installedVersion,
    )

    private fun show(offers: List<PackOffer>) = compose.setContent {
        PfotenwissenTheme {
            LibraryScreen(
                state = LibraryUiState(loading = false, selectedTopic = "hundeerziehung", update = UpdateState.Done(offers, emptyList(), 0)),
                message = null,
                onMessageShown = {},
                onCheck = {},
                onInstall = { installed += it.entry.id },
                onUninstall = {},
                onImportFile = {},
                onSelectTopic = {},
                onAddSource = {},
                onRemoveSource = {},
                onToggleSource = { _, _ -> },
                onSettings = {},
            )
        }
    }

    private fun count(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size

    @Test
    fun eachOfferSaysWhatItBrings() {
        show(
            listOf(
                offer("neu", version = 1, PackStatus.NEW, installedVersion = null),
                offer("grundwissen", version = 3, PackStatus.UPDATE_AVAILABLE, installedVersion = 2),
                offer("mythen", version = 3, PackStatus.UPDATE_AVAILABLE, installedVersion = 3),
            ),
        )
        assertEquals(1, count("Neu · Version 1 · 28 Fragen"))
        assertEquals(1, count("Update: Version 2 → 3 · 28 Fragen"))
        assertEquals(1, count("Ergänzung zu Version 3 · 28 Fragen"), "the same version, completed")
        assertEquals(0, count("Version 3 → 3"), "no step from a version to itself")

        compose.onNode(hasText("Laden") and hasClickAction()).assertExists()
        compose.onNode(hasText("Aktualisieren") and hasClickAction()).assertExists()
        compose.onNodeWithText("Ergänzen").performClick()
        assertEquals(listOf("mythen"), installed)
    }

    @Test
    fun theKindFollowsStatusAndVersions() {
        assertEquals(OfferKind.NEW, offerKind(offer("a", version = 1, PackStatus.NEW, installedVersion = null)))
        assertEquals(OfferKind.UPDATE, offerKind(offer("a", version = 4, PackStatus.UPDATE_AVAILABLE, installedVersion = 3)))
        assertEquals(OfferKind.COMPLETION, offerKind(offer("a", version = 3, PackStatus.UPDATE_AVAILABLE, installedVersion = 3)))
    }

    /** The card calls an offer a completion exactly when the start page does (PackOffer.completesInstalled). */
    @Test
    fun aCompletionIsWhatTheStartPageCallsOne() {
        for (status in PackStatus.entries) for (installedVersion in listOf(null, 2, 3, 4)) {
            val offer = offer("a", version = 3, status, installedVersion)
            assertEquals(offer.completesInstalled, offerKind(offer) == OfferKind.COMPLETION, "$status, installed $installedVersion")
            if (!offer.completesInstalled) {
                val expected = if (status == PackStatus.UPDATE_AVAILABLE) OfferKind.UPDATE else OfferKind.NEW
                assertEquals(expected, offerKind(offer), "$status, installed $installedVersion")
            }
        }
    }
}
