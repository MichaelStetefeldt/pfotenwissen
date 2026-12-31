package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Search quality on the real articles of the repository. The queries in `search/queries.json` are what three kinds of
 * people would ask: typed in a hurry with typos ("typed"), spoken as a whole sentence ("spoken") and with technical
 * terms ("expert"). Each lists the articles a person would be glad to get ("acceptable") and the best one ("ideal").
 *
 * "lexical" queries share words with a fitting article (perhaps misspelled, inflected or as part of a compound), so a
 * word search can answer them; the others are only answered by meaning (synonyms, colloquial or English terms) and
 * are measured, but cannot fail the test.
 *
 * Measured: the ideal article in first place, and an acceptable article among the first three (what the screen
 * shows without scrolling).
 *
 * The index has the thesaurus of the packs, as in the app. Queries marked "thesaurus" were written by someone who does
 * not know its groups ("kläffen", "zieht an der Leine"): they show what the thesaurus brings and are reported on their
 * own, but they count for no group and not for the threshold, so the thesaurus cannot be fitted to the measure. For
 * comparison the report also shows every group without the thesaurus ([Thesaurus.EMPTY]); that is no gate.
 */
class SearchQualityTest {

    @Serializable
    private data class Query(
        val query: String,
        val kind: String,
        val lexical: Boolean,
        val ideal: String,
        val acceptable: List<String>,
        val note: String = "",
        /** A query about words of the thesaurus, written without knowing it: reported on its own, never counted. */
        val thesaurus: Boolean = false,
    )

    private class Outcome(val query: Query, val top: List<String>) {
        val first: Boolean get() = top.firstOrNull() == query.ideal
        val amongFirstThree: Boolean get() = top.take(3).any { it in query.acceptable }
    }

    private val contentDir: File? = (System.getProperty("pfotenwissen.contentDir")?.let(::File) ?: File("../content"))
        .takeIf { File(it, "index.json").exists() }

    private val queries: List<Query> by lazy {
        val text = checkNotNull(javaClass.getResource("/search/queries.json")) { "search/queries.json fehlt" }.readText()
        Json.decodeFromString(ListSerializer(Query.serializer()), text)
    }

    /**
     * The index the app builds for the topic: the articles of all packs with their synonym groups, those by pack and
     * place as the app reads them (ArticleRepository.observeSearchIndex).
     */
    private fun index(dir: File): ArticleSearchIndex = ArticleSearchIndex.build(articles(dir), thesaurus(dir))

    private fun packs(dir: File) = ContentJson.parseIndex(File(dir, "index.json").readText()).packs
        .map { ContentJson.parsePack(File(dir, it.file).readText()) }

    private fun thesaurus(dir: File): Thesaurus = Thesaurus.of(packs(dir).sortedBy { it.id }.flatMap { it.synonyms })

    /**
     * The articles in the order the app builds its index in (ArticleRepository.observeSearchIndex), which breaks ties:
     * chapters by their place in their pack, then by title; within a chapter by pack and place.
     */
    private fun articles(dir: File): List<SearchableArticle> {
        val packs = packs(dir)
        val chapters = packs.flatMap { pack -> pack.categories.mapIndexed { place, c -> Triple(c.id, place, c.title) } }
            .sortedWith(compareBy({ it.second }, { it.third }))
            .mapIndexed { i, c -> c.first to i }
            .toMap()
        return packs.sortedBy { it.id }.flatMap { it.articles }
            .sortedBy { chapters[it.category] ?: Int.MAX_VALUE }
            .map { SearchableArticle(it.id, it.title.trim(), it.teaser.trim(), it.body()) }
    }

    @Test
    fun `realistic queries find fitting articles among the first three`() {
        val dir = contentDir ?: return
        val articles = articles(dir)
        val known = articles.map { it.id }.toSet()
        for (q in queries) {
            val unknown = (q.acceptable + q.ideal).filter { it !in known }
            assertTrue(unknown.isEmpty(), "„${q.query}“ erwartet unbekannte Artikel $unknown")
            assertTrue(q.ideal in q.acceptable, "„${q.query}“: ${q.ideal} fehlt in acceptable")
        }
        val thesaurus = thesaurus(dir)
        val outcomes = outcomes(ArticleSearchIndex.build(articles, thesaurus))
        // Only for comparison, never a gate: what the same queries find without the thesaurus.
        val plain = outcomes(ArticleSearchIndex.build(articles, Thesaurus.EMPTY))

        val titles = articles.associate { it.id to it.title }
        val groups = packs(dir).sumOf { it.synonyms.size }
        println(if (groups == 0) "Thesaurus: keine Gruppen" else "Thesaurus: $groups Gruppen" + if (thesaurus.isEmpty) ", keine nutzbar" else "")
        println(report(outcomes, plain, titles))

        val lexical = outcomes.filter { it.query.lexical && !it.query.thesaurus }
        val share = lexical.count { it.amongFirstThree }.toDouble() / lexical.size
        assertTrue(
            share >= THRESHOLD,
            "Nur %.3f der wortnahen Anfragen haben einen passenden Artikel unter den ersten drei (Schwelle %.2f)".format(Locale.ROOT, share, THRESHOLD),
        )
    }

    /**
     * Questions that once went wrong: "wohl" next to "fühlen" is the point of the question, and words written apart that
     * the articles also have as one word are still searched for on their own.
     *
     * Two words written apart are searched for both ways: an article that has the word they make together ("Leinenziehen",
     * "Hundespiel") counts by that word, at its full strength; every other article counts by the two words on their own,
     * exactly as if the two had been typed without making a word. With the v3 packs more articles have such words, and
     * where they stand in a strong field they come forward: „Leinenziehen“ stands in six articles, in „Das wächst sich
     * aus“ even in the summary (place 2 for „Leinen ziehen“; for „Leine ziehen“ the word is only one of the thesaurus, at
     * half strength, place 8), and „Die Auszeit“ has „Hundespiel“ in its text (place 2 for „Hunde Spiel“). So the checks
     * compare the articles without the word, not the first five as a whole, as they did when only two articles said
     * „Leinenziehen“. They also limit how far such articles may come forward: for „Leinen ziehen“ two of the first three
     * are about the leash, for „Hunde Spiel“ one of the first three has no „Hundespiel“. The cause is in the search: the
     * word made of two counts as both of them, however little it says about the article.
     */
    @Test
    fun `wohl next to fühlen and words written apart find the articles about them`() {
        val dir = contentDir ?: return
        val index = index(dir)
        fun hits(query: String) = index.search(query).hits.map { it.articleId }
        // The articles found for [query] that do not have [together], the word its two words make.
        fun apart(query: String, together: String): List<String> {
            val having = hits(together).toSet()
            return hits(query).filter { it !in having }
        }

        // „Körpersprache lesen“: „… ob sich dein Hund wohlfühlt“.
        val wellBeing = hits("Fühlt sich mein Hund wohl?").take(3)
        assertTrue("hund-koerpersprache-ar-001" in wellBeing, wellBeing.toString())
        // „Leinen ziehen“ finds the articles about the leash all the same: the article about pulling first, and the
        // articles without „Leinenziehen“ in the order of „Leine ziehen“.
        assertEquals("hund-leine-ar-001", hits("Leinen ziehen").first())
        assertEquals(apart("Leine ziehen", "Leinenziehen").take(5), apart("Leinen ziehen", "Leinenziehen").take(5))
        // An article that only mentions „Leinenziehen“ may come forward, but it does not push the articles about the leash
        // out: two of the first three are about it (today „Warum Hunde an der Leine ziehen“ and „Lange Leinen“).
        val leashFirst = hits("Leinen ziehen").take(3)
        assertTrue(leashFirst.count { it in LEASH || it.startsWith("hund-leine-ar-") } >= 2, leashFirst.toString())
        // „Hundespiel lesen“ first. „Spiel“ on its own still counts: among the first three there is an article without
        // „Hundespiel“ (place 3, „Spiel als Belohnung“, new in v3), and „Spielen will gelernt sein“ is among the first
        // three of those. Both have the word in their title and score the same for it; „Hunde“, which every article has,
        // puts „Spiel als Belohnung“ 0.02 in front (place 4 for „Spielen will gelernt sein“).
        val play = hits("Hunde Spiel").take(3)
        assertEquals("hund-koerpersprache-ar-006", play.first())
        val playApart = apart("Hunde Spiel", "Hundespiel")
        assertTrue(play.any { it in playApart }, play.toString())
        assertTrue("hund-welpen-ar-003" in playApart.take(3), playApart.take(3).toString())
    }

    /**
     * „Woran“ is a filler word like „daran“: 13 articles say it („… und woran du ihn erkennst“), but the question is
     * about what comes after it. Measured with the v3 packs: „Körpersprache lesen“ on place 1 for the first question. For
     * the second „Schmerz erkennen“ (new in v3) on place 1: it is the article about this question, how pain shows in
     * posture, movement, behaviour and face („woran du ihn erkennst“). „Rückschritte, Schmerz und Beißvorfälle“, which
     * says when to think of pain first and get help, is on place 3. The price, „Woran merke ich, dass mein Hund gestresst
     * ist?“, is measured in search/queries.json.
     */
    @Test
    fun `woran erkenne ich finds the article about what comes after it`() {
        val dir = contentDir ?: return
        val index = index(dir)
        fun firstThree(query: String) = index.search(query).hits.take(3).map { it.articleId }

        val wellBeing = firstThree("Woran erkenne ich, dass mein Hund sich wohlfühlt?")
        assertTrue("hund-koerpersprache-ar-001" in wellBeing, wellBeing.toString())
        val pain = firstThree("Woran erkenne ich, dass mein Hund Schmerzen hat?")
        assertEquals("hund-koerpersprache-ar-007", pain.first(), pain.toString())
        assertTrue("hund-problemverhalten-ar-006" in pain, pain.toString())
    }

    /**
     * In an emergency nobody reads a list: the article that says what to do now comes first, whichever words come to mind.
     * Some of them only the thesaurus knows („Luftnot“, „röchelt“, „Hundekampf“, „Schokolade“, „Birkenzucker“, „Tabletten“).
     */
    @Test
    fun `in an emergency the article that helps comes first`() {
        val dir = contentDir ?: return
        val index = index(dir)
        val emergencies = mapOf(
            "hund-alltag-ar-009" to listOf(
                "Atemnot", "Luftnot", "hund röchelt", "mein hund bekommt keine luft", "mein hund kriegt keine luft mehr", "hund ringt nach luft",
                "hund erstickt was tun", "hund hat etwas im hals stecken", "ball steckt im hals", "hund hat faden verschluckt",
            ),
            "hund-alltag-ar-010" to listOf("von hund gebissen", "hund hat kind gebissen", "bisswunde blutet stark", "starke blutung"),
            "hund-koerpersprache-ar-006" to listOf("hunde kämpfen", "hundekampf trennen", "mein hund kämpft mit einem anderen hund"),
            "hund-leine-ar-007" to listOf(
                "hund hat schokolade gefressen", "hund hat birkenzucker gefressen", "hund hat knoblauch gefressen", "hund hat schneckenkorn gefressen",
                "hund hat rattengift gefressen", "hund hat giftköder gefressen", "hund hat tabletten gefressen", "hund hat schmerztabletten gefressen",
            ),
            // Not an emergency: „Kampf“ inside another word must not lead there, nor a dog that „kämpft“ against a thing.
            "hund-mythen-ar-001" to listOf("machtkampf", "rangkampf"),
            "hund-leine-ar-003" to listOf("hund kämpft gegen das geschirr"),
            "hund-alltag-ar-004" to listOf("hund kämpft gegen den maulkorb"),
            "hund-alltag-ar-003" to listOf("hund kämpft beim krallenschneiden"),
        )
        for ((article, queries) in emergencies) for (query in queries) {
            val first = index.search(query).hits.take(3).map { it.articleId }
            assertEquals(article, first.firstOrNull(), "„$query“: $first")
        }
    }

    /**
     * A spoken question of 274 characters whose actual problem comes last, after 20 other words. Measured with the v3
     * packs and their thesaurus: „Leinenreaktivität“ on place 2, „Warum Hunde an der Leine ziehen“ 4, „Lockere Leine üben“
     * 39, „Begegnungen an der Leine“ 40 (without the thesaurus 9, 4, 35 and 46). With the v2 packs the first of them stood
     * on place 10, and on place 18 when the question was searched only up to its 20th word. The background (age, children
     * and cats, the park) fits more articles than the problem does: a limit of searching for words, not a matter of
     * weights.
     */
    @Test
    fun `the end of a long spoken question brings the articles about the leash forward`() {
        val dir = contentDir ?: return
        val index = index(dir)
        val question = "Hallo, wir haben seit drei Monaten einen Labrador Mischling aus dem Tierschutz, er ist zwei Jahre alt, " +
            "sehr lieb zu Kindern und Katzen, frisst gut und schläft viel, nur beim Gassi gehen am Abend im Park, " +
            "wenn ein anderer Rüde kommt, dann bellt er laut und zieht an der Leine"
        val top = index.search(question).hits.take(LONG_QUESTION_PLACES).map { it.articleId }
        assertTrue(top.any { it in LEASH }, top.toString())
    }

    /** The first hits of every query in [index], in the order of [queries]. */
    private fun outcomes(index: ArticleSearchIndex): List<Outcome> =
        queries.map { q -> Outcome(q, index.search(q.query).hits.take(TOP).map { it.articleId }) }

    /** A query with what it finds with the thesaurus of the packs and, for comparison, without it. */
    private class Measured(val withThesaurus: Outcome, val plain: Outcome) {
        val query: Query get() = withThesaurus.query
    }

    /**
     * The measure per group, with the thesaurus and without it ([plain], in the same order as [outcomes]), and the queries
     * without a fitting article among the first three.
     */
    private fun report(outcomes: List<Outcome>, plain: List<Outcome>, titles: Map<String, String>): String = buildString {
        val measured = outcomes.zip(plain, ::Measured)
        fun share(group: List<Outcome>, hit: (Outcome) -> Boolean) = group.count(hit).toDouble() / group.size
        fun line(name: String, group: List<Measured>) {
            if (group.isEmpty()) return
            val found = group.map { it.withThesaurus }
            val foundPlain = group.map { it.plain }
            val values = listOf(share(found) { it.first }, share(found) { it.amongFirstThree }, share(foundPlain) { it.first }, share(foundPlain) { it.amongFirstThree })
            appendLine("%-22s %3d   %5.3f   %5.3f   %5.3f   %5.3f".format(Locale.ROOT, name, group.size, *values.toTypedArray()))
        }
        // Queries about the thesaurus count for no group; they get their own lines.
        val counted = measured.filter { !it.query.thesaurus }
        val aboutThesaurus = measured.filter { it.query.thesaurus }
        appendLine("Suchqualität: ${counted.size} Anfragen" + if (aboutThesaurus.isEmpty()) "" else ", dazu ${aboutThesaurus.size} zum Thesaurus")
        appendLine("%-29s%-13s   %s".format(Locale.ROOT, "", "mit Thesaurus", "ohne (nur zum Vergleich)"))
        appendLine("%-22s %3s   %5s   %5s   %5s   %5s".format(Locale.ROOT, "Gruppe", "n", "Platz1", "Top3", "Platz1", "Top3"))
        line("gesamt", counted)
        for (kind in KINDS) line(kind, counted.filter { it.query.kind == kind })
        line("lexical", counted.filter { it.query.lexical })
        line("nicht lexical", counted.filter { !it.query.lexical })
        for (kind in KINDS) {
            line("$kind lexical", counted.filter { it.query.kind == kind && it.query.lexical })
            line("$kind nicht lexical", counted.filter { it.query.kind == kind && !it.query.lexical })
        }
        line("Thesaurus", aboutThesaurus)
        for (kind in KINDS) line("Thesaurus $kind", aboutThesaurus.filter { it.query.kind == kind })
        appendLine()
        val gate = counted.filter { it.query.lexical }
        appendLine(
            "Schwelle: %d von %d wortnahen Anfragen mit passendem Artikel unter den ersten drei (%.3f), verlangt %.2f; ohne Thesaurus %d"
                .format(Locale.ROOT, gate.count { it.withThesaurus.amongFirstThree }, gate.size, share(gate.map { it.withThesaurus }) { it.amongFirstThree }, THRESHOLD, gate.count { it.plain.amongFirstThree }),
        )
        val better = counted.count { it.withThesaurus.amongFirstThree && !it.plain.amongFirstThree }
        val worse = counted.count { !it.withThesaurus.amongFirstThree && it.plain.amongFirstThree }
        appendLine("Mit Thesaurus statt ohne, gewertete Anfragen unter den ersten drei: $better gewonnen, $worse verloren")
        appendLine()
        appendLine("Ohne passenden Artikel unter den ersten drei:")
        for (m in measured.filter { !it.withThesaurus.amongFirstThree }) {
            val o = m.withThesaurus
            val tag = (if (o.query.lexical) "lexical" else "nicht lexical") + if (o.query.thesaurus) ", Thesaurus" else ""
            val plainHit = if (m.plain.amongFirstThree) ", ohne Thesaurus unter den ersten drei" else ""
            appendLine("- „${o.query.query}“ (${o.query.kind}, $tag), erwartet ${o.query.ideal}$plainHit")
            o.top.take(3).forEachIndexed { i, id -> appendLine("    ${i + 1}. $id ${titles[id]}") }
            if (o.top.isEmpty()) appendLine("    (keine Treffer)")
        }
    }

    private companion object {
        val KINDS = listOf("typed", "spoken", "expert")
        const val TOP = 3

        /**
         * Share of lexical queries that must have an acceptable article among the first three, not counting those about the
         * thesaurus. Measured with the v3 packs and their thesaurus: 151 of 165 (0.915; without the thesaurus 149). The
         * rule: (measured − 2) / n, rounded down to 0.01, never below 0.85. (151 − 2) / 165 = 0.903, so 0.90, which still
         * passes with 149 of 165, a buffer of two queries. „Woran merke ich, dass mein Hund gestresst ist?“ misses, a
         * known gap (see the filler words of [SearchText]). Raise it when the search gets better, never below 0.85.
         */
        const val THRESHOLD = 0.90

        /** The articles about pulling and barking at the leash. */
        val LEASH = setOf("hund-leine-ar-001", "hund-leine-ar-002", "hund-leine-ar-006", "hund-problemverhalten-ar-004")

        /** The first of [LEASH] stands on place 2 for the long question (4 without the thesaurus); two places spare. */
        const val LONG_QUESTION_PLACES = 4
    }
}
