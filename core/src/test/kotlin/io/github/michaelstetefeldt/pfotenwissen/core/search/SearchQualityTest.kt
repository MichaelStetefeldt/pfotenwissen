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
 * own, but they count for no group and not for the threshold, so the thesaurus cannot be fitted to the measure.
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
        val index = ArticleSearchIndex.build(articles, thesaurus)
        val outcomes = queries.map { q -> Outcome(q, index.search(q.query).hits.take(TOP).map { it.articleId }) }

        val titles = articles.associate { it.id to it.title }
        val groups = packs(dir).sumOf { it.synonyms.size }
        println(if (groups == 0) "Thesaurus: keine Gruppen" else "Thesaurus: $groups Gruppen" + if (thesaurus.isEmpty) ", keine nutzbar" else "")
        println(report(outcomes, titles))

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
     */
    @Test
    fun `wohl next to fühlen and words written apart find the articles about them`() {
        val dir = contentDir ?: return
        val index = index(dir)
        fun hits(query: String) = index.search(query).hits.map { it.articleId }

        // „Körpersprache lesen“: „… ob sich dein Hund wohlfühlt“.
        val wellBeing = hits("Fühlt sich mein Hund wohl?").take(3)
        assertTrue("hund-koerpersprache-ar-001" in wellBeing, wellBeing.toString())
        // Only two articles say „Leinenziehen“; „Leinen ziehen“ finds the articles about the leash all the same.
        assertEquals(hits("Leine ziehen").take(5).toSet(), hits("Leinen ziehen").take(5).toSet())
        // „Hundespiel lesen“ first, and „Spielen will gelernt sein“ still among the first three.
        val play = hits("Hunde Spiel").take(3)
        assertEquals("hund-koerpersprache-ar-006", play.first())
        assertTrue("hund-welpen-ar-003" in play, play.toString())
    }

    /**
     * „Woran“ is a filler word like „daran“: six articles say it („… und woran du ihn erkennst“), but the question is
     * about what comes after it. Measured: „Körpersprache lesen“ on place 1, the article about pain on place 2. The price,
     * „Woran merke ich, dass mein Hund gestresst ist?“, is measured in search/queries.json.
     */
    @Test
    fun `woran erkenne ich finds the article about what comes after it`() {
        val dir = contentDir ?: return
        val index = index(dir)
        fun firstThree(query: String) = index.search(query).hits.take(3).map { it.articleId }

        val wellBeing = firstThree("Woran erkenne ich, dass mein Hund sich wohlfühlt?")
        assertTrue("hund-koerpersprache-ar-001" in wellBeing, wellBeing.toString())
        val pain = firstThree("Woran erkenne ich, dass mein Hund Schmerzen hat?")
        assertTrue("hund-problemverhalten-ar-006" in pain, pain.toString())
    }

    /**
     * A spoken question of 274 characters whose actual problem comes last, after 20 other words. Measured: „Warum Hunde
     * an der Leine ziehen“ on place 10, „Lockere Leine üben“ 13, „Leinenreaktivität“ 20, „Begegnungen an der Leine“ 22;
     * searched only up to its 20th word, the first of them stood on place 18. The background (age, children and cats, the
     * park) fits more articles than the problem does: a limit of searching for words, not a matter of weights.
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

    private fun report(outcomes: List<Outcome>, titles: Map<String, String>): String = buildString {
        fun line(name: String, group: List<Outcome>) {
            if (group.isEmpty()) return
            val first = group.count { it.first }.toDouble() / group.size
            val three = group.count { it.amongFirstThree }.toDouble() / group.size
            appendLine("%-22s %3d   %5.3f   %5.3f".format(Locale.ROOT, name, group.size, first, three))
        }
        // Queries about the thesaurus count for no group; they get their own lines.
        val counted = outcomes.filter { !it.query.thesaurus }
        val aboutThesaurus = outcomes.filter { it.query.thesaurus }
        appendLine("Suchqualität: ${counted.size} Anfragen" + if (aboutThesaurus.isEmpty()) "" else ", dazu ${aboutThesaurus.size} zum Thesaurus")
        appendLine("%-22s %3s   %5s   %5s".format(Locale.ROOT, "Gruppe", "n", "Platz1", "Top3"))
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
        appendLine("Ohne passenden Artikel unter den ersten drei:")
        for (o in outcomes.filter { !it.amongFirstThree }) {
            val tag = (if (o.query.lexical) "lexical" else "nicht lexical") + if (o.query.thesaurus) ", Thesaurus" else ""
            appendLine("- „${o.query.query}“ (${o.query.kind}, $tag), erwartet ${o.query.ideal}")
            o.top.take(3).forEachIndexed { i, id -> appendLine("    ${i + 1}. $id ${titles[id]}") }
            if (o.top.isEmpty()) appendLine("    (keine Treffer)")
        }
    }

    private companion object {
        val KINDS = listOf("typed", "spoken", "expert")
        const val TOP = 3

        /**
         * Share of lexical queries that must have an acceptable article among the first three: reached 55 of 60 (0.917).
         * „Woran merke ich, dass mein Hund gestresst ist?“ misses, a known gap (see the filler words of [SearchText]).
         * 0.88 still passes with 53 of 60, a buffer of two queries. Raise it when the search gets better, never below 0.85.
         */
        const val THRESHOLD = 0.88

        /** The articles about pulling and barking at the leash. */
        val LEASH = setOf("hund-leine-ar-001", "hund-leine-ar-002", "hund-leine-ar-006", "hund-problemverhalten-ar-004")

        /** The first of [LEASH] stands on place 10 for the long question; two places spare. */
        const val LONG_QUESTION_PLACES = 12
    }
}
