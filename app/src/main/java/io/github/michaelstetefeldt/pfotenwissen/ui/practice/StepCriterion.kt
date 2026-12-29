package io.github.michaelstetefeldt.pfotenwissen.ui.practice

/**
 * When a step is done, as the page shows it and the reader says it. The official packs write the whole sentence into
 * the criterion ("Weiter, wenn er sich in 8 von 10 Versuchen hinlegt.", content/SPEC.md). Another pack may write only
 * the condition ("Klappt 8 von 10 Mal"); only then does "Weiter, wenn:" go in front. So a step never says it twice.
 */
internal object StepCriterion {
    /** What the app puts in front of a criterion that does not start with it. */
    const val LEAD = "Weiter, wenn: "

    /** "Weiter, wenn" at the start of a criterion, in any case, also without the comma or with a colon after it. */
    private val OWN_LEAD = Regex("""^weiter,?\s+wenn\b:?""", RegexOption.IGNORE_CASE)

    /** The beginning the page sets in bold, and the rest: together they are the line. */
    fun parts(criterion: String): Pair<String, String> {
        val text = criterion.trim()
        val own = OWN_LEAD.find(text) ?: return LEAD to text
        return own.value to text.substring(own.value.length)
    }

    /** The whole line, as it is read aloud. */
    fun line(criterion: String): String = parts(criterion).let { (lead, rest) -> lead + rest }
}
