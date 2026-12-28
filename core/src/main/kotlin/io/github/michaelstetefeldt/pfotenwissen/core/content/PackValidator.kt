package io.github.michaelstetefeldt.pfotenwissen.core.content

/**
 * Checks a pack before it goes into the database. The app refuses packs with errors,
 * so a broken or hostile download can never corrupt the local database.
 *
 * Every text has an upper length limit: Android cannot read a database row larger than its 2 MB
 * cursor window, and an oversized row would crash the app at every start.
 * (Ids already owned by another installed pack are refused by the importer, which knows the database.)
 */
object PackValidator {

    data class Result(val errors: List<String>, val warnings: List<String>) {
        val isValid: Boolean get() = errors.isEmpty()
    }

    private val PACK_ID = Regex("^[a-z0-9][a-z0-9-]{1,63}$")
    private val ITEM_ID = Regex("^[A-Za-z0-9._-]{1,100}$")

    /** Ids of exercise steps: ticks hang on them, so they never contain "#" or ":" (see content/retired.json). */
    val STEP_ID = Regex("^[A-Za-z0-9._-]{1,32}$")

    const val MAX_QUESTIONS = 10_000
    const val MAX_GAME_ITEMS = 10_000
    const val MAX_ARTICLES = 2_000
    const val MAX_EXERCISES = 2_000
    const val MAX_SYNONYM_GROUPS = 2_000
    const val MAX_SOURCE_LINK_ENTRIES = 5_000
    private const val MAX_SECTIONS = 12
    private const val MAX_POINTS = 12
    private const val MAX_SOURCES = 12
    private const val MAX_LINKS = 50
    private const val MAX_STEPS = 12
    /** Terms and targets of one synonym group together. */
    private const val MAX_TERMS = 12
    private const val MAX_TERM = 60
    private const val MAX_LINKS_PER_SOURCE = 4
    private const val MAX_LINK_LABEL = 60
    /** A whole article is one database row: even with 3-byte characters this stays far below 2 MB. */
    private const val MAX_ARTICLE_CHARS = 60_000
    /** The same for an exercise. */
    private const val MAX_EXERCISE_CHARS = 60_000
    private const val MAX_TEXT = 3_000
    private const val MAX_DESCRIPTION = 1_000
    private const val MAX_TITLE = 200
    private const val MAX_TAG_LABEL = 60
    private const val MAX_ICON = 16
    private const val MAX_TAGS_PER_PACK = 500
    private const val MAX_TAGS_PER_ITEM = 20
    private const val MAX_SORT_ENTRIES = 60

    fun validate(pack: ContentPack, supportedFormat: Int = CONTENT_FORMAT): Result {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (pack.format > supportedFormat) {
            errors += "Das Paket braucht eine neuere App-Version (Format ${pack.format})."
            return Result(errors, warnings)
        }
        fun checkLength(owner: String, field: String, value: String, max: Int, required: Boolean = false) {
            if (required && value.isBlank()) errors += "$owner: '$field' ist leer."
            if (value.length > max) errors += "$owner: '$field' ist zu lang (${value.length} von höchstens $max Zeichen)."
        }

        if (!PACK_ID.matches(pack.id)) errors += "Ungültige Paket-ID '${pack.id.take(80)}'."
        if (pack.version < 1) errors += "Ungültige Paketversion ${pack.version}."
        checkLength("Paket", "title", pack.title, MAX_TITLE, required = true)
        checkLength("Paket", "description", pack.description, MAX_DESCRIPTION)
        checkLength("Paket", "language", pack.language, 16)
        if (!PACK_ID.matches(pack.topic.id)) errors += "Ungültige Themen-ID '${pack.topic.id.take(80)}'."
        checkLength("Thema", "title", pack.topic.title, MAX_TITLE, required = true)
        checkLength("Thema", "description", pack.topic.description, MAX_DESCRIPTION)
        checkLength("Thema", "icon", pack.topic.icon, MAX_ICON)
        if (pack.tags.size > MAX_TAGS_PER_PACK) errors += "Zu viele Tags (${pack.tags.size})."
        for ((tag, label) in pack.tags) {
            if (!ITEM_ID.matches(tag)) errors += "Ungültige Tag-ID '${tag.take(80)}'."
            checkLength("Tag '${tag.take(80)}'", "label", label, MAX_TAG_LABEL, required = true)
        }
        if (pack.questions.size > MAX_QUESTIONS) errors += "Zu viele Fragen (${pack.questions.size})."
        if (pack.games.size > MAX_GAME_ITEMS) errors += "Zu viele Spielinhalte (${pack.games.size})."
        if (pack.articles.size > MAX_ARTICLES) errors += "Zu viele Artikel (${pack.articles.size})."
        // Articles alone are not enough: the first beta (no article support) would offer such a pack and
        // only refuse it after the download.
        if (pack.questions.isEmpty() && pack.games.size == 0) errors += "Das Paket enthält keine Fragen und keine Spielinhalte."

        val categoryIds = mutableSetOf<String>()
        for (c in pack.categories) {
            if (!ITEM_ID.matches(c.id)) errors += "Ungültige Kategorie-ID '${c.id.take(80)}'."
            if (!categoryIds.add(c.id)) errors += "Kategorie '${c.id}' ist doppelt."
            checkLength("Kategorie '${c.id.take(80)}'", "title", c.title, MAX_TITLE, required = true)
            checkLength("Kategorie '${c.id.take(80)}'", "description", c.description, MAX_DESCRIPTION)
        }
        val knownTags = pack.tags.keys
        val ids = mutableSetOf<String>()

        fun checkCommon(id: String, category: String, tags: List<String>) {
            if (!ITEM_ID.matches(id)) errors += "Ungültige ID '${id.take(80)}'."
            if (!ids.add(id)) errors += "ID '$id' ist doppelt."
            if (category !in categoryIds) errors += "$id: unbekannte Kategorie '${category.take(80)}'."
            if (tags.size > MAX_TAGS_PER_ITEM) errors += "$id: zu viele Tags (${tags.size})."
            for (t in tags) {
                if (!ITEM_ID.matches(t)) errors += "$id: ungültiger Tag '${t.take(80)}'."
                else if (t !in knownTags) warnings += "$id: Tag '$t' hat keine Beschriftung."
            }
        }

        fun checkText(id: String, field: String, value: String, required: Boolean = true) =
            checkLength(id.take(100), field, value, MAX_TEXT, required)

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
            checkText(t.id, "explanation", t.explanation, required = false)
        }
        for (p in pack.games.pairs) {
            checkCommon(p.id, p.category, p.tags)
            checkText(p.id, "term", p.term)
            checkText(p.id, "definition", p.definition)
        }
        for (s in pack.games.categorize) {
            checkCommon(s.id, s.category, s.tags)
            checkLength(s.id, "title", s.title, MAX_TITLE, required = true)
            checkText(s.id, "explanation", s.explanation, required = false)
            if (s.categories.size !in 2..4) errors += "${s.id}: braucht 2–4 Kategorien."
            if (s.items.size !in 4..MAX_SORT_ENTRIES) errors += "${s.id}: braucht 4–$MAX_SORT_ENTRIES Einträge."
            s.categories.forEach { checkLength(s.id, "category", it, MAX_TITLE, required = true) }
            s.items.forEach { e ->
                checkText(s.id, "item", e.text)
                e.why?.let { checkLength(s.id, "why", it, MAX_DESCRIPTION) }
                if (e.category !in s.categories.indices) errors += "${s.id}: Eintrag '${e.text.take(80)}' hat einen ungültigen Kategorie-Index."
            }
        }
        for (s in pack.games.sequences) {
            checkCommon(s.id, s.category, s.tags)
            checkLength(s.id, "title", s.title, MAX_TITLE, required = true)
            checkLength(s.id, "instruction", s.instruction, MAX_DESCRIPTION)
            checkText(s.id, "explanation", s.explanation, required = false)
            if (s.steps.size !in 3..8) errors += "${s.id}: braucht 3–8 Schritte."
            s.steps.forEach { checkText(s.id, "step", it) }
            if (s.steps.map { it.trim().lowercase() }.toSet().size != s.steps.size) errors += "${s.id}: doppelte Schritte."
        }
        for (s in pack.games.scenarios) {
            checkCommon(s.id, s.category, s.tags)
            checkLength(s.id, "title", s.title, MAX_TITLE, required = true)
            checkText(s.id, "situation", s.situation)
            checkText(s.id, "explanation", s.explanation, required = false)
            checkText(s.id, "question", s.question)
            if (s.options.size !in 2..6) errors += "${s.id}: braucht 2–6 Optionen."
            s.options.forEach { checkText(s.id, "option", it) }
            if (s.correct !in s.options.indices) errors += "${s.id}: Lösungsindex außerhalb der Optionen."
        }
        val questionIds = pack.questions.map { it.id }.toSet()
        fun checkSections(id: String, field: String, sections: List<ArticleSection>) {
            if (sections.size > MAX_SECTIONS) errors += "$id: zu viele Abschnitte in '$field' (${sections.size})."
            sections.forEach { sec ->
                checkLength(id.take(100), "$field.heading", sec.heading, MAX_TITLE, required = true)
                checkText(id, "$field.text", sec.text)
                if (sec.points.size > MAX_POINTS) errors += "$id: zu viele Stichpunkte (${sec.points.size})."
                sec.points.forEach { checkText(id, "$field.points", it) }
            }
        }
        for (a in pack.articles) {
            checkCommon(a.id, a.category, a.tags)
            checkLength(a.id.take(100), "title", a.title, MAX_TITLE, required = true)
            checkLength(a.id.take(100), "teaser", a.teaser, MAX_DESCRIPTION)
            if (a.summary.size > MAX_POINTS) errors += "${a.id}: zu viele Punkte in 'summary' (${a.summary.size})."
            a.summary.forEach { checkText(a.id, "summary", it) }
            if (a.sections.isEmpty()) errors += "${a.id}: braucht mindestens einen Abschnitt."
            checkSections(a.id, "sections", a.sections)
            checkText(a.id, "tip", a.tip, required = false)
            checkSections(a.id, "deeper", a.deeper)
            if (a.sources.size > MAX_SOURCES) errors += "${a.id}: zu viele Quellen (${a.sources.size})."
            a.sources.forEach { checkLength(a.id.take(100), "source", it, MAX_TITLE, required = true) }
            if (a.questions.size > MAX_LINKS) errors += "${a.id}: zu viele verknüpfte Fragen (${a.questions.size})."
            if (a.questions.toSet().size != a.questions.size) errors += "${a.id}: verknüpft eine Frage doppelt."
            a.questions.filter { it !in questionIds }.take(3).forEach { errors += "${a.id}: verknüpft die unbekannte Frage '${it.take(80)}'." }
            val chars = a.title.length + a.teaser.length + a.tip.length + a.summary.sumOf { it.length } + a.sources.sumOf { it.length } +
                (a.sections + a.deeper).sumOf { sec -> sec.heading.length + sec.text.length + sec.points.sumOf { it.length } }
            if (chars > MAX_ARTICLE_CHARS) errors += "${a.id}: Artikel ist zu lang ($chars von höchstens $MAX_ARTICLE_CHARS Zeichen)."
            val control = (a.summary + a.tip + (a.sections + a.deeper).flatMap { listOf(it.heading, it.text) + it.points })
                .any { text -> text.any { it < ' ' && it != '\n' && it != '\t' } }
            if (control) errors += "${a.id}: enthält Steuerzeichen."
        }

        if (pack.exercises.size > MAX_EXERCISES) errors += "Zu viele Übungen (${pack.exercises.size})."
        for (e in pack.exercises) {
            val id = e.id.take(100)
            checkCommon(e.id, e.category, e.tags)
            checkLength(id, "title", e.title, MAX_TITLE, required = true)
            checkLength(id, "goal", e.goal, MAX_DESCRIPTION, required = true)
            checkLength(id, "distinction", e.distinction, MAX_DESCRIPTION)
            checkLength(id, "expectation", e.expectation, MAX_DESCRIPTION)
            checkLength(id, "basis", e.basis, MAX_TITLE)
            if (e.steps.size !in 1..MAX_STEPS) errors += "$id: braucht 1–$MAX_STEPS Schritte (${e.steps.size})."
            val stepIds = mutableSetOf<String>()
            for (s in e.steps) {
                if (!STEP_ID.matches(s.id)) {
                    errors += "$id: ungültige Schritt-ID '${s.id.take(40)}'."
                } else if (!stepIds.add(s.id)) {
                    errors += "$id: Schritt-ID '${s.id}' ist doppelt."
                }
                checkLength(id, "steps.title", s.title, MAX_TITLE, required = true)
                checkText(id, "steps.text", s.text)
                checkLength(id, "steps.criterion", s.criterion, MAX_TITLE)
            }
            for ((field, entries) in listOf("rules" to e.rules, "alternatives" to e.alternatives, "safety" to e.safety)) {
                if (entries.size > MAX_POINTS) errors += "$id: zu viele Einträge in '$field' (${entries.size})."
                entries.forEach { checkText(id, field, it) }
            }
            // Only the form: a link to an article the app does not have is hidden. ContentFilesTest checks the official packs.
            if (e.articles.size > MAX_LINKS) errors += "$id: zu viele verknüpfte Artikel (${e.articles.size})."
            if (e.articles.toSet().size != e.articles.size) errors += "$id: verknüpft einen Artikel doppelt."
            e.articles.filterNot { ITEM_ID.matches(it) }.take(3).forEach { errors += "$id: ungültige Artikel-ID '${it.take(80)}'." }
            if (e.sources.size > MAX_SOURCES) errors += "$id: zu viele Quellen (${e.sources.size})."
            e.sources.forEach { checkLength(id, "source", it, MAX_TITLE, required = true) }
            val texts = listOf(e.title, e.goal, e.distinction, e.expectation, e.basis) +
                e.steps.flatMap { listOf(it.id, it.title, it.text, it.criterion) } + e.rules + e.alternatives + e.safety + e.articles + e.sources + e.tags
            val chars = texts.sumOf { it.length }
            if (chars > MAX_EXERCISE_CHARS) errors += "$id: Übung ist zu lang ($chars von höchstens $MAX_EXERCISE_CHARS Zeichen)."
            if (texts.any { text -> text.any { it < ' ' && it != '\n' && it != '\t' } }) errors += "$id: enthält Steuerzeichen."
        }

        // Only the structure: which terms the search can use is up to the search (Thesaurus), which skips the rest.
        if (pack.synonyms.size > MAX_SYNONYM_GROUPS) errors += "Zu viele Synonymgruppen (${pack.synonyms.size})."
        pack.synonyms.forEachIndexed { i, group ->
            val owner = "Synonymgruppe ${i + 1}"
            if (group.terms.isEmpty()) errors += "$owner: 'terms' ist leer."
            val count = group.terms.size + group.to.size
            if (count !in 2..MAX_TERMS) errors += "$owner: braucht 2–$MAX_TERMS Begriffe in 'terms' und 'to' ($count)."
            for (term in group.terms + group.to) {
                checkLength(owner, "term", term, MAX_TERM, required = true)
                // The search shows terms as they are ("· auch gesucht: …"): a bidi control would turn the line around.
                if (hasHiddenCharacters(term)) errors += "$owner: Ein Begriff enthält Steuer- oder Formatzeichen."
            }
        }

        if (pack.sourceLinks.size > MAX_SOURCE_LINK_ENTRIES) errors += "Zu viele Einträge in 'sourceLinks' (${pack.sourceLinks.size})."
        val linked = mutableSetOf<String>()
        for (entry in pack.sourceLinks) {
            val owner = "Quelle '${visible(entry.source).take(60)}'"
            checkLength(owner, "source", entry.source, MAX_TITLE, required = true)
            // Source text and label stand right next to the link and its host, on screen and for TalkBack: like the
            // address (isSafeHttpsLink), neither may hold a bidi control or an invisible character.
            if (hasHiddenCharacters(entry.source)) errors += "$owner: Die Quelle enthält Steuer- oder Formatzeichen."
            if (!linked.add(entry.source)) errors += "$owner: steht mehr als einmal in 'sourceLinks'."
            if (entry.links.size !in 1..MAX_LINKS_PER_SOURCE) errors += "$owner: braucht 1–$MAX_LINKS_PER_SOURCE Links (${entry.links.size})."
            entry.links.forEachIndexed { i, link ->
                // The address itself stays out of the message: it may be anything.
                if (!isSafeHttpsLink(link.url)) errors += "$owner: Link ${i + 1} ist keine sichere https-Adresse."
                checkLength(owner, "label", link.label, MAX_LINK_LABEL)
                if (hasHiddenCharacters(link.label)) errors += "$owner: Das Label von Link ${i + 1} enthält Steuer- oder Formatzeichen."
                // The app shows a label before its host only if it is the plain name of a work, by the same rule
                // (isWorkName): any other label it leaves out, and the row of the link names the host alone.
                if (link.label.isNotBlank() && !isWorkName(plainLabel(link.label))) {
                    warnings += "$owner: Das Label von Link ${i + 1} ist kein schlichter Werkname (etwa „Wells 2001“), die App zeigt es nicht."
                }
            }
            if (entry.links.size > 1 && entry.links.any { it.label.isBlank() }) warnings += "$owner: Bei mehreren Links braucht jeder ein Label."
        }
        // The importer looks links up by the source text as it stores it: trimmed for questions, exact for the others.
        val usedSources = pack.questions.mapNotNull { it.source?.trim() }.toSet() + pack.articles.flatMap { it.sources } + pack.exercises.flatMap { it.sources }
        linked.filterNot { it in usedSources }.forEach { warnings += "Quelle '${visible(it).take(60)}': steht in 'sourceLinks', aber kein Element des Pakets nennt sie." }

        return Result(errors.distinct(), warnings.distinct())
    }

    /**
     * True if [text] holds a control character (line breaks and tabs included), a line or paragraph separator or a
     * format character: bidi controls such as U+202E, zero-width characters, the soft hyphen. Checked by code point,
     * so format characters outside the first plane count too.
     */
    private fun hasHiddenCharacters(text: String): Boolean = text.codePoints().anyMatch { isHidden(it) }

    private fun isHidden(codePoint: Int): Boolean = when (Character.getType(codePoint).toByte()) {
        Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true
        else -> false
    }

    /** [text] without the characters of [hasHiddenCharacters], for messages: they must not turn the message around. */
    private fun visible(text: String): String = buildString {
        text.codePoints().forEach { if (!isHidden(it)) appendCodePoint(it) }
    }
}
