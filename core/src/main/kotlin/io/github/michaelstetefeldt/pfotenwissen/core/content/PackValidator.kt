package io.github.michaelstetefeldt.pfotenwissen.core.content

/**
 * Checks a pack before it goes into the database. The app refuses packs with errors,
 * so a broken or hostile download can never corrupt the local database.
 */
object PackValidator {

    data class Result(val errors: List<String>, val warnings: List<String>) {
        val isValid: Boolean get() = errors.isEmpty()
    }

    private val PACK_ID = Regex("^[a-z0-9][a-z0-9-]{1,63}$")
    private val ITEM_ID = Regex("^[A-Za-z0-9._-]{1,100}$")

    const val MAX_QUESTIONS = 10_000
    const val MAX_GAME_ITEMS = 10_000
    private const val MAX_TEXT = 3_000

    fun validate(pack: ContentPack, supportedFormat: Int = CONTENT_FORMAT): Result {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (pack.format > supportedFormat) {
            errors += "Das Paket braucht eine neuere App-Version (Format ${pack.format})."
            return Result(errors, warnings)
        }
        if (!PACK_ID.matches(pack.id)) errors += "Ungültige Paket-ID '${pack.id}'."
        if (pack.version < 1) errors += "Ungültige Paketversion ${pack.version}."
        if (pack.title.isBlank()) errors += "Paket ohne Titel."
        if (!PACK_ID.matches(pack.topic.id)) errors += "Ungültige Themen-ID '${pack.topic.id}'."
        if (pack.topic.title.isBlank()) errors += "Thema ohne Titel."
        if (pack.questions.size > MAX_QUESTIONS) errors += "Zu viele Fragen (${pack.questions.size})."
        if (pack.games.size > MAX_GAME_ITEMS) errors += "Zu viele Spielinhalte (${pack.games.size})."
        if (pack.questions.isEmpty() && pack.games.size == 0) errors += "Das Paket enthält keine Inhalte."

        val categoryIds = mutableSetOf<String>()
        for (c in pack.categories) {
            if (!ITEM_ID.matches(c.id)) errors += "Ungültige Kategorie-ID '${c.id}'."
            if (!categoryIds.add(c.id)) errors += "Kategorie '${c.id}' ist doppelt."
            if (c.title.isBlank()) errors += "Kategorie '${c.id}' hat keinen Titel."
        }
        val knownTags = pack.tags.keys
        val ids = mutableSetOf<String>()

        fun checkCommon(id: String, category: String, tags: List<String>) {
            if (!ITEM_ID.matches(id)) errors += "Ungültige ID '$id'."
            if (!ids.add(id)) errors += "ID '$id' ist doppelt."
            if (category !in categoryIds) errors += "$id: unbekannte Kategorie '$category'."
            for (t in tags) if (t !in knownTags) warnings += "$id: Tag '$t' hat keine Beschriftung."
        }

        fun checkText(id: String, field: String, value: String, required: Boolean = true) {
            if (required && value.isBlank()) errors += "$id: '$field' ist leer."
            if (value.length > MAX_TEXT) errors += "$id: '$field' ist zu lang."
        }

        for (q in pack.questions) {
            checkCommon(q.id, q.category, q.tags)
            checkText(q.id, "question", q.question)
            checkText(q.id, "explanation", q.explanation, required = false)
            q.nuance?.let { checkText(q.id, "nuance", it, required = false) }
            q.source?.let { checkText(q.id, "source", it, required = false) }
            if (q.answers.size !in 2..6) errors += "${q.id}: braucht 2–6 Antworten."
            q.answers.forEach { checkText(q.id, "answer", it) }
            if (q.answers.map { it.trim().lowercase() }.toSet().size != q.answers.size) errors += "${q.id}: doppelte Antworten."
            if (q.correct.isEmpty()) errors += "${q.id}: keine richtige Antwort."
            if (q.correct.toSet().size != q.correct.size) errors += "${q.id}: doppelte Lösungsindizes."
            if (q.correct.any { it !in q.answers.indices }) errors += "${q.id}: Lösungsindex außerhalb der Antworten."
            if (q.correct.size >= q.answers.size) errors += "${q.id}: mindestens eine Antwort muss falsch sein."
            if (q.difficulty !in 1..3) errors += "${q.id}: Schwierigkeit muss 1–3 sein."
        }
        for (t in pack.games.truefalse) {
            checkCommon(t.id, t.category, t.tags)
            checkText(t.id, "statement", t.statement)
        }
        for (p in pack.games.pairs) {
            checkCommon(p.id, p.category, p.tags)
            checkText(p.id, "term", p.term)
            checkText(p.id, "definition", p.definition)
        }
        for (s in pack.games.categorize) {
            checkCommon(s.id, s.category, s.tags)
            checkText(s.id, "title", s.title)
            if (s.categories.size !in 2..4) errors += "${s.id}: braucht 2–4 Kategorien."
            if (s.items.size < 4) errors += "${s.id}: braucht mindestens 4 Einträge."
            s.categories.forEach { checkText(s.id, "category", it) }
            s.items.forEach { e ->
                checkText(s.id, "item", e.text)
                if (e.category !in s.categories.indices) errors += "${s.id}: Eintrag '${e.text}' hat einen ungültigen Kategorie-Index."
            }
        }
        for (s in pack.games.sequences) {
            checkCommon(s.id, s.category, s.tags)
            checkText(s.id, "title", s.title)
            if (s.steps.size !in 3..8) errors += "${s.id}: braucht 3–8 Schritte."
            s.steps.forEach { checkText(s.id, "step", it) }
            if (s.steps.map { it.trim().lowercase() }.toSet().size != s.steps.size) errors += "${s.id}: doppelte Schritte."
        }
        for (s in pack.games.scenarios) {
            checkCommon(s.id, s.category, s.tags)
            checkText(s.id, "situation", s.situation)
            checkText(s.id, "question", s.question)
            if (s.options.size !in 2..6) errors += "${s.id}: braucht 2–6 Optionen."
            s.options.forEach { checkText(s.id, "option", it) }
            if (s.correct !in s.options.indices) errors += "${s.id}: Lösungsindex außerhalb der Optionen."
        }
        return Result(errors.distinct(), warnings.distinct())
    }
}
