package io.github.michaelstetefeldt.pfotenwissen.ui.library

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackOffer
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The library names the exercises of a pack, installed or offered, but only if it has some. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp")
class LibraryExerciseCountTest {

    @get:Rule
    val compose = createComposeRule()

    private val topic = TopicEntity("hundeerziehung", "Hundeerziehung", "Grundwissen für den Alltag mit Hund", "🐕")

    private fun installed(id: String, exercises: Int) = PackEntity(
        id = id, topicId = topic.id, title = "Paket $id", description = "", version = 3, origin = PackOrigin.BUNDLED, sourceUrl = null,
        installedAt = 0, questionCount = 322, gameItemCount = 272, articleCount = 78, exerciseCount = exercises,
    )

    private fun offer(id: String, exercises: Int) = PackOffer(
        entry = IndexEntry(id, topic.id, "Angebot $id", version = 1, file = "packs/$id.json", questions = 28, gameItems = 24, articles = 6, exercises = exercises),
        sourceUrl = "https://example.org/index.json",
        packUrl = "https://example.org/packs/$id.json",
        status = PackStatus.NEW,
        installedVersion = null,
    )

    private fun show(packs: List<PackEntity>, offers: List<PackOffer>) = compose.setContent {
        PfotenwissenTheme {
            LibraryScreen(
                state = LibraryUiState(
                    loading = false,
                    groups = listOf(TopicGroup(topic, packs.map { InstalledPack(it, removable = false) })),
                    selectedTopic = topic.id,
                    update = UpdateState.Done(offers, emptyList(), 0),
                ),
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
            )
        }
    }

    private fun count(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size

    @Test
    fun packsWithExercisesSaySoAndOthersDoNot() {
        show(
            packs = listOf(installed("grundwissen", exercises = 13), installed("eins", exercises = 1), installed("mythen", exercises = 0)),
            offers = listOf(offer("neu", exercises = 13), offer("ohne", exercises = 0)),
        )
        assertEquals(1, count("78 Artikel · 13 Übungen · mitgeliefert"), "installed, after the articles")
        assertEquals(1, count("78 Artikel · 1 Übung · mitgeliefert"), "one exercise")
        assertEquals(1, count("6 Artikel · 13 Übungen"), "offered")
        assertEquals(3, count("Übung"), "nothing for the packs without exercises")
    }
}
