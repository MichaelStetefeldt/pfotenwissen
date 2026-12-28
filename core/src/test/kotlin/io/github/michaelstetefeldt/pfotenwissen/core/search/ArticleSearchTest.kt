package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ArticleSearchTest {

    private fun article(
        id: String,
        title: String,
        teaser: String = "",
        summary: List<String> = emptyList(),
        heading: String = "Worum es geht",
        text: String = "",
        points: List<String> = emptyList(),
        tip: String = "",
        deeper: String = "",
    ) = SearchableArticle(
        id, title, teaser,
        ArticleBody(
            summary = summary,
            sections = listOf(ArticleSection(heading, text, points)),
            tip = tip,
            deeper = if (deeper.isEmpty()) emptyList() else listOf(ArticleSection("Studien", deeper)),
        ),
    )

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
            summary = listOf("Beißen im Spiel ist bei Welpen normal.", "Unterbrich das Spiel kurz, wenn Zähne auf Haut landen."),
        ),
        article(
            "silvester", "Geräuschangst und Silvester: früh vorbereiten",
            teaser = "So kommt dein Hund besser durch laute Nächte.",
            text = "Bei Gewitter oder Feuerwerk zeigt dein Hund oft, wie groß seine Angst vor lauten Geräuschen ist.",
        ),
        article(
            "angst", "Angst abbauen in kleinen Schritten",
            teaser = "Mit Abstand und gutem Futter baust du die Angst deines Hundes ab.",
        ),
        article(
            "maulkorb", "Maulkorb und Auto",
            teaser = "Wie dein Hund den Maulkorb mit Gutem verbindet.",
            text = "Im Auto braucht dein Hund keinen Maulkorb, aber eine sichere Box.",
        ),
    )

    private val index = ArticleSearchIndex.build(library)

    private fun ids(query: String, search: ArticleSearchIndex = index) = search.search(query).hits.map { it.articleId }

    private fun hit(query: String, id: String, search: ArticleSearchIndex = index) = search.search(query).hits.single { it.articleId == id }

    private fun MatchRange.of(text: String) = text.substring(start, end)

    @Test
    fun `whoever types without umlauts finds them anyway`() {
        assertEquals(listOf("lange-leinen"), ids("Rueckruf"))
        assertEquals(listOf("lange-leinen"), ids("rückruf"))
        assertEquals("silvester", ids("Geraeuschangst").first())
        assertEquals("beisshemmung", ids("Beisshemmung").first())
    }

    @Test
    fun `the stem of a query word finds the start of words`() {
        assertEquals(listOf("beisshemmung"), ids("welp"), "„welp“ finds „Welpen“ and „Welpengruppe“")
        assertEquals("leine-ziehen", ids("zieh").first(), "„zieh“ finds „ziehen“")
        assertEquals(listOf("beisshemmung"), ids("Welpe"))
        assertEquals("beisshemmung", ids("beißt").first(), "„beißt“ finds „Beißen“ and „Beißhemmung“")
    }

    @Test
    fun `parts of compound words are found, but weaker than the word itself`() {
        assertEquals(listOf("angst", "silvester"), ids("Angst"), "both have it in the title, but one only inside „Geräuschangst“")
        val title = hit("Angst", "silvester").titleMatches.single()
        assertEquals("angst", title.of(library[3].title), "only the part is bold - „Geräusch“ is a word of the articles")
        assertTrue("lange-leinen" in ids("Leine"), "„Schleppleine“ contains „Leine“")
        assertTrue("lange-leinen" in ids("Leinen"))
    }

    @Test
    fun `a word part needs a real word in front - kleine is no Leine`() {
        val leash = ArticleSearchIndex.build(
            listOf(
                article("a", "In kleinen Schritten", text = "Alleine bleiben übst du langsam."),
                article("b", "Die Schleppleine", text = "Eine lange Leine."),
            ),
        )
        assertEquals(listOf("b"), ids("Leine", leash))
    }

    @Test
    fun `misspelled words are found, weaker than spelled right`() {
        assertEquals(listOf("silvester"), ids("Gewiter"), "one error from 5 letters")
        assertEquals(listOf("silvester"), ids("Silvster"))
        assertEquals(listOf("beisshemmung"), ids("Welpengrupe"), "transposed or missing letters")
        assertEquals(listOf("beisshemmung"), ids("Biesshemmung"), "swapped neighbours count as one error")
        assertEquals(listOf("silvester"), ids("Geräuschagnst"))
        assertEquals(listOf("beisshemmung"), ids("Wleopengrupe"), "two errors from 9 letters")
        assertTrue(ids("Gawittar").isEmpty(), "two errors in a word of 8 letters are too many")
        assertTrue(ids("Rute").isEmpty(), "no spelling errors below 5 letters")
        assertTrue(hit("Gewiter", "silvester").score < hit("Gewitter", "silvester").score)
    }

    @Test
    fun `a compound that occurs nowhere is split into known words`() {
        assertEquals("silvester", ids("Silvesterangst").first())
        assertEquals(2, hit("Silvesterangst", "silvester").matchedWords)
        // The rest of the word is unknown: the known front part still finds something.
        assertEquals(listOf("leine-ziehen", "lange-leinen"), ids("Leinenfürigkeit").take(2).sorted().reversed())
        // The front part is a whole word, not just its stem: "Rückruftraining" is not "Rückruft" + "raining".
        val training = ArticleSearchIndex.build(
            listOf(article("a", "Der Rückruf", text = "Ein Rückruf will geübt sein."), article("b", "Leinentraining", text = "Locker gehen.")),
        )
        assertEquals(listOf("a", "b"), ids("Rückruftraining", training))
        assertEquals("training", hit("Rückruftraining", "b", training).titleMatches.single().of("Leinentraining"))
        // Without a whole word in front, the start of a known word will do: "Jagdtrieb" finds "Jagdverhalten".
        val hunting = ArticleSearchIndex.build(listOf(article("a", "Jagdverhalten verstehen"), article("b", "Ruhe", text = "Pause machen.")))
        assertEquals(listOf("a"), ids("Jagdtrieb", hunting))
    }

    @Test
    fun `a misspelled word is not cut into fragments of other words`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("guilty", "Der schuldige Blick"),
                article("sleep", "Schlafen und Schlecken", text = "Freudig verrät er es."),
            ),
        )
        assertEquals(listOf("guilty"), ids("schludig", search), "swapped letters, not „Schl…“ and „…udig“")
        assertTrue(ids("verruckt", search).isEmpty(), "no „Verr…“")
        // An ending such as "-chen" is no word of its own: "Pfötchen" is about the paw, not about every "-chen".
        val paws = ArticleSearchIndex.build(listOf(article("paw", "Pfoten pflegen", text = "Halte die Pfote."), article("x", "Mädchen", text = "Ein Häppchen.")))
        assertEquals(listOf("paw"), ids("Pfötchen", paws))
    }

    @Test
    fun `a typo keeps the first letter, and short words only allow the common slips`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("alone", "Allein bleiben"),
                article("small", "In kleinen Schritten", text = "Eine kleine Pause."),
                article("drink", "Trinken und trocknen", text = "Nagen am Knochen."),
                article("growl", "Knurren", text = "Er knurrt leise."),
            ),
        )
        assertEquals(listOf("alone"), ids("aleine", search), "„allein“ with one l too few, not „kleine“")
        assertEquals(listOf("growl"), ids("knurt", search), "one r too few")
        assertTrue(ids("Tricks", search).isEmpty(), "„trinken“ is no misspelled „Tricks“")
        assertTrue(ids("Nagel", search).isEmpty(), "„nagen“ is no misspelled „Nagel“")
    }

    @Test
    fun `words written apart are found as the compound`() {
        val result = index.search("Maul Korb")
        assertEquals(listOf("maul", "korb", "maulkorb"), result.words)
        assertEquals("maulkorb", result.hits.first().articleId)
        assertEquals(listOf("Maulkorb"), result.hits.first().titleMatches.map { it.of(library[5].title) })
        // Words that form no word of the articles stay two words.
        assertEquals(listOf("leine", "maulkorb"), index.search("Leine Maulkorb").words)
    }

    @Test
    fun `letters inside another word are no hit, a compound with a real word in front is`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("table", "Betteln am Tisch", text = "Gib nichts vom Tisch."),
                article("practical", "Praktisch und hektisch", text = "Ganz praktisch."),
                article("vet", "Auf dem Behandlungstisch", text = "Die Behandlung bleibt ruhig."),
            ),
        )
        assertEquals(listOf("table", "vet"), ids("Tisch", search))
        assertEquals("tisch", hit("Tisch", "vet", search).titleMatches.single().of("Auf dem Behandlungstisch"))
    }

    @Test
    fun `next to the real word, letters inside other words neither win the snippet nor count`() {
        val wolf = article(
            "wolf", "Der Alpha-Mythos",
            teaser = "Ein Beispiel aus der Forschung.",
            text = "Auf der arktischen Insel lebte ein Rudel. Ob dein Hund am Tisch bettelt, hat damit nichts zu tun.",
            deeper = "Im Spiel tauschen Hunde die Rollen.",
        )
        val others = listOf(article("other", "Pause", text = "Ruhe nach dem Spiel und Futter am Tisch."), article("calm", "Ruhige Tage", text = "Schlaf tut gut."))
        val search = ArticleSearchIndex.build(listOf(wolf) + others)

        val table = hit("Tisch", "wolf", search)
        assertEquals("Ob dein Hund am Tisch bettelt, hat damit nichts zu tun.", table.snippet, "not the earlier sentence with „arktischen“")
        assertEquals(listOf("Tisch"), table.snippetMatches.map { it.of(table.snippet) })
        assertFalse(table.inDeeper)

        val play = hit("Spiel", "wolf", search)
        assertEquals("Im Spiel tauschen Hunde die Rollen.", play.snippet, "the real word in „Mehr Tiefe“, not „Beispiel“ in the teaser")
        assertEquals(listOf("Spiel"), play.snippetMatches.map { it.of(play.snippet) })
        assertTrue(play.inDeeper)
        // "Beispiel" in the teaser (weight 6) must not outweigh the real word in "Mehr Tiefe" (weight 1).
        val withoutExample = ArticleSearchIndex.build(listOf(wolf.copy(teaser = "Aus der Forschung.")) + others)
        assertEquals(hit("Spiel", "wolf", withoutExample).score, play.score, 1e-9)
    }

    @Test
    fun `two words are only joined into a word the articles really have`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("growl", "Knurren ist eine Warnung", text = "Situationen wie Spiel und Futterverteidigung klingen anders."),
                article("guard", "Wenn dein Hund Futter bewacht", text = "Manche Hunde verteidigen ihr Futter oder Spielzeug."),
                article("muzzle", "Maulkorb", text = "Den Maulkorb übst du in kleinen Schritten."),
            ),
        )
        val spoken = search.search("Mein Hund will sein Futter verteidigen, was tun?")
        assertEquals(listOf("hund", "futter", "verteidigen"), spoken.words, "„Futterverteidigung“ only starts with „futterverteidig“")
        assertEquals("guard", spoken.hits.first().articleId)

        assertEquals(listOf("maul", "korb", "maulkorb"), search.search("Maul Korb").words)
        assertEquals(listOf("maul", "korb", "maulkorb"), search.search("Maul-Korb").words)
        assertEquals(listOf("maul", "korb"), search.search("Maul, Korb").words, "a comma parts the words")
    }

    @Test
    fun `words written apart are still searched for on their own`() {
        // Like the real articles, every one of them mentions the dog.
        fun aboutDogs(id: String, title: String, text: String = "", summary: List<String> = emptyList()) =
            article(id, title, teaser = "Was dein Hund dabei lernt.", summary = summary, text = text)
        val search = ArticleSearchIndex.build(
            listOf(
                aboutDogs("biology", "Rasse und Alter", text = "Gelerntes wie Leinenziehen bleibt dagegen bestehen."),
                aboutDogs("pulling", "Warum Hunde an der Leine ziehen", text = "Ziehen lohnt sich, weil er so schneller ankommt."),
                aboutDogs("loose", "Lockere Leine üben", text = "Zieht er, bleibst du stehen."),
                aboutDogs("dogplay", "Hundespiel lesen", text = "Spielsignale zeigen, ob beide Spaß haben."),
                aboutDogs("puppies", "Spielen will gelernt sein", summary = listOf("Beißen im Spiel ist bei Welpen normal.")),
                aboutDogs("rest", "Ruhe", text = "Pause tut gut."),
            ),
        )
        // „Leinenziehen“ stands in one side article; the articles with „Leine“ and „ziehen“ still count, and come first.
        assertEquals(listOf("pulling", "loose", "biology"), ids("Leinen ziehen", search))
        // The word both make together stands for both: „Hundespiel“ comes first, although „Hund“ is in every article.
        assertEquals(listOf("dogplay", "puppies"), ids("Hunde Spiel", search))
    }

    @Test
    fun `the end of a long spoken question still counts`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("biology", "Rasse und Alter", text = "Ob ein Mischling aus dem Tierheim drei Jahre alt ist, sagt wenig. Eine Frage der Erfahrung."),
                article("reactive", "Frust an der Leine", text = "Kommt ein anderer Hund, bellt er und zieht an der Leine."),
            ),
        )
        val question = "Hallo, ich habe eine Frage zu meinem Hund, er ist drei Jahre alt und ein Mischling aus dem Tierheim, " +
            "und wenn wir spazieren gehen und ein anderer Hund kommt, dann bellt er und zieht an der Leine"
        val result = search.search(question)
        assertTrue(result.words.containsAll(listOf("bellt", "zieht", "leine")), result.words.toString())
        assertTrue("reactive" in result.hits.map { it.articleId })
    }

    /** Made-up words of four letters ("baba", "babi" …): none is a filler word, none occurs inside another. */
    private fun madeUpWords(count: Int): List<String> {
        val consonants = "bdfgklmprtw"
        val vowels = "aiou"
        val all = sequence { for (a in consonants) for (b in vowels) for (c in consonants) for (d in vowels) yield("$a$b$c$d") }
        return all.filter { !SearchText.isStopword(it) }.take(count).toList()
    }

    @Test
    fun `300 characters of different words and pairs stay within the marks, and every word searched for is marked`() {
        assertTrue(SearchText.MAX_QUERY_WORDS + SearchText.MAX_QUERY_WORDS / 2 <= ArticleSearchIndex.MAX_MARKED_TERMS, "query words and joined words fit")
        // 60 different words; each two neighbours also make a word of the article ("baba babi" → "babababi").
        val words = madeUpWords(60)
        val query = words.joinToString(" ")
        assertTrue(query.length in 290..SearchText.MAX_QUERY_CHARS, "${query.length} characters")
        val pairs = words.chunked(2).map { it.joinToString("") }
        val search = ArticleSearchIndex.build(
            listOf(article("all", query, text = pairs.joinToString(" ") + "."), article("other", "Pause", text = "Ruhe nach dem Spiel.")),
        )
        val result = search.search(query)

        val searched = SearchText.queryWords(query)
        assertEquals(words.take(SearchText.HEAD_WORDS) + words.takeLast(SearchText.MAX_QUERY_WORDS - SearchText.HEAD_WORDS), searched)
        assertEquals(SearchText.MAX_QUERY_WORDS / 2, (result.words - searched.toSet()).size, "every pair of neighbours searched for is joined")
        assertTrue(result.words.size <= ArticleSearchIndex.MAX_MARKED_TERMS, "${result.words.size} terms")

        val hit = result.hits.single()
        assertEquals(searched.toSet(), hit.titleMatches.map { query.substring(it.start, it.end) }.toSet(), "every word searched for, no other")
        val bold = hit.snippetMatches.map { hit.snippet.substring(it.start, it.end) }
        assertTrue(bold.isNotEmpty())
        for (pair in pairs) {
            val kept = pair.take(4) in searched
            if (pair in hit.snippet) assertEquals(kept, pair in bold, pair)
        }
    }

    @Test
    fun `with more terms than can be marked, every query word keeps its mark`() {
        // Compounds of three made-up words that occur nowhere as a whole are searched for as their three parts; with the
        // single words and the words two of them make together, that is more than can be marked.
        val parts = madeUpWords(68)
        val compounds = parts.take(60).chunked(3).map { it.joinToString("") }
        val single = parts.drop(60)
        val query = (compounds + single).joinToString(" ")
        assertTrue(query.length <= SearchText.MAX_QUERY_CHARS, "${query.length} characters")
        // First of all, every one of the 28 query words is searched for: else a part would be missing for that reason.
        assertEquals(compounds + single, SearchText.queryWords(query), "all 28 query words are searched for")
        val title = parts.joinToString(" ")
        val search = ArticleSearchIndex.build(
            listOf(
                article("all", title, text = single.chunked(2).joinToString(" ") { it.joinToString("") } + "."),
                article("other", "Pause", text = "Ruhe nach dem Spiel."),
            ),
        )
        val hit = search.search(query).hits.single()
        val bold = hit.titleMatches.map { title.substring(it.start, it.end) }.toSet()
        assertTrue(bold.size <= ArticleSearchIndex.MAX_MARKED_TERMS, "${bold.size} marked")
        assertTrue(bold.size < parts.size, "the limit is reached: ${bold.size} of ${parts.size} parts marked")
        // Each compound keeps its first part, each single word itself.
        for (c in compounds.indices) assertTrue(parts[3 * c] in bold, compounds[c])
        for (word in single) assertTrue(word in bold, word)
    }

    @Test
    fun `a short stem is no start of other words`() {
        val search = ArticleSearchIndex.build(
            listOf(
                article("law", "Recht und Gesetz"),
                article("count", "Rechnen mit Futter", text = "Rechne die Leckerlis ein."),
                article("tremble", "Angst zeigen", text = "Er zittert."),
            ),
        )
        assertEquals(listOf("law"), ids("recht", search), "the stem „rech“ does not find „rechnen“")
        assertEquals(listOf("tremble"), ids("Zittern", search), "„zitter“ finds „zittert“")
    }

    @Test
    fun `the infinitive with zu is the same verb`() {
        val search = ArticleSearchIndex.build(listOf(article("a", "Neues Verhalten", text = "So ist es leicht, ihm Tricks beizubringen."), article("b", "Pause")))
        assertEquals(listOf("a"), ids("beibringen", search))
    }

    @Test
    fun `filler words in the text never count as matches`() {
        val text = ArticleSearchIndex.build(listOf(article("a", "Wenn der Welpe schläft"), article("b", "Wenn es regnet")))
        assertEquals(listOf("a"), ids("we", text), "„we“ is the start of „Welpe“, not of „wenn“")
        assertEquals(listOf("Welpe"), hit("we", "a", text).titleMatches.map { it.of("Wenn der Welpe schläft") })
    }

    @Test
    fun `the title counts most, then teaser and summary, headings, tip, text and Mehr Tiefe`() {
        val fields = listOf(
            article("deeper", "Erstens", deeper = "Hier steht Clicker in der Tiefe."),
            article("text", "Zweitens", text = "Hier steht Clicker im Text."),
            article("tip", "Drittens", tip = "Ein Clicker als Tipp."),
            article("heading", "Viertens", heading = "Der Clicker"),
            article("teaser", "Fünftens", teaser = "Ein Clicker im Teaser."),
            article("title", "Der Clicker"),
            article("other", "Sonst nichts", text = "Kein Treffer hier."),
        )
        assertEquals(listOf("title", "teaser", "heading", "tip", "text", "deeper"), ids("Clicker", ArticleSearchIndex.build(fields)))
        val summary = ArticleSearchIndex.build(
            listOf(article("heading", "Eins", heading = "Der Clicker"), article("summary", "Zwei", summary = listOf("Ein Clicker hilft."))),
        )
        assertEquals(listOf("summary", "heading"), ids("Clicker", summary))
    }

    @Test
    fun `a whole spoken question finds the article about it`() {
        val result = index.search("Mein Hund zieht an der Leine, was kann ich tun?")
        assertEquals(listOf("hund", "zieht", "leine"), result.words)
        assertEquals("leine-ziehen", result.hits.first().articleId)
        assertEquals(2, result.hits.first().matchedWords, "„Hund“ is in every article, so it does not count")
        assertEquals(listOf("leine-ziehen", "lange-leinen"), result.hits.map { it.articleId }, "articles that only mention the dog are no hits")
        assertEquals(listOf("beisshemmung"), ids("Warum beißt mein Welpe so oft?"))
    }

    @Test
    fun `words found in nearly every article weigh almost nothing`() {
        assertEquals(listOf("maulkorb"), ids("Hund Maulkorb"))
        assertTrue(hit("Hund Maulkorb", "maulkorb").score < hit("Maulkorb", "maulkorb").score * 1.05, "„Hund“ adds less than 5 %")
        // Alone they still find everything, the title first.
        val everything = ids("Hund")
        assertEquals(library.size, everything.size)
        assertEquals("leine-ziehen", everything.first(), "the only title with „Hunde“")
        // But not next to a word that occurs nowhere: then nothing fits.
        assertTrue(ids("Hund Zebra").isEmpty())
    }

    @Test
    fun `more meaningful query words come before a higher score`() {
        val two = ArticleSearchIndex.build(
            listOf(
                article("title", "Die Leine", teaser = "Alles über den Hund."),
                article("both", "Spaziergang", text = "Dein Hund zieht an der Leine."),
                article("none", "Pause", text = "Der Hund ruht."),
            ),
        )
        val result = two.search("Leine ziehen")
        assertEquals(listOf("both", "title"), result.hits.map { it.articleId })
        assertTrue(result.hits[0].score < result.hits[1].score, "fewer points, but both words")
    }

    @Test
    fun `equal scores keep the order of the articles`() {
        val same = ArticleSearchIndex.build(List(5) { article("a$it", "Thema $it", text = "Der Clicker im Alltag.") })
        assertEquals(List(5) { "a$it" }, ids("Clicker", same))
    }

    @Test
    fun `empty or too short queries find nothing`() {
        for (query in listOf("", "  ", "a", "was kann ich tun?")) {
            val result = index.search(query)
            assertTrue(result.words.isEmpty(), query)
            assertTrue(result.hits.isEmpty(), query)
        }
        assertTrue(index.search("Zebra").hits.isEmpty())
        assertEquals(listOf("zebra"), index.search("Zebra").words)
        assertTrue(ArticleSearchIndex.EMPTY.search("Leine").hits.isEmpty())
        assertEquals(0, ArticleSearchIndex.EMPTY.size)
    }

    @Test
    fun `the snippet is the sentence with the most matches, or the teaser if only the title matches`() {
        val leash = hit("Leine ziehen", "leine-ziehen")
        assertEquals(library[0].body.sections[0].text, leash.snippet)
        assertEquals(listOf("Leine", "Ziehen"), leash.snippetMatches.map { it.of(leash.snippet) })
        assertEquals(listOf("Leine", "ziehen"), leash.titleMatches.map { it.of(library[0].title) })

        val both = hit("Maulkorb Auto", "maulkorb")
        assertEquals("Im Auto braucht dein Hund keinen Maulkorb, aber eine sichere Box.", both.snippet, "two words beat the teaser with one")
        assertEquals(listOf("Auto", "Maulkorb"), both.snippetMatches.map { it.of(both.snippet) })
        assertEquals("Wie dein Hund den Maulkorb mit Gutem verbindet.", hit("Maulkorb", "maulkorb").snippet, "equal matches: the teaser first")

        val titleOnly = ArticleSearchIndex.build(listOf(article("a", "Der Maulkorb", teaser = "Gut vorbereitet unterwegs.", text = "Mehr dazu im Text.")))
        val teaser = hit("Maulkorb", "a", titleOnly)
        assertEquals("Gut vorbereitet unterwegs.", teaser.snippet)
        assertTrue(teaser.snippetMatches.isEmpty())
        assertEquals("Maulkorb", teaser.titleMatches.single().of("Der Maulkorb"))
    }

    @Test
    fun `long sentences are cut at whole words with an ellipsis, and the highlights still fit`() {
        val words = "Am Anfang steht ein langer Satz mit vielen Wörtern, die nur Füllstoff sind und den Platz füllen, bevor endlich etwas kommt"
        val sentence = "$words: Die Schleppleine gibt Freiheit, und danach folgen noch sehr viele weitere Wörter, damit der Satz am Ende viel zu lang für eine kurze Vorschau wird."
        val long = ArticleSearchIndex.build(listOf(article("a", "Lange Sätze", text = sentence)))
        val hit = hit("Schleppleine", "a", long)
        assertTrue(hit.snippet.startsWith("… "), hit.snippet)
        assertTrue(hit.snippet.endsWith(" …"), hit.snippet)
        assertTrue(hit.snippet.length <= ArticleSearchIndex.SNIPPET_LENGTH + 4, "${hit.snippet.length}: ${hit.snippet}")
        val inner = hit.snippet.removePrefix("… ").removeSuffix(" …")
        assertTrue(sentence.contains(inner), "a piece of the original")
        assertTrue(sentence.indexOf(inner).let { it == 0 || sentence[it - 1] == ' ' }, "starts at a word")
        assertTrue(sentence.indexOf(inner).let { sentence[it + inner.length] == ' ' }, "ends at a word")
        assertEquals("Schleppleine", hit.snippetMatches.single().of(hit.snippet))
        assertFalse(inner.last() in ",;:", "no dangling comma: $inner")

        // Short sentences stay whole.
        val short = ArticleSearchIndex.shorten("Kurz und gut.", listOf(MatchRange(0, 4)))
        assertEquals("Kurz und gut." to listOf(MatchRange(0, 4)), short)
    }

    @Test
    fun `highlights point into the original text, also with ß and umlauts`() {
        val text = "Großstadtlärm, Feuerwerk und die Straße machen manchen Hunden Geräuschangst."
        val search = ArticleSearchIndex.build(listOf(article("a", "Laute Straßen", teaser = text)))
        fun bold(query: String) = hit(query, "a", search).snippetMatches.map { it.of(text) }
        assertEquals(listOf("Straße"), bold("Strasse"))
        assertEquals(listOf("Straße"), bold("strase"), "one error")
        assertEquals(listOf("angst"), bold("Angst"), "only the part of „Geräuschangst“")
        assertEquals(listOf("lärm"), bold("Laerm"))
        assertEquals(listOf("werk"), bold("Werk"))
        assertEquals(listOf("Geräuschangst"), bold("Geraeuschangst"))
        assertEquals(listOf("Hunden"), bold("hund"), "the only word, so it is shown even though it is everywhere")
        assertEquals(listOf("Straßen"), hit("Strasse", "a", search).titleMatches.map { it.of("Laute Straßen") })
    }

    @Test
    fun `sentences end at punctuation but not after ordinal numbers`() {
        assertEquals(
            listOf("Ab der 14. Lebenswoche ändert sich viel.", "Dann „Sitz“.", "Wirklich?", "Ja!"),
            ArticleSearchIndex.sentences("Ab der 14. Lebenswoche ändert sich viel. Dann „Sitz“. Wirklich? Ja!"),
        )
    }

    /** The real articles of the repository: typed queries must stay fast, with a thesaurus and long spoken questions too. */
    @Test
    fun `searching the real articles is fast enough for every keystroke`() {
        val dir = System.getProperty("pfotenwissen.contentDir")?.let(::File)?.takeIf { File(it, "index.json").exists() } ?: return
        val articles = ContentJson.parseIndex(File(dir, "index.json").readText()).packs.flatMap { entry ->
            val pack = ContentJson.parsePack(File(dir, entry.file).readText())
            pack.articles.map { SearchableArticle(it.id, it.title, it.teaser, it.body()) }
        }
        assertTrue(articles.size >= 50, "${articles.size} articles")
        val queries = listOf(
            "l", "le", "lei", "leine", "Mein Hund zieht an der Leine, was kann ich tun?", "Gewitter", "Leinenfürigkeit",
            "welpe beisst", "Hund hat Angst vor Silvester", "Silvesterangst", "Rueckruf", "Stubenreinhiet", "Hund",
        )
        val plain = perQueryMs(ArticleSearchIndex.build(articles), queries)
        assertTrue(plain < 10.0, "%.2f ms per query".format(plain))

        val thesaurus = Thesaurus.of(TEST_THESAURUS)
        assertTrue(TEST_THESAURUS.size >= 40)
        val spoken = SPOKEN_QUESTIONS.onEach { assertTrue(it.length in 200..SearchText.MAX_QUERY_CHARS, "${it.length}: $it") }
        val index = ArticleSearchIndex.build(articles, thesaurus)
        // Once without the second try of search(): the thesaurus breaks none of these searches (which would also cost time).
        (queries + spoken).forEach(index::find)
        val withThesaurus = perQueryMs(index, queries + spoken)
        println("Suche: %.2f ms je Anfrage, mit Thesaurus und langen Fragen %.2f ms".format(Locale.ROOT, plain, withThesaurus))
        assertTrue(withThesaurus < 10.0, "%.2f ms per query with the thesaurus".format(withThesaurus))
    }

    /** Milliseconds per query, after warming up (which also fills what the index keeps of the alternatives). */
    private fun perQueryMs(index: ArticleSearchIndex, queries: List<String>): Double {
        repeat(3) { queries.forEach(index::search) }
        val rounds = 20
        val start = System.nanoTime()
        repeat(rounds) { queries.forEach(index::search) }
        return (System.nanoTime() - start) / 1e6 / (rounds * queries.size)
    }

    private companion object {
        /**
         * A thesaurus of the size and kind the packs will have, made up for timing only: everyday words and technical
         * terms, English and German, two-word terms, groups with "to". Not checked for content.
         */
        val TEST_THESAURUS: List<SynonymGroup> = listOf(
            "Rute Schwanz", "wedeln wackeln", "eingezogen eingeklemmt", "Pubertät Flegelphase Flegelalter Teenager",
            "Krallen Nägel", "Kot Kacke Hundekot Haufen", "Leinenreaktivität pöbeln Pöbler Leinenpöbler",
            "Feuerwerk Böller Böllerei Knaller Jahreswechsel", "Spaziergang Gassi", "schlafen pennen dösen",
            "ziehen zerren", "jaulen heulen winseln fiepen", "auslasten auspowern Auslastung", "aufreiten rammeln",
            "Leckerli Leckerchen Belohnungshappen", "Rückzugsort verkriechen", "Rückruf Recall", "Notfall Emergency",
            "locken Lure Lockfutter", "ausschleichen Fading", "Löschung Extinktion Extinction",
            "Ressourcenverteidigung Guarding bewachen", "Trennung Separation", "Leine Leash", "locker loose",
            "Entspannung Relaxation", "Auslöser Trigger", "Zusammenhang Korrelation", "Ursache Kausalität",
            "Signalkontrolle Stimuluskontrolle", "Walauge Whale", "Beißhemmung Inhibition", "Giftköder vergiftet",
            "gucken schauen blicken", "merken bemerken erkennen", "Tierarzt Tierärztin Veterinär",
        ).map { SynonymGroup(it.split(' ')) } + listOf(
            SynonymGroup(listOf("lässt los", "hergeben", "tauschen")),
            SynonymGroup(listOf("kommt zurück", "Rückruf")),
            SynonymGroup(listOf("zieht an der Leine", "Leinenführigkeit")),
            SynonymGroup(listOf("Hundebaby", "Welpe")),
            SynonymGroup(listOf("Reh", "Hase", "Fuchs"), to = listOf("Wild")),
        )

        /** Spoken questions as long as the search field allows, with words of [TEST_THESAURUS], verb forms and particles. */
        val SPOKEN_QUESTIONS = listOf(
            "Hallo, wir haben seit drei Monaten einen Labrador Mischling aus dem Tierschutz, er ist zwei Jahre alt, " +
                "sehr lieb zu Kindern und Katzen, frisst gut und schläft viel, nur beim Gassi gehen am Abend im Park, " +
                "wenn ein anderer Rüde kommt, dann bellt er laut und zieht an der Leine",
            "Mein Hund lässt beim Spielen den Ball nicht los und knurrt, wenn ich ihn wegnehmen will, was kann ich da " +
                "machen, damit er ihn freiwillig hergibt und wir weiter entspannt spielen können, ohne dass er schnappt",
            "Unser Welpe ist jetzt in der Flegelphase, er pöbelt an der Leine andere Hunde an, frisst draußen Kacke vom " +
                "Boden, springt jeden Besuch an und kommt nicht zurück, wenn ich ihn rufe, wo fange ich am besten an",
            "Seit Silvester hat er Angst vor Knallern und Böllern, verkriecht sich unter dem Tisch, jault nachts und " +
                "schläft kaum noch, die Rute ist oft eingeklemmt, wie kann ich ihm helfen und was hilft gegen die Panik",
        )
    }
}
