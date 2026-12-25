package io.github.michaelstetefeldt.pfotenwissen.core.search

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
    fun `each stem is searched once and very long questions are cut`() {
        assertEquals(listOf("welpe"), SearchText.queryWords("Welpe Welpen WELPE"))
        val long = (1..30).joinToString(" ") { "Wort$it" }
        assertEquals(SearchText.MAX_QUERY_WORDS, SearchText.queryWords(long).size)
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
}
