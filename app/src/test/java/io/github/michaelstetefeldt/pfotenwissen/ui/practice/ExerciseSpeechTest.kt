package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import io.github.michaelstetefeldt.pfotenwissen.ui.SamplePractice
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What reading aloud says: the page in its order, without links to articles and without sources (M6). */
class ExerciseSpeechTest {

    private val platz = SamplePractice.platz

    @Test
    fun theWholeExerciseInTheOrderOfThePage() {
        val parts = ExerciseSpeech.partsFor(platz)
        val body = platz.body
        val expected = listOf("Platz", "Ziel: ${platz.goal}", "Abgrenzung: ${body.distinction}", "Realistische Erwartung: ${body.expectation}", "Sicherheit.") +
            body.safety +
            body.steps.flatMapIndexed { i, step ->
                listOfNotNull("Schritt ${i + 1}: ${step.title}", step.text, step.criterion.takeIf { it.isNotBlank() }?.let { "Weiter, wenn: $it" })
            } +
            listOf("Regeln.") + body.rules + listOf("Andere Wege.") + body.alternatives + listOf("Grundlage: vor allem Praxiswissen")
        assertEquals(expected, parts)
        assertTrue(platz.articles.none { article -> parts.any { article.title in it } }, "no links to articles")
    }

    @Test
    fun oneStepOnItsOwn() {
        assertEquals(
            listOf("Schritt 2: Handzeichen", platz.steps[1].text, "Weiter, wenn: Klappt 8 von 10 Mal ohne Futter in der Zeichenhand"),
            ExerciseSpeech.partsForStep(platz, "s2"),
        )
        // The last step has no criterion.
        assertEquals(listOf("Schritt 4: Schwerer machen", platz.steps[3].text), ExerciseSpeech.partsForStep(platz, "s4"))
        assertEquals(emptyList(), ExerciseSpeech.partsForStep(platz, "s9"), "a step the exercise does not have (any more)")
    }

    @Test
    fun emptyFieldsAreLeftOut() {
        val bare = platz.copy(goal = "", body = platz.body.copy(distinction = "", expectation = "", safety = emptyList(), rules = emptyList(), alternatives = emptyList(), basis = ""))
        assertEquals(listOf("Platz") + platz.steps.indices.flatMap { ExerciseSpeech.partsForStep(platz, platz.steps[it].id) }, ExerciseSpeech.partsFor(bare))
    }
}
