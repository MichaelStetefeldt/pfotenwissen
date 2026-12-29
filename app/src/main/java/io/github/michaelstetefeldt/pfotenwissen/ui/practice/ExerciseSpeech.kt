package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Exercise

/**
 * What gets read aloud of an exercise ([io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ArticleReader] speaks it):
 * everything the page shows in its order, without the links to articles, the sources and the comment part. During
 * training the hands are busy, so a single step can be read on its own as well.
 */
object ExerciseSpeech {
    /** The whole exercise. */
    fun partsFor(exercise: Exercise): List<String> = buildList {
        val body = exercise.body
        add(exercise.title)
        if (exercise.goal.isNotBlank()) add("Ziel: ${exercise.goal}")
        if (body.distinction.isNotBlank()) add("Abgrenzung: ${body.distinction}")
        if (body.expectation.isNotBlank()) add("Realistische Erwartung: ${body.expectation}")
        if (body.safety.isNotEmpty()) {
            add("Sicherheit.")
            addAll(body.safety)
        }
        exercise.steps.forEachIndexed { i, step -> addAll(stepParts(i + 1, step)) }
        if (body.rules.isNotEmpty()) {
            add("Regeln.")
            addAll(body.rules)
        }
        if (body.alternatives.isNotEmpty()) {
            add("Andere Wege.")
            addAll(body.alternatives)
        }
        if (body.basis.isNotBlank()) add("Grundlage: ${body.basis}")
    }

    /** One step, as the step's own button reads it; nothing if the exercise has no such step (any more). */
    fun partsForStep(exercise: Exercise, stepId: String): List<String> {
        val index = exercise.steps.indexOfFirst { it.id == stepId }
        return if (index < 0) emptyList() else stepParts(index + 1, exercise.steps[index])
    }

    /** "Schritt 2: Handzeichen", the text, "Weiter, wenn …" once ([StepCriterion]). */
    private fun stepParts(number: Int, step: ExerciseStep): List<String> = buildList {
        add("Schritt $number: ${step.title}")
        add(step.text)
        if (step.criterion.isNotBlank()) add(StepCriterion.line(step.criterion))
    }
}
