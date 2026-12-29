package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The search with a thesaurus: what a query word finds through other words, and how much that counts.
 *
 * Searched through [ArticleSearchIndex.find]: [ArticleSearchIndex.search] would go on without a thesaurus that breaks
 * it, and a test that expects what the search finds without one (dead entries, words of no group) would pass all the
 * same. That second try has its own test (ThesaurusContractTest).
 */
class ThesaurusSearchTest {

    private fun article(
        id: String,
        title: String,
        teaser: String = "",
        text: String = "",
        deeper: String = "",
    ) = SearchableArticle(
        id, title, teaser,
        ArticleBody(
            sections = listOf(ArticleSection("Worum es geht", text)),
            deeper = if (deeper.isEmpty()) emptyList() else listOf(ArticleSection("Studien", deeper)),
        ),
    )

    private fun thesaurus(vararg groups: List<String>) = Thesaurus.of(groups.map { SynonymGroup(it) })

    private val tail = thesaurus(listOf("Rute", "Schwanz"))

    private fun ids(query: String, search: ArticleSearchIndex) = search.find(query).hits.map { it.articleId }

    private fun hit(query: String, id: String, search: ArticleSearchIndex) = search.find(query).hits.single { it.articleId == id }

    private fun MatchRange.of(text: String) = text.substring(start, end)

    /** A small library in display order. Like the real articles, every one of them mentions the dog. */
    private val library = listOf(
        article(
            "leine-ziehen", "Warum Hunde an der Leine ziehen",
            teaser = "Ziehen lohnt sich für deinen Hund, weil er so schneller ankommt.",
            text = "Strafft sich die Leine und es geht trotzdem weiter, lernt dein Hund: Ziehen bringt mich ans Ziel.",
        ),
        article(
            "lange-leinen", "Schleppleine und Rollleine",
            teaser = "Lange Leinen geben deinem Hund Freiheit.",
            text = "Die Schleppleine sichert deinen Hund beim Rückruf ab. In kleinen Schritten übst du allein.",
        ),
        article(
            "beisshemmung", "Spielen will gelernt sein: Beißhemmung und Welpengruppe",
            teaser = "Warum Welpen zwicken und wie dein Hund lernt, sanft zu sein.",
            text = "Beißen im Spiel ist bei Welpen normal. Unterbrich das Spiel kurz, wenn Zähne auf Haut landen.",
        ),
        article(
            "silvester", "Geräuschangst und Silvester: früh vorbereiten",
            teaser = "So kommt dein Hund besser durch laute Nächte.",
            text = "Bei Gewitter oder Feuerwerk zeigt dein Hund oft, wie groß seine Angst vor lauten Geräuschen ist.",
        ),
        article("angst", "Angst abbauen in kleinen Schritten", teaser = "Mit Abstand und gutem Futter baust du die Angst deines Hundes ab."),
        article(
            "maulkorb", "Maulkorb und Auto",
            teaser = "Wie dein Hund den Maulkorb mit Gutem verbindet.",
            text = "Im Auto braucht dein Hund keinen Maulkorb, aber eine sichere Box.",
        ),
    )

    @Test
    fun `a synonym finds an article that only has the other word, and that word is bold`() {
        val articles = listOf(
            article("tail", "Was die Rute verrät", text = "Eine hoch getragene Rute heißt nicht immer Freude."),
            article("ears", "Ohren und Blick", text = "Angelegte Ohren zeigen oft Unsicherheit."),
        )
        assertTrue(ArticleSearchIndex.build(articles).find("Schwanz").hits.isEmpty())

        val result = ArticleSearchIndex.build(articles, tail).find("Schwanz")
        assertEquals(listOf("schwanz"), result.words, "the query words stay what the query says")
        assertEquals(listOf("Rute"), result.alsoSearched)
        val hit = result.hits.single()
        assertEquals("tail", hit.articleId)
        assertEquals(1, hit.matchedWords)
        assertEquals(listOf("Rute"), hit.titleMatches.map { it.of("Was die Rute verrät") })
        assertEquals("Eine hoch getragene Rute heißt nicht immer Freude.", hit.snippet)
        assertEquals(listOf("Rute"), hit.snippetMatches.map { it.of(hit.snippet) })
    }

    @Test
    fun `in the same field the word itself comes first, a synonym in the title beats the word itself in Mehr Tiefe`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("synonym-text", "Erstens", text = "Hier steht Rute im Text."),
                article("word-text", "Zweitens", text = "Hier steht Schwanz im Text."),
                article("word-deeper", "Drittens", deeper = "Hier steht Schwanz in der Tiefe."),
                article("synonym-title", "Die Rute"),
                article("other", "Sonst nichts", text = "Kein Treffer hier."),
            ),
            tail,
        )
        // Half the strength: in the title 0.5 × 10, the word itself in the text 2.5, the synonym there 1.25, in „Mehr Tiefe“ 1.
        assertEquals(listOf("synonym-title", "word-text", "synonym-text", "word-deeper"), ids("Schwanz", search))
        assertEquals(listOf(1, 1, 1, 1), search.find("Schwanz").hits.map { it.matchedWords }, "one query word, wherever it was found")
    }

    @Test
    fun `Rute Schwanz counts as one word, and the thesaurus comes before a spelling error`() {
        val articles = listOf(
            article("tail", "Die Rute lesen", text = "Eine hoch getragene Rute heißt nicht immer Freude."),
            article("mood", "Stimmung", text = "Die Stimmung schwankt im Lauf des Tages."),
            article("ears", "Ohren", text = "Angelegte Ohren zeigen Unsicherheit."),
        )
        // Without the thesaurus "Schwanz" is taken for a misspelled "schwankt".
        assertEquals(listOf("mood"), ids("Schwanz", ArticleSearchIndex.build(articles)))
        val search = ArticleSearchIndex.build(articles, tail)
        assertEquals(listOf("tail"), ids("Schwanz", search))

        val both = search.find("Rute Schwanz")
        assertEquals(listOf("rute", "schwanz"), both.words)
        assertEquals(1, both.hits.single().matchedWords, "the synonym of another query word is not searched for twice")
        assertEquals(emptyList(), both.alsoSearched, "„Rute“ is a query word")
        // In a group of three, a word both query words find still counts once.
        val three = ArticleSearchIndex.build(
            listOf(article("wag", "Wedeln", text = "Wedeln heißt nicht immer Freude."), article("ears", "Ohren")),
            thesaurus(listOf("Rute", "Schwanz", "Wedeln")),
        )
        assertEquals(1, hit("Schwanz Rute", "wag", three).matchedWords)
        assertEquals(listOf("Wedeln"), three.find("Schwanz Rute").alsoSearched)
    }

    @Test
    fun `dead entries change nothing, and queries without words of the thesaurus find what they found`() {
        val dead = Thesaurus.of(
            listOf(
                SynonymGroup(listOf("Zebra", "Giraffe")),
                SynonymGroup(listOf("Leine", "Okapi")),
                SynonymGroup(listOf("trabt an der Leine", "Okapi")),
                SynonymGroup(listOf("Gewiter", "Gnu")),
                // Filler words are no terms: nothing is searched for in their place.
                SynonymGroup(listOf("immer", "ständig", "Leine")),
            ),
        )
        val plain = ArticleSearchIndex.build(library)
        val queries = listOf(
            "Leine", "Leine ziehen", "Leinen ziehen", "Maul Korb", "Mein Hund zieht an der Leine, was kann ich tun?", "Gewiter",
            "Silvesterangst", "Zebra", "Leinenfürigkeit", "Hund", "Rückruftraining", "Hund Zebra", "", "zieht ständig an der Leine",
        )
        for (thesaurus in listOf(dead, tail)) {
            val search = ArticleSearchIndex.build(library, thesaurus)
            for (query in queries) assertEquals(plain.find(query), search.find(query), query)
        }
    }

    @Test
    fun `alsoSearched has the words of the thesaurus as the pack writes them, each once, none of the query`() {
        val search = ArticleSearchIndex.build(
            listOf(article("tail", "Die Rute", text = "Wedeln heißt nicht immer Freude."), article("ears", "Ohren")),
            thesaurus(listOf("Schwanz", "Rute"), listOf("schwanz", "RUTE", "Wedeln"), listOf("Schwanz", "Okapi")),
        )
        assertEquals(listOf("Rute", "Wedeln"), search.find("Schwanz").alsoSearched, "not „Okapi“, which finds nothing")
        assertEquals(listOf("Wedeln"), search.find("Rute").alsoSearched)
        assertEquals(listOf("Rute", "Wedeln"), search.find("Schwanz Schwänze Ohren").alsoSearched)
        assertEquals(emptyList(), search.find("Ohren").alsoSearched)
        assertEquals(emptyList(), search.find("").alsoSearched)
        assertEquals(emptyList(), ArticleSearchIndex.build(library).find("Leine ziehen").alsoSearched)
    }

    @Test
    fun `a word of the thesaurus that is only letters inside other words is not searched for`() {
        // "Hase" stands only inside "Lernphase", "Tisch" only inside "praktisch": neither is a word of the articles.
        val articles = listOf(
            article("tail", "Die Rute lesen", text = "Eine hoch getragene Rute heißt nicht immer Freude."),
            article("young", "Junge Hunde", text = "In der Lernphase übt er jeden Tag. Das ist praktisch."),
            article("hunt", "Jagd", text = "Wild weckt den Jagdtrieb."),
        )
        val plain = ArticleSearchIndex.build(articles)
        val search = ArticleSearchIndex.build(
            articles,
            thesaurus(listOf("Kaninchen", "Hase"), listOf("Rute", "Tisch"), listOf("Meister Lampe", "Hase")),
        )
        // Not for a query word, not for a two-word term, and "Kaninchen" is no known part of "Kaninchenjagd" either.
        for (query in listOf("Kaninchen", "Rute", "Kaninchen Rute", "Meister Lampe", "Kaninchenjagd")) {
            assertEquals(plain.find(query), search.find(query), query)
        }
        assertTrue(search.find("Kaninchen").hits.isEmpty(), "no „hase“ in bold inside „Lernphase“")
        assertEquals(emptyList(), search.find("Rute").alsoSearched, "„Tisch“ adds nothing to „Rute“")
        // The other way round the group works: "Rute" is a word of the articles.
        assertEquals(listOf("tail"), ids("Tisch", search))
        assertEquals(listOf("Rute"), search.find("Tisch").alsoSearched)
        // What the check of the packs relies on (ThesaurusFilesTest).
        assertFalse(plain.finds("Hase"))
        assertFalse(plain.finds("Tisch"))
        assertTrue(plain.finds("Rute"))
        assertTrue(plain.finds("Lernphase"))
    }

    @Test
    fun `a group with to only leads there`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("game", "Wild und Jagdverhalten", text = "Wild weckt bei vielen Hunden den Jagdtrieb."),
                article("deer", "Ein Reh am Waldrand", text = "Das Reh bleibt stehen."),
                article("calm", "Ruhe", text = "Pause tut gut."),
            ),
            Thesaurus.of(listOf(SynonymGroup(listOf("Reh", "Hase"), to = listOf("Wild")))),
        )
        assertEquals(listOf("deer", "game"), ids("Reh", search), "the word itself first")
        assertEquals(listOf("game"), ids("Hase", search), "to „Wild“, not to „Reh“")
        assertEquals(listOf("game"), ids("Wild", search), "and not back")
    }

    @Test
    fun `a synonym in nearly every article is not mixed in - the first three for Leine ziehen stay`() {
        // A pack of the same topic, or a mistake, makes "Leine" and "Hund" one; "Hund" is in every article.
        val plain = ArticleSearchIndex.build(library)
        val foreign = ArticleSearchIndex.build(library, thesaurus(listOf("Leine", "Hund")))
        for (query in listOf("Leine ziehen", "Leine", "Mein Hund zieht an der Leine, was kann ich tun?", "Schleppleine Rückruf")) {
            val before = plain.find(query).hits.take(3)
            val after = foreign.find(query).hits.take(3)
            assertEquals(before.map { it.articleId }, after.map { it.articleId }, query)
            assertEquals(before.map { it.matchedWords }, after.map { it.matchedWords }, query)
            assertEquals(emptyList(), foreign.find(query).alsoSearched, query)
        }
    }

    @Test
    fun `a query word with its synonyms counts at least as much as it would alone`() {
        // "Leine" is in three of five articles, "Strick" in the other two: together they are in all five, which alone
        // would make the word count for nothing.
        val articles = listOf(
            article("both", "Spaziergang", text = "Dein Hund zieht an der Leine."),
            article("leash", "Die Leine", text = "Eine lange Leine."),
            article("leash2", "Leinen", text = "Die Leine im Alltag."),
            article("rope", "Ein Strick", text = "Draußen unterwegs."),
            article("rope2", "Runde drehen", text = "Ein Strick tut es auch."),
        )
        val search = ArticleSearchIndex.build(articles, thesaurus(listOf("Leine", "Strick")))
        val plain = ArticleSearchIndex.build(articles)
        assertEquals("both", ids("Leine ziehen", plain).first())
        assertEquals("both", ids("Leine ziehen", search).first())
        assertEquals(2, hit("Leine ziehen", "both", search).matchedWords)
        assertEquals(1, hit("Leine ziehen", "rope", search).matchedWords, "the synonym counts where it is found")
        assertEquals(listOf("Strick"), search.find("Leine ziehen").alsoSearched)
    }

    @Test
    fun `two query words of a two-word term find its words, in either order, with filler words between them`() {
        val articles = listOf(
            article("loose", "Leinenführigkeit", teaser = "Locker gehen lernt er in kleinen Schritten."),
            article("pull", "Ziehen lohnt sich", text = "Er zieht, weil er so schneller ankommt."),
            article("rest", "Ruhe", text = "Pause tut gut."),
        )
        val plain = ArticleSearchIndex.build(articles)
        val search = ArticleSearchIndex.build(articles, thesaurus(listOf("zieht an der Leine", "Leinenführigkeit")))
        // Without the thesaurus "Leine" finds the start of "Leinenführigkeit", one word of two.
        assertEquals(1, hit("zieht an der Leine", "loose", plain).matchedWords)
        for (query in listOf("zieht an der Leine", "Leine zieht er", "Er zieht immer an der Leine")) {
            val result = search.find(query)
            assertEquals("loose", result.hits.first().articleId, query)
            assertEquals(2, result.hits.first().matchedWords, "the term stands for both words: $query")
            assertEquals(listOf("Leinenführigkeit"), result.alsoSearched, query)
            assertEquals(setOf("zieht", "leine"), result.words.toSet(), query)
        }
        // Another word between them: no pair, the term is no separable verb.
        assertEquals(1, hit("zieht wild an der Leine", "loose", search).matchedWords)
        assertEquals(emptyList(), search.find("zieht wild an der Leine").alsoSearched)
    }

    @Test
    fun `a separable verb of a two-word term may have one word between its parts, not two`() {
        val articles = listOf(
            article("swap", "Tauschen statt Wegnehmen", text = "Ein Tausch gegen etwas Besseres."),
            article("ball", "Ballspiele", text = "Den Ball wirft er gern."),
            article("rest", "Ruhe", text = "Pause tut gut."),
        )
        val search = ArticleSearchIndex.build(articles, thesaurus(listOf("lässt los", "tauschen")))
        assertFalse("swap" in ids("Mein Hund lässt den Ball nicht los", ArticleSearchIndex.build(articles)))
        for (query in listOf("Mein Hund lässt den Ball nicht los", "lässt nicht los", "los lassen")) {
            val result = search.find(query)
            assertEquals("swap", result.hits.first().articleId, query)
            assertEquals(2, result.hits.first().matchedWords, query)
            assertEquals(listOf("tauschen"), result.alsoSearched, query)
        }
        // Two words between them are too many.
        val far = search.find("Er lässt den Ball und die Socke nicht los")
        assertFalse("swap" in far.hits.map { it.articleId }, far.hits.toString())
        assertEquals(emptyList(), far.alsoSearched)
    }

    @Test
    fun `a two-word term counts for other forms of its words too - frisst Kot is Kot fressen`() {
        val articles = listOf(
            article("copro", "Koprophagie verstehen", text = "Manche Hunde nehmen Ausscheidungen auf."),
            article("hair", "Piloerektion", text = "Wenn sich das Fell im Nacken sträubt."),
            article("ears", "Ohren", text = "Er kann die Ohren aufstellen."),
            article("rest", "Ruhe", text = "Pause tut gut."),
        )
        val search = ArticleSearchIndex.build(articles, thesaurus(listOf("Koprophagie", "Kot fressen"), listOf("Piloerektion", "Haare aufstellen")))
        assertEquals(2, hit("Kot fressen", "copro", search).matchedWords)
        for (query in listOf("frisst Kot", "Kot frisst er")) {
            val result = search.find(query)
            assertEquals(listOf("copro"), result.hits.map { it.articleId }, query)
            assertEquals(2, result.hits.single().matchedWords, "the term stands for both words: $query")
            assertEquals(listOf("Koprophagie"), result.alsoSearched, query)
        }
        // A separable verb the articles know ("stellt … auf" → "aufstellen") is another form as well.
        val hair = search.find("Mein Hund stellt die Haare auf")
        assertEquals("hair", hair.hits.first().articleId, hair.hits.toString())
        assertEquals(2, hair.hits.first().matchedWords)
        assertEquals(listOf("Piloerektion"), hair.alsoSearched)
    }

    @Test
    fun `a pair leaves out what another query word took - one word of an article counts once`() {
        val articles = listOf(
            article("loose", "Leinenführigkeit", teaser = "Locker gehen lernt er in kleinen Schritten."),
            article("pull", "Ziehen lohnt sich", text = "Er zieht an der Leine, weil er so schneller ankommt."),
            article("rest", "Ruhe", text = "Pause tut gut."),
        )
        val search = ArticleSearchIndex.build(
            articles,
            thesaurus(listOf("zieht an der Leine", "Leinenführigkeit"), listOf("trödelt", "Leinenführigkeit")),
        )
        // "trödelt" took "Leinenführigkeit", so it does not count for the pair "zieht … Leine" as well.
        val result = search.find("zieht an der Leine und trödelt")
        assertEquals(listOf("pull", "loose"), result.hits.map { it.articleId })
        assertEquals(listOf(2, 2), result.hits.map { it.matchedWords })
        // Nor does a second pair with the same word: after "zieht … Leine", "rennt los" gets no "Leinenführigkeit".
        val twoPairs = ArticleSearchIndex.build(
            articles,
            thesaurus(listOf("zieht an der Leine", "Leinenführigkeit"), listOf("rennt los", "Leinenführigkeit")),
        )
        assertEquals(2, hit("zieht an der Leine und rennt los", "loose", twoPairs).matchedWords, "one pair, not both")
        assertEquals(listOf("Leinenführigkeit"), twoPairs.find("zieht an der Leine und rennt los").alsoSearched)
        // What its own words took, the pair still uses: it competes with them, so nothing counts twice.
        val swap = ArticleSearchIndex.build(
            listOf(
                article("swap", "Hergeben lernen", text = "Tauschen klappt, wenn er etwas Besseres bekommt."),
                article("ball", "Ballspiele", text = "Den Ball wirft er gern."),
                article("rest", "Ruhe", text = "Pause tut gut."),
            ),
            thesaurus(listOf("loslassen", "hergeben"), listOf("lässt los", "hergeben")),
        )
        assertEquals(2, hit("lässt nicht los", "swap", swap).matchedWords, "„lässt“ took „hergeben“ through „loslässt“")
        assertEquals(listOf("hergeben"), swap.find("lässt nicht los").alsoSearched)
    }

    @Test
    fun `words written apart come first, a pair of the thesaurus only takes free words`() {
        val articles = listOf(
            article("biology", "Rasse und Alter", text = "Gelerntes wie Leinenziehen bleibt bestehen."),
            article("loose", "Leinenführigkeit", text = "Locker gehen."),
            article("pull", "Ziehen lohnt sich", text = "Die Leine strafft sich."),
        )
        val pairs = thesaurus(listOf("Leinen ziehen", "Leinenführigkeit"))
        val result = ArticleSearchIndex.build(articles, pairs).find("Leinen ziehen")
        assertEquals(listOf("leinen", "ziehen", "leinenziehen"), result.words, "written apart, as „Leinenziehen“")
        assertEquals(emptyList(), result.alsoSearched, "so the pair is not searched for")
        assertEquals(ArticleSearchIndex.build(articles).find("Leinen ziehen"), result)
    }

    @Test
    fun `two words written apart are also joined into a word the thesaurus knows`() {
        val articles = listOf(
            article("puppy", "Der erste Tag mit dem Welpen", text = "Ein Welpe braucht viel Schlaf."),
            article("baby", "Hund und Baby", text = "Wenn ein Baby einzieht, ändert sich viel für deinen Hund."),
            article("old", "Der alte Hund", text = "Ein alter Hund schläft mehr."),
        )
        val query = "wie viel pennt so ein Hunde Baby"
        val plain = ArticleSearchIndex.build(articles).find(query)
        assertEquals(listOf("pennt", "hunde", "baby"), plain.words)
        assertFalse("puppy" in plain.hits.map { it.articleId })

        val result = ArticleSearchIndex.build(articles, thesaurus(listOf("Hundebaby", "Welpe"))).find(query)
        assertEquals(listOf("pennt", "hunde", "baby", "hundebaby"), result.words)
        assertTrue("puppy" in result.hits.map { it.articleId }, result.hits.toString())
        assertEquals(2, result.hits.single { it.articleId == "puppy" }.matchedWords, "„Hundebaby“ stands for both words")
        assertEquals(listOf("Welpe"), result.alsoSearched)
    }

    @Test
    fun `the parts of a split word get their synonyms, a little weaker`() {
        val articles = listOf(
            article("tail", "Die Rute lesen", text = "Wedeln mit der Rute heißt nicht immer Freude."),
            article("mood", "Stimmung", text = "Die Stimmung schwankt im Lauf des Tages."),
            article("calm", "Ruhe", text = "Pause tut gut."),
        )
        // Without the thesaurus the word is cut into "schwan" (as in "schwankt") and a rest.
        assertTrue("mood" in ids("Schwanzwedeln", ArticleSearchIndex.build(articles)))

        val search = ArticleSearchIndex.build(articles, tail)
        val result = search.find("Schwanzwedeln")
        assertEquals(listOf("tail"), result.hits.map { it.articleId })
        assertEquals(2, result.hits.single().matchedWords, "„Schwanz“ and „Wedeln“")
        assertEquals(listOf("Rute"), result.alsoSearched)
        assertEquals(listOf("Rute"), result.hits.single().titleMatches.map { it.of("Die Rute lesen") })
        // Parts of a split word count 0.8 times as much (DERIVED), the synonym of a part 0.8 × 0.5.
        val apart = hit("Schwanz Wedeln", "tail", search)
        assertEquals(apart.score * 0.8, result.hits.single().score, 1e-9)
    }

    @Test
    fun `a misspelled word finds the synonyms of the word it is taken for, weaker`() {
        val articles = listOf(
            article("watch", "Lernen durch Zuschauen", text = "Für Rückruf, Leinenführigkeit oder Verhaltensprobleme fehlen Studien."),
            article("loose", "Lockere Leine üben", teaser = "Welche Wege beim Leinentraining helfen."),
            article("calm", "Ruhe", text = "Pause tut gut."),
        )
        // Without the thesaurus the misspelled word only finds the article that has the word it is taken for.
        assertEquals(listOf("watch"), ids("Leinenfürigkeit", ArticleSearchIndex.build(articles)))

        val search = ArticleSearchIndex.build(articles, thesaurus(listOf("Leinenführigkeit", "Leinentraining")))
        val result = search.find("Leinenfürigkeit")
        assertEquals(listOf("loose", "watch"), result.hits.map { it.articleId }, "the synonym in the teaser, the word itself in the text")
        assertEquals(listOf(1, 1), result.hits.map { it.matchedWords }, "one query word")
        assertEquals(listOf("Leinentraining"), result.alsoSearched)
        // A spelling error counts 0.6 times as much (TYPO), two errors 0.45 times (TYPO_FAR), and so do the synonyms of the
        // word it is taken for.
        val spelledRight = hit("Leinenführigkeit", "loose", search).score
        assertEquals(spelledRight * 0.6, hit("Leinenfürigkeit", "loose", search).score, 1e-6)
        assertEquals(spelledRight * 0.45, hit("Leinenfürigkiet", "loose", search).score, 1e-6)
        // Another ending is the same word.
        assertEquals(listOf("Leinentraining"), search.find("Leinenfürigkeiten").alsoSearched)
    }

    @Test
    fun `a misspelled word is taken for a whole word, not for the longer words it starts`() {
        val articles = listOf(
            article("leash", "Die Leine", text = "Die Leine hängt locker."),
            article("lunge", "Leinenreaktivität", text = "Hinter Leinenreaktivität stecken oft Frust oder Angst."),
            article("rowdy", "Pöbeln", text = "Manche Hunde pöbeln andere an."),
        )
        val search = ArticleSearchIndex.build(articles, thesaurus(listOf("Leinenreaktivität", "pöbeln")))
        // „Leinne“ is „Leine“, and the spelling search also finds the start of „Leinenreaktivität“; but it is not taken for
        // that word, so its synonyms are not searched for.
        val slip = search.find("Leinne")
        assertEquals(setOf("leash", "lunge"), slip.hits.map { it.articleId }.toSet())
        assertEquals(emptyList(), slip.alsoSearched)
        // Misspelled as a whole, the longer word gets its synonyms.
        val whole = search.find("Leinenreaktivtät")
        assertEquals(setOf("lunge", "rowdy"), whole.hits.map { it.articleId }.toSet())
        assertEquals(listOf("pöbeln"), whole.alsoSearched)
    }

    @Test
    fun `another form of a strong verb is the same word`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("poo", "Kotfressen", text = "Manche Hunde fressen Kot."),
                article("food", "Futter", text = "Er frisst gern Gemüse."),
                article("calm", "Ruhe", text = "Pause tut gut."),
            ),
        )
        assertEquals(setOf("poo", "food"), ids("frisst", search).toSet())
        assertEquals(setOf("poo", "food"), ids("fressen", search).toSet())
        assertEquals(listOf("fressen"), hit("frisst", "poo", search).titleMatches.map { it.of("Kotfressen") }, "the part of the compound")
        assertEquals(2, hit("frisst Kot", "poo", search).matchedWords, "„frisst“ through „fressen“, and „Kot“")
        assertEquals(emptyList(), search.find("frisst").alsoSearched, "no word of a thesaurus")
    }

    @Test
    fun `other forms of a strong verb are no start of other words - lesen finds no ließen, messen no Misstrauen`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("read", "Körpersprache lesen", text = "Wer seinen Hund gut liest, sieht mehr. Lies die Signale im Zusammenhang."),
                article("study", "Wem Hunde folgen", text = "Die Forschenden ließen Hunde zwischen zwei Menschen wählen."),
                article("trust", "Erziehung ohne Härte", text = "Härte kann Angst und Misstrauen erzeugen."),
                article("sample", "Kleine Studien", text = "Eine kleine Stichprobe sagt wenig über die Vorlieben vieler Hunde."),
                article("give", "Futter anbieten", text = "Halte die Hand ruhig."),
                article("offer", "Nähe auf Wunsch", text = "Er kommt, wenn man ihm Ruhe anbietet."),
                article("gulp", "Schlingen", text = "Ein hastig fressender Hund schluckt viel Luft."),
            ),
        )
        // "liest" and "lies" count as "lesen" where they stand, but "lies" is no start of "ließen" (from "lassen").
        assertEquals(listOf("read"), ids("lesen", search))
        assertEquals(listOf("read"), ids("liest", search))
        // Nor are "misst", "sticht" and "vorlies" the start of "Misstrauen", "Stichprobe" and "Vorlieben".
        for (query in listOf("messen", "stechen", "vorlesen")) assertEquals(emptyList(), ids(query, search), query)
        // The infinitive still starts words: "frisst" through "fressen" finds "fressender", not only "Kotfressen".
        assertEquals(listOf("gulp"), ids("frisst", search))
        // A separable verb is no fixed form: it still finds the forms its stem starts, "biete … an" also "anbietet".
        assertEquals(listOf("give", "offer"), ids("Ich biete es an", search))
    }

    @Test
    fun `a separable verb whose particle ends the clause is found as one word`() {
        val articles = listOf(
            article("jump", "Anspringen abgewöhnen", text = "Wenn Besuch kommt: Begrüßung mit vier Pfoten auf dem Boden."),
            article("play", "Spielen und Toben", text = "Er springt gern über Stöcke."),
            article("pickup", "Futter vom Boden", text = "Viele Hunde wollen alles aufnehmen, was draußen liegt."),
            article("bark", "Anbellen", text = "Manche Hunde tun das bei Fremden."),
            article("rest", "Ruhe", text = "Besuch ist da, er bleibt auf der Decke."),
        )
        val search = ArticleSearchIndex.build(articles)
        val jump = search.find("Mein Hund springt jeden Besuch an")
        assertEquals("jump", jump.hits.first().articleId)
        assertEquals(2, jump.hits.first().matchedWords, "„anspringt“ for „springt“, and „Besuch“")
        assertEquals(listOf("Anspringen"), jump.hits.first().titleMatches.map { it.of("Anspringen abgewöhnen") })
        assertEquals(listOf("hund", "springt", "besuch"), jump.words, "the query words stay what the query says")
        assertEquals(1, hit("Mein Hund springt jeden Besuch", "jump", search).matchedWords, "without the particle only „Besuch“")
        // "nimmt … auf" with the other form of the verb: "aufnehmen".
        assertEquals(3, hit("Er nimmt Futter vom Boden auf", "pickup", search).matchedWords)
        // A particle in the middle of a sentence makes no verb.
        assertFalse("bark" in ids("Er bellt jeden Gast", search), "„bellt“ alone is no „Anbellen“")
        assertTrue("bark" in ids("Er bellt jeden Gast an", search))
        assertFalse("bark" in ids("Er bellt an der Tür", search))
    }

    @Test
    fun `with a thesaurus every query word keeps its bold mark`() {
        // 40 query words of four letters, each with a synonym in the text, and every two neighbours a two-word term.
        val all = madeUpWords(100)
        val words = all.take(SearchText.MAX_QUERY_WORDS)
        val synonyms = all.subList(40, 80)
        val pairs = all.subList(80, 100)
        val groups = words.indices.map { SynonymGroup(listOf(words[it], synonyms[it])) } +
            pairs.indices.map { SynonymGroup(listOf("${words[2 * it]} ${words[2 * it + 1]}", pairs[it])) }
        val query = words.joinToString(" ")
        assertTrue(query.length <= SearchText.MAX_QUERY_CHARS)
        val search = ArticleSearchIndex.build(
            listOf(
                article("all", query, text = (synonyms + pairs).joinToString(" ") + "."),
                article("other", "Pause", text = "Ruhe nach dem Spiel."),
            ),
            Thesaurus.of(groups),
        )
        val result = search.find(query)
        assertEquals(words, result.words)
        assertEquals((synonyms + pairs).toSet(), result.alsoSearched.toSet())
        val hit = result.hits.single()
        assertEquals(words.size, hit.matchedWords)
        assertEquals(words.toSet(), hit.titleMatches.map { query.substring(it.start, it.end) }.toSet(), "every query word, no other")
        val bold = hit.snippetMatches.map { hit.snippet.substring(it.start, it.end) }
        assertTrue(bold.isNotEmpty())
        assertTrue(bold.all { it in synonyms || it in pairs }, bold.toString())
    }

    /** Made-up words of four letters ("baba", "babi" …): none is a filler word, none occurs inside another. */
    private fun madeUpWords(count: Int): List<String> {
        val consonants = "bdfgklmprtw"
        val vowels = "aiou"
        val all = sequence { for (a in consonants) for (b in vowels) for (c in consonants) for (d in vowels) yield("$a$b$c$d") }
        return all.filter { !SearchText.isStopword(it) }.take(count).toList()
    }

    @Test
    fun `searches on several threads at once find what one search finds`() {
        val thesaurus = Thesaurus.of(
            listOf(
                SynonymGroup(listOf("Rute", "Schwanz")),
                SynonymGroup(listOf("Leine", "Strick")),
                SynonymGroup(listOf("Silvester", "Böller", "Feuerwerk")),
                SynonymGroup(listOf("zieht an der Leine", "Schleppleine")),
                SynonymGroup(listOf("Welpe", "Hundebaby")),
            ),
        )
        val queries = listOf(
            "Schwanz", "Strick", "Böller", "zieht an der Leine", "Hunde Baby", "Leine ziehen", "Böllerangst", "Maul Korb",
            "Mein Hund hat an Silvester Angst vor dem Feuerwerk und zieht an der Leine", "Gewiter", "frisst",
        )
        val expected = queries.map { ArticleSearchIndex.build(library, thesaurus).find(it) }
        repeat(5) {
            // A fresh index each round: all threads fill its store of alternatives at the same time.
            val search = ArticleSearchIndex.build(library, thesaurus)
            val pool = Executors.newFixedThreadPool(THREADS)
            try {
                val start = CountDownLatch(1)
                val results = (0 until THREADS).map { t ->
                    pool.submit(
                        Callable {
                            start.await()
                            List(ROUNDS) { round -> queries.indices.map { (it + t + round) % queries.size } }.flatten()
                                .map { it to search.find(queries[it]) }
                        },
                    )
                }
                start.countDown()
                for (future in results) for ((k, result) in future.get(1, TimeUnit.MINUTES)) assertEquals(expected[k], result, queries[k])
            } finally {
                pool.shutdownNow()
            }
        }
    }

    private companion object {
        const val THREADS = 8
        const val ROUNDS = 5
    }
}
