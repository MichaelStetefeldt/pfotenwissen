package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchTextTest {

    @Test
    fun `umlauts and their spellings without the umlaut key are the same`() {
        assertEquals("ruckruf", SearchText.normalize("Rückruf"))
        assertEquals("ruckruf", SearchText.normalize("Rueckruf"))
        assertEquals("ruckruf", SearchText.normalize("RÜCKRUF"))
        assertEquals("grosse", SearchText.normalize("Größe"))
        assertEquals("grosse", SearchText.normalize("Groesse"))
        assertEquals("arger", SearchText.normalize("Ärger"))
        assertEquals("arger", SearchText.normalize("Aerger"))
        assertEquals("fuss", SearchText.normalize("Fuß"))
        assertEquals("fuss", SearchText.normalize("FUSS"))
        assertEquals("cafe", SearchText.normalize("Café"))
        // A decomposed "ä" (a plus combining mark) is the same as the precomposed one.
        assertEquals(SearchText.normalize("Geräusch"), SearchText.normalize("Gera\u0308usch"))
    }

    @Test
    fun `words are split at hyphens and punctuation and keep their place in the original text`() {
        val text = "Würge- und Stachelhalsband, Halsband-Training: 14. Woche!"
        val tokens = SearchText.tokens(text)
        assertEquals(listOf("wurge", "und", "stachelhalsband", "halsband", "training", "14", "woche"), tokens.map { it.word })
        for (token in tokens) assertEquals(token.word, SearchText.normalize(text.substring(token.start, token.end)))
        assertEquals("Würge", text.substring(tokens[0].start, tokens[0].end))
    }

    @Test
    fun `positions stay in the original text where normalizing changes the length`() {
        val text = "Die Großstadt, die Rueckseite"
        val (gross, back) = SearchText.tokens(text).let { it[1] to it[3] }
        assertEquals("Großstadt", text.substring(gross.start, gross.end))
        assertEquals("grossstadt", gross.word, "ß becomes two letters")
        assertEquals("Rueckseite", text.substring(back.start, back.end))
        assertEquals("ruckseite", back.word, "ue becomes one letter")
        val offsets = SearchText.normalizedOffsets(text, gross.start, gross.end)
        assertEquals(gross.word.length, offsets.size)
        assertEquals(text.indexOf("stadt"), offsets[gross.word.indexOf("stadt")])
        val backOffsets = SearchText.normalizedOffsets(text, back.start, back.end)
        assertEquals(back.word.length, backOffsets.size)
        assertEquals(text.indexOf("seite"), backOffsets[back.word.indexOf("seite")])
    }

    @Test
    fun `au, eu and äu stay diphthongs`() {
        assertEquals("kauen feuer bauer neue", SearchText.normalize("Kauen Feuer Bauer neue"))
        assertEquals("bauerin", SearchText.normalize("Bäuerin"))
        assertEquals(SearchText.stem("kauen"), SearchText.stem("kaue"))
        // Also with a decomposed "ä", whose combining mark stands between the vowel and the "u".
        assertEquals("bauerin", SearchText.normalize("Ba\u0308uerin"))
        assertEquals(SearchText.normalize("Säue"), SearchText.normalize("Sa\u0308ue"))
    }

    @Test
    fun `a light stem cuts one common ending`() {
        val stems = mapOf(
            "welpe" to "welp", "welpen" to "welp", "zieht" to "zieh", "ziehen" to "zieh", "ziehst" to "zieh",
            "kindern" to "kind", "kinder" to "kind", "hundes" to "hund", "hunde" to "hund", "leckerlis" to "leckerli",
            "beisst" to "beiss", "beissen" to "beiss", "gewitter" to "gewitt", "gewittern" to "gewitt", "lernst" to "lern",
        )
        for ((word, stem) in stems) assertEquals(stem, SearchText.stem(word), word)
    }

    @Test
    fun `stems keep at least four letters and never become a different word`() {
        // Too short to cut anything.
        for (word in listOf("hund", "ruhe", "isst", "jagt", "kurs")) assertEquals(word, SearchText.stem(word))
        // "Angst" and "Stress": the endings belong to the word.
        assertEquals("angst", SearchText.stem("angst"))
        assertEquals("stress", SearchText.stem("stress"))
        // "Nacht" is not "nach", "Licht" is not the ending "-lich".
        assertEquals("nacht", SearchText.stem("nacht"))
        assertEquals("nacht", SearchText.stem("nachts"))
        assertEquals("licht", SearchText.stem("licht"))
    }

    @Test
    fun `filler words of a spoken question do not count`() {
        assertEquals(listOf("hund", "zieht", "leine"), SearchText.queryWords("Mein Hund zieht an der Leine, was kann ich tun?"))
        assertEquals(listOf("beisst", "welpe"), SearchText.queryWords("Warum beißt mein Welpe?"))
        assertEquals(listOf("angst", "silvester"), SearchText.queryWords("Was hilft gegen die Angst vor Silvester?"))
    }

    @Test
    fun `empty, too short or only filler words means nothing to search for`() {
        for (query in listOf("", "   ", "a", "a b", "?!", "was kann ich tun", "Wie macht man das?")) {
            assertTrue(SearchText.queryWords(query).isEmpty(), query)
            assertFalse(SearchText.hasSearchableWords(query), query)
        }
        assertTrue(SearchText.hasSearchableWords("le"), "two letters are enough")
    }

    @Test
    fun `each stem is searched once`() {
        assertEquals(listOf("welpe"), SearchText.queryWords("Welpe Welpen WELPE"))
    }

    @Test
    fun `a long spoken question keeps its end`() {
        // 274 characters from the speech input; the actual problem comes after 20 other words.
        val question = "Hallo, wir haben seit drei Monaten einen Labrador Mischling aus dem Tierschutz, er ist zwei Jahre alt, " +
            "sehr lieb zu Kindern und Katzen, frisst gut und schläft viel, nur beim Gassi gehen am Abend im Park, " +
            "wenn ein anderer Rüde kommt, dann bellt er laut und zieht an der Leine"
        assertTrue(question.length <= SearchText.MAX_QUERY_CHARS, "${question.length} characters")
        val words = SearchText.queryWords(question)
        assertTrue(words.containsAll(listOf("bellt", "zieht", "leine")), words.toString())
        assertEquals("leine", words.last())
    }

    @Test
    fun `of more words than are searched for, the start and the end remain`() {
        val many = (1..60).map { "w$it" }
        val tail = SearchText.MAX_QUERY_WORDS - SearchText.HEAD_WORDS
        assertEquals(many.take(SearchText.HEAD_WORDS) + many.takeLast(tail), SearchText.queryWords(many.joinToString(" ")))
        // The first word after the left-out middle does not follow "w10": the two are no word written apart.
        val follows = SearchText.queryTerms(many.joinToString(" ")).map { it.follows }
        assertEquals(listOf(false) + List(SearchText.HEAD_WORDS - 1) { true } + false + List(tail - 1) { true }, follows)
        // A word of the middle that comes again at the end is kept there.
        val middle = many[SearchText.HEAD_WORDS]
        val again = many + middle
        assertEquals(many.take(SearchText.HEAD_WORDS) + many.takeLast(tail - 1) + middle, SearchText.queryWords(again.joinToString(" ")))
    }

    /** The different stems of the content words of [text], in their order: what the search would look for without a limit. */
    private fun allStems(text: String): List<String> = SearchText.tokens(text).map { it.word }
        .filter { it.length >= SearchText.MIN_WORD && !SearchText.isStopword(it) }
        .map(SearchText::stem)
        .distinct()

    @Test
    fun `a long list that fills the field is searched as a whole`() {
        // 36 different words in 289 characters, as many as the longest of the measured lists (see MAX_QUERY_WORDS).
        val list = "Füttere Huhn, Rind, Lamm, Pute, Ente, Fisch, Reis, Hirse, Kartoffel, Möhre, Kürbis, Apfel, Quark, Ei, Öl, " +
            "dazu Käse, Wurst, Leber, Pansen, Ohren, Hufe, Kauwurzel, Strauß, Pferd. Er hat Durchfall, Blähungen, Juckreiz, " +
            "Schuppen, kratzt, leckt Pfoten, frisst Gras, ist schlapp. Was fehlt ihm?"
        assertTrue(list.length <= SearchText.MAX_QUERY_CHARS, "${list.length} characters")
        val stems = allStems(list)
        assertEquals(36, stems.size)
        assertEquals(stems, SearchText.queryTerms(list).map { it.stem })
    }

    @Test
    fun `of a list of more short words than are searched for, only the middle is left out`() {
        // 43 different words in 296 characters; the first ten and the last 30 remain.
        val list = "Welpe, 11 Wo., Rüde, Labbi. Beißt Hände, Füße, Ärmel, Hose, Kabel, Sofa, Teppich, Tür, Schuhe, Socken, " +
            "Leine, frisst Gras, Erde, Laub, Mist, Steine, Kot, pinkelt Flur, Bad, Bett, jault nachts, schläft kaum, bellt " +
            "Kinder an, springt hoch, zwickt Oma, klaut Brot, jagt Kater, hasst Box. Was zuerst?"
        assertTrue(list.length <= SearchText.MAX_QUERY_CHARS, "${list.length} characters")
        val stems = allStems(list)
        assertEquals(43, stems.size)
        assertEquals(stems - listOf("sofa", "teppich", "tur"), SearchText.queryTerms(list).map { it.stem })
        val words = SearchText.queryWords(list)
        assertEquals(listOf("welpe", "11", "rude", "labbi", "beisst"), words.take(5))
        // „zuerst“ becomes „zurst“ (ue as for ü), in the articles just the same.
        assertEquals(listOf("hasst", "box", "zurst"), words.takeLast(3))
    }

    @Test
    fun `a question beyond the limit is cut after its last whole word`() {
        // 321 characters from the speech input; character 300 stands inside "gegen".
        val spoken = "Wir gehen jeden Morgen im Wald spazieren und unser Jagdhund Mix hat schon zweimal eine Wildspur aufgenommen " +
            "und war eine halbe Stunde verschwunden, ich habe Angst, dass er irgendwann überfahren wird, und seit zwei Wochen " +
            "pöbelt er außerdem jeden Rüden an, wenn er an der Leine ist, was mache ich gegen dieses Leinenpöbeln"
        assertTrue(spoken[SearchText.MAX_QUERY_CHARS - 1].isLetter() && spoken[SearchText.MAX_QUERY_CHARS].isLetter())
        assertEquals(spoken.substringBefore(" gegen dieses"), SearchText.cutQuery(spoken))
        // No "gege", which would find "gegenüber" or "Gegenteil".
        assertEquals("leine", SearchText.queryWords(spoken).last())
        assertEquals("Leine", SearchText.cutQuery("Leine"))
        val full = "Leine ".repeat(SearchText.MAX_QUERY_CHARS / 6)
        assertEquals(full.trimEnd(), SearchText.cutQuery(full + "Leine"), "the limit falls between two words")
        assertEquals("a".repeat(SearchText.MAX_QUERY_CHARS), SearchText.cutQuery("a".repeat(400)), "one word longer than the limit")
    }

    @Test
    fun `a word that ends right at the limit is kept, a query of exactly that length is not cut`() {
        // "Hund " 59 times is 295 characters, so "Leine" ends exactly at the limit and a space follows it.
        val atLimit = "Hund ".repeat(59) + "Leine"
        assertEquals(SearchText.MAX_QUERY_CHARS, atLimit.length)
        assertEquals(atLimit, SearchText.cutQuery("$atLimit bellt"))
        assertEquals(listOf("hund", "leine"), SearchText.queryWords("$atLimit bellt"))
        assertEquals(atLimit, SearchText.cutQuery(atLimit))
    }

    @Test
    fun `a first word that comes again at the end takes no place in the end part`() {
        // The 43-word list from above, ending in "Welpe?" instead of "Was zuerst?": 42 different words, the last one a
        // repeat of the first. The repeat must not push "Tür" out of the end part.
        val list = "Welpe, 11 Wo., Rüde, Labbi. Beißt Hände, Füße, Ärmel, Hose, Kabel, Sofa, Teppich, Tür, Schuhe, Socken, " +
            "Leine, frisst Gras, Erde, Laub, Mist, Steine, Kot, pinkelt Flur, Bad, Bett, jault nachts, schläft kaum, bellt " +
            "Kinder an, springt hoch, zwickt Oma, klaut Brot, jagt Kater, hasst Box. Welpe?"
        val stems = allStems(list)
        assertEquals(42, stems.size)
        val searched = SearchText.queryTerms(list).map { it.stem }
        assertEquals(SearchText.MAX_QUERY_WORDS, searched.size)
        assertEquals(stems - listOf("sofa", "teppich"), searched)
    }

    @Test
    fun `stop words are compared in normalized form`() {
        assertContentEquals(emptyList(), SearchText.queryWords("für über können"))
        assertContentEquals(emptyList(), SearchText.queryWords("fuer ueber koennen"))
    }

    @Test
    fun `filler words of spoken questions do not count, signal words do`() {
        assertEquals(listOf("brauch", "klicker", "geht", "wort"), SearchText.queryWords("brauch ich so nen Klicker oder geht das auch einfach mit nem Wort"))
        assertEquals(listOf("bellt"), SearchText.queryWords("der bellt ständig"))
        assertEquals(listOf("kontingenz", "kontiguitat"), SearchText.queryWords("Kontingenz vs. Kontiguität"))
        for (signal in listOf("Aus", "Hier", "Los", "Sitz")) assertEquals(listOf(SearchText.normalize(signal)), SearchText.queryWords(signal))
        // Filler words do not block stems the way function words do: "Seite" keeps its stem although "seit" is a filler.
        assertEquals(SearchText.stem("seiten"), SearchText.stem("seite"))
        assertTrue(SearchText.queryWords("ok, quasi sozusagen nämlich ein bisschen, gell").isEmpty())
        // The wo-words are filler words like the da-words.
        assertEquals(listOf("erkenne", "hund", "schmerzen"), SearchText.queryWords("Woran erkenne ich, dass mein Hund Schmerzen hat?"))
        assertEquals(listOf("achten"), SearchText.queryWords("Worauf muss ich achten, wofür und wozu, womit, wovor?"))
    }

    @Test
    fun `halt, eben and genau are filler words next to others, but searched for alone`() {
        assertEquals(listOf("bellt"), SearchText.queryWords("der bellt halt eben ständig"))
        assertEquals(listOf("hund", "zieht", "leine"), SearchText.queryWords("Mein Hund zieht halt immer an der Leine"))
        assertEquals(listOf("mude"), SearchText.queryWords("Der ist halt wohl voll müde"))
        assertEquals(listOf("leckerlis"), SearchText.queryWords("Genau, ein paar Leckerlis"))
        for (word in listOf("Halt", "eben", "genau")) assertEquals(listOf(SearchText.normalize(word)), SearchText.queryWords(word))
        assertEquals(listOf("halt", "genau"), SearchText.queryWords("Halt genau"), "only filler words: all of them count")
    }

    @Test
    fun `wohl next to a form of fühlen is the point of the question`() {
        assertEquals(listOf("fuhlt", "hund", "wohl"), SearchText.queryWords("Fühlt sich mein Hund wohl?"))
        assertEquals(listOf("hund", "wohl", "gefuhlt"), SearchText.queryWords("Hat sich der Hund wohl gefühlt?"))
        // Elsewhere it means "probably", also next to "Gefühle".
        assertEquals(listOf("hund", "gestresst"), SearchText.queryWords("Mein Hund ist wohl gestresst"))
        assertEquals(listOf("hund", "gefuhle"), SearchText.queryWords("Hat mein Hund wohl Gefühle?"))
    }

    @Test
    fun `words written apart are joined only across a space or a hyphen`() {
        fun follows(query: String) = SearchText.queryTerms(query).map { it.follows }
        assertEquals(listOf(false, true), follows("Maul Korb"))
        assertEquals(listOf(false, true), follows("Maul-Korb"))
        assertEquals(listOf(false, false), follows("Futter, verteidigen"))
        assertEquals(listOf(false, false), follows("Futter. Verteidigen"))
        assertEquals(listOf(false, false), follows("Maul halt Korb"), "a left-out filler word stands in between")
    }

    @Test
    fun `a separable verb has a second infinitive with zu`() {
        assertEquals("beizubringen", SearchText.zuInfinitive("beibringen"))
        assertEquals("hergeben", SearchText.zuInfinitive("herzugeben"))
        assertEquals("anzufangen", SearchText.zuInfinitive("anfangen"))
        assertEquals("zuruckzuholen", SearchText.zuInfinitive(SearchText.normalize("zurückholen")))
        for (word in listOf("bedeuten", "einen", "antwort", "anzug")) assertEquals(null, SearchText.zuInfinitive(word), word)
    }

    private fun forms(word: String) = SearchText.wordForms(SearchText.normalize(word))

    @Test
    fun `strong verbs with e and i are one verb`() {
        assertEquals(listOf("fressen"), forms("frisst"))
        assertEquals(listOf("frisst"), forms("fressen"))
        assertEquals(listOf("fressen"), forms("friss"))
        assertTrue("geben" in forms("gibt"))
        assertTrue("sehen" in forms("sieht"))
        assertTrue("nehmen" in forms("nimmt"))
        assertTrue("essen" in forms("isst"))
        assertTrue("vergessen" in forms("vergisst"))
        assertTrue("werfen" in forms("wirft"))
        assertTrue("treten" in forms("tritt"))
        assertTrue("sprechen" in forms("Spricht"))
        assertTrue("empfehlen" in forms("empfiehlt"))
        // With a prefix in front, both ways.
        assertTrue("unterbrechen" in forms("unterbricht"))
        assertTrue("unterbricht" in forms("unterbrechen"))
        assertTrue("hergeben" in forms("hergibt"))
        assertTrue("aufnehmen" in forms("aufnimmt"))
        assertTrue("aussehen" in forms("aussieht"))
        assertTrue("erbrechen" in forms("erbricht"))
        // Each form has a stem of its own, none the stem of the word.
        for (word in listOf("frisst", "gibt", "sieht", "unterbricht", "geben", "nimm")) {
            val stems = (forms(word) + SearchText.normalize(word)).map(SearchText::stem)
            assertEquals(stems.toSet().size, stems.size, word)
        }
    }

    @Test
    fun `forms come from a fixed list of verbs, not from a rule for vowels`() {
        for (word in listOf("riecht", "riechen", "liegt", "liegen", "sitzt", "sitzen", "recht", "legt", "setzt", "kriecht", "hund", "leine", "zieht")) {
            assertEquals(emptyList(), forms(word), word)
        }
        assertEquals(emptyList(), forms("vermisst"), "„vermissen“, not „vermessen“")
        assertEquals(emptyList(), forms("gefressen"), "a participle keeps its e")
        assertEquals(emptyList(), forms("hilft"), "a function word, and „hilf“ would find „Hilfe“")
        assertEquals(emptyList(), forms("Absicht"), "no verb after the prefix")
    }

    @Test
    fun `riecht finds no Recht, liegt no legen, sitzt no setzen`() {
        fun article(id: String, title: String, text: String) =
            SearchableArticle(id, title, "", ArticleBody(sections = listOf(ArticleSection("Worum es geht", text))))
        val search = ArticleSearchIndex.build(
            listOf(
                article("law", "Recht und Gesetz", "Das Recht gilt für jeden Halter."),
                article("lie", "Die Decke", "Leg die Decke hin, dann kann er sich legen."),
                article("sit", "Ruhig bleiben", "Setzen lernt er schnell, wenn er sich setzt."),
                article("nose", "Die Nase", "Er riecht, liegt und sitzt gern im Garten."),
            ),
        )
        fun ids(query: String) = search.search(query).hits.map { it.articleId }
        assertEquals(listOf("nose"), ids("riecht"))
        assertEquals(listOf("nose"), ids("liegt"))
        assertEquals(listOf("nose"), ids("sitzt"))
        // Without the word in the articles, nothing, not the neighbours with e.
        val other = ArticleSearchIndex.build(
            listOf(article("law", "Recht und Gesetz", "Das Recht gilt."), article("lie", "Die Decke", "Er soll sich legen."), article("sit", "Ruhig", "Er setzt sich.")),
        )
        for (query in listOf("riecht", "liegt", "sitzt")) assertTrue(other.search(query).hits.isEmpty(), query)
    }

    @Test
    fun `a particle at the end of a clause goes with the words in front of it`() {
        fun verbs(query: String) = SearchText.separableVerbs(query)
        assertEquals(listOf(SeparableVerb("an", listOf("hund", "springt", "besuch"))), verbs("Mein Hund springt jeden Besuch an"))
        assertEquals(listOf(SeparableVerb("an", listOf("hund", "springt", "besuch"))), verbs("Mein Hund springt jeden Besuch an!"))
        // "gibt" is a function word, but a verb: it can make "hergibt".
        assertEquals(listOf(SeparableVerb("her", listOf("gibt", "ball"))), verbs("Er gibt den Ball nicht her."))
        assertEquals(listOf(SeparableVerb("los", listOf("lass"))), verbs("Lass los"))
        // A comma, a conjunction (also without the comma) or the end of a sentence ends the clause.
        assertEquals(listOf(SeparableVerb("an", listOf("springt", "besuch"))), verbs("Er springt Besuch an, wenn es klingelt"))
        assertEquals(listOf(SeparableVerb("an", listOf("springt", "besuch"))), verbs("Er springt Besuch an wenn es klingelt"))
        assertEquals(listOf(SeparableVerb("an", listOf("bellt"))), verbs("Er springt hoch und bellt jeden an"))
        assertEquals(listOf(SeparableVerb("an", listOf("besuch", "kommt"))), verbs("Er springt. Der Besuch kommt an."))
        assertEquals(
            listOf(SeparableVerb("weg", listOf("lauft")), SeparableVerb("zuruck", listOf("kommt"))),
            verbs("Er läuft weg und kommt nicht zurück"),
        )
    }

    @Test
    fun `a particle in the middle of a sentence or alone makes no verb`() {
        for (query in listOf("Er bellt an der Tür", "Er wartet an der Tür und bellt", "an", "An!", "Hund an der Leine", "an der Tür, dann bellt er")) {
            assertEquals(emptyList(), SearchText.separableVerbs(query), query)
        }
        assertTrue(SearchText.isParticle("an"))
        assertTrue(SearchText.isParticle(SearchText.normalize("zurück")))
        assertFalse(SearchText.isParticle("leine"))
    }

    @Test
    fun `query words know their place among the words without filler words`() {
        val terms = SearchText.queryTerms("Mein Hund lässt den Ball nicht los, Hund!")
        assertEquals(listOf("hund", "lasst", "ball", "los"), terms.map { it.word })
        assertEquals(listOf(0, 1, 2, 3), terms.map { it.position })
        // A repeated word keeps its place, so the words after it do not move closer.
        val repeated = SearchText.queryTerms("Leine Hund Leine zieht")
        assertEquals(listOf("leine", "hund", "zieht"), repeated.map { it.word })
        assertEquals(listOf(0, 1, 3), repeated.map { it.position })
    }
}
