package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.font.FontWeight
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.data.content.AndroidBundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Exercise
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ReaderState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The criteria of the bundled exercises, on the page and read aloud. The packs write the whole sentence ("Weiter, wenn
 * …", content/SPEC.md), so the app must not put "Weiter, wenn:" in front of it again: with the v3 packs every step but
 * the last said "Weiter, wenn: Weiter, wenn …", on screen and when read.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PackCriteriaTest {

    @get:Rule
    val compose = createComposeRule()

    private object Offline : ContentFetcher {
        override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
    }

    /** Every exercise of the bundled packs, as the app opens it after a fresh install. */
    private fun bundledExercises(): List<Exercise> = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // A build without its packs has nothing to show here: that is an error, not a skipped test.
        assertTrue(AndroidBundledAssets(context.assets).packFiles().isNotEmpty(), "Dieser Build enthält keine mitgelieferten Pakete.")
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val db = AppDatabase.inMemory(context)
        try {
            val app = AppContainer(context, database = db, fetcher = Offline)
            app.content.ensureReady()
            val topic = app.content.topics.first().single()
            val listed = app.exercises.observeGroups(topic.id).first().flatMap { it.exercises }
            assertTrue(listed.isNotEmpty(), "Die mitgelieferten Pakete bringen keine Übungen mit.")
            listed.map { assertNotNull(app.exercises.observeExercise(it.id).first(), "${it.id} opens") }
        } finally {
            db.close()
        }
    }

    @Test
    fun everyCriterionOfThePacksIsReadWithWeiterWennOnce() {
        var criteria = 0
        for (exercise in bundledExercises()) {
            for (step in exercise.steps.filter { it.criterion.isNotBlank() }) {
                criteria++
                val read = ExerciseSpeech.partsForStep(exercise, step.id).last()
                assertEquals(1, WEITER_WENN.findAll(read).count(), "${exercise.id}#${step.id}: $read")
                assertTrue(read.endsWith(step.criterion.trim()), "${exercise.id}#${step.id}: the words of the pack, unchanged: $read")
            }
            // Read as a whole: once per criterion. The packs have the words nowhere else.
            val said = ExerciseSpeech.partsFor(exercise).sumOf { WEITER_WENN.findAll(it).count() }
            assertEquals(exercise.steps.count { it.criterion.isNotBlank() }, said, "${exercise.id}, read as a whole")
        }
        assertTrue(criteria > 0, "Die mitgelieferten Übungen haben keine Kriterien.")
    }

    @Test
    fun thePageShowsACriterionOfThePackAsWrittenWithItsBeginningInBold() {
        val exercise = bundledExercises().single { it.id == MARKERWORT }
        // „Weiter, wenn dein Wort feststeht und etwa 10 kleine Leckerlis bereitliegen.“ in the v3 pack.
        val step = exercise.steps.first { it.criterion.isNotBlank() }
        assertTrue(step.criterion.startsWith("Weiter, wenn "), "the pack writes the whole sentence: ${step.criterion}")
        compose.setContent {
            PfotenwissenTheme {
                ExerciseScreen(
                    state = ExerciseUiState(loading = false, exercise = exercise),
                    readerState = ReaderState.Idle,
                    onRead = {},
                    onStopReading = {},
                    onStepDone = { _, _ -> },
                    onReset = {},
                    onAddComment = {},
                    onOpenArticle = {},
                    onComments = {},
                    onBack = {},
                    feedbackPrompt = FeedbackPrompt.Answered,
                )
            }
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(step.criterion))
        val line = compose.onNodeWithText(step.criterion).fetchSemanticsNode().config[SemanticsProperties.Text].single()
        val bold = line.spanStyles.single()
        assertEquals(FontWeight.SemiBold, bold.item.fontWeight)
        assertEquals("Weiter, wenn", line.text.substring(bold.start, bold.end))
        compose.onAllNodesWithText("Weiter, wenn:", substring = true).assertCountEquals(0)
    }

    private companion object {
        /** „Markerwort“: its first step is the example of the review. */
        const val MARKERWORT = "hund-signale-ue-001"

        val WEITER_WENN = Regex("weiter, wenn", RegexOption.IGNORE_CASE)
    }
}
