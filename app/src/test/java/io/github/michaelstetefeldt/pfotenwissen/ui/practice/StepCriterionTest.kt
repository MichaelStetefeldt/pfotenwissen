package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import org.junit.Test
import kotlin.test.assertEquals

/** "Weiter, wenn" once per step: the packs write it themselves, other packs may leave it to the app. */
class StepCriterionTest {

    @Test
    fun aCriterionThatSaysItItselfStaysAsItIs() {
        // As in the bundled pack (hund-signale-ue-001, step s1): only the beginning is set in bold.
        val criterion = "Weiter, wenn dein Wort feststeht und etwa 10 kleine Leckerlis bereitliegen."
        assertEquals("Weiter, wenn" to " dein Wort feststeht und etwa 10 kleine Leckerlis bereitliegen.", StepCriterion.parts(criterion))
        assertEquals(criterion, StepCriterion.line(criterion))
    }

    @Test
    fun aBareConditionGetsTheBeginningInFront() {
        assertEquals("Weiter, wenn: " to "Klappt 8 von 10 Mal", StepCriterion.parts("Klappt 8 von 10 Mal"))
        assertEquals("Weiter, wenn: Klappt 8 von 10 Mal", StepCriterion.line("Klappt 8 von 10 Mal"))
    }

    @Test
    fun otherPacksMayWriteTheBeginningSlightlyDifferently() {
        assertEquals("weiter, wenn" to " er 8 von 10 Mal sitzt", StepCriterion.parts("weiter, wenn er 8 von 10 Mal sitzt"))
        assertEquals("Weiter wenn" to " er 8 von 10 Mal sitzt", StepCriterion.parts("Weiter wenn er 8 von 10 Mal sitzt"))
        assertEquals("Weiter, wenn:" to " er 8 von 10 Mal sitzt", StepCriterion.parts("Weiter, wenn: er 8 von 10 Mal sitzt"))
        assertEquals("Weiter, wenn er 8 von 10 Mal sitzt", StepCriterion.line("  Weiter, wenn er 8 von 10 Mal sitzt "))
    }
}
