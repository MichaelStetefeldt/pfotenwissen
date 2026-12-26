package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** How [Thesaurus.of] reads the groups of a pack: what each term leads to, and what it leaves out. */
class ThesaurusTest {

    private fun group(vararg terms: String, to: List<String> = emptyList()) = SynonymGroup(terms.toList(), to)

    private fun thesaurus(vararg groups: SynonymGroup) = Thesaurus.of(groups.toList())

    /** What a query word finds as well, as the pack writes it. */
    private fun Thesaurus.find(word: String): List<String> = synonyms(stemOf(word)).map { it.label }

    private fun stemOf(word: String) = SearchText.stem(SearchText.normalize(word))

    private fun Thesaurus.pairOf(first: String, second: String) = pair(stemOf(first), stemOf(second))

    @Test
    fun `terms are read like a query - umlauts, case and endings do not matter`() {
        val t = thesaurus(group("Rute", "Schwanz"), group("Hündin", "Weibchen"))
        assertEquals(listOf("Rute"), t.find("Schwanz"))
        assertEquals(listOf("Rute"), t.find("SCHWANZ"))
        assertEquals(listOf("Schwanz"), t.find("Rute"))
        assertEquals(listOf("Schwanz"), t.find("Ruten"), "the same stem")
        assertEquals(listOf("Weibchen"), t.find("Huendin"))
        assertEquals(listOf("Hündin"), t.find("weibchen"), "as the pack writes it")
        val synonym = t.synonyms(stemOf("Schwanz")).single()
        assertEquals("rute", synonym.word)
        assertEquals(SearchText.stem("rute"), synonym.stem)
    }

    @Test
    fun `filler words around a term do not count, its label stays as written`() {
        val t = thesaurus(group("die Rute", "der  Schwanz "))
        assertEquals(listOf("die Rute"), t.find("Schwanz"))
        assertEquals(listOf("der Schwanz"), t.find("Rute"), "trimmed, single spaces")
    }

    @Test
    fun `unusable terms and groups are left out`() {
        val t = thesaurus(
            group(),
            group("Rute"),
            group("", "   ", "der die das", "a", "?!"),
            group("Leine an der lockeren Leine im Park", "Spaziergang"),
            group("x".repeat(Thesaurus.MAX_TERM_LENGTH + 1), "Hund"),
            group("Schwanz", "Rute", "Wedeln"),
            group("Reh", to = listOf("der", "Wild und Jagd im Wald")),
        )
        assertEquals(listOf("Rute", "Wedeln"), t.find("Schwanz"))
        assertEquals(emptyList(), t.find("Spaziergang"), "three words are no term, so no partner is left")
        assertEquals(emptyList(), t.find("Hund"), "the other term is too long")
        assertEquals(emptyList(), t.find("Reh"), "nothing usable in „to“")
        assertTrue(thesaurus(group(), group("der", "die"), group("Rute")).isEmpty)
        assertTrue(Thesaurus.of(emptyList()).isEmpty)
        assertTrue(Thesaurus.EMPTY.isEmpty)
    }

    @Test
    fun `a term is found once per stem, as first written`() {
        val t = thesaurus(group("Schwanz", "Rute", "Ruten", "RUTE"), group("schwanz", "rute", "Wedeln"))
        assertEquals(listOf("Rute", "Wedeln"), t.find("Schwanz"))
    }

    @Test
    fun `groups add up, without chains from group to group`() {
        val t = thesaurus(group("Kacke", "Kot"), group("Kot", "Haufen"), group("Haufen", "Hügel"))
        assertEquals(listOf("Kot"), t.find("Kacke"))
        assertEquals(listOf("Kacke", "Haufen"), t.find("Kot"))
        assertEquals(listOf("Kot", "Hügel"), t.find("Haufen"))
        assertEquals(listOf("Haufen"), t.find("Hügel"))
    }

    @Test
    fun `with to the terms only lead there, not back and not to each other`() {
        val t = thesaurus(group("Reh", "Hase", to = listOf("Wild")))
        assertEquals(listOf("Wild"), t.find("Reh"))
        assertEquals(listOf("Wild"), t.find("Hasen"))
        assertEquals(emptyList(), t.find("Wild"))
        // A term that is also in "to" does not lead to itself.
        assertEquals(listOf("Schwanz"), thesaurus(group("Schwanz", "Rute", to = listOf("Schwanz"))).find("Rute"))
        assertEquals(emptyList(), thesaurus(group("Schwanz", "Rute", to = listOf("Schwanz"))).find("Schwanz"))
    }

    @Test
    fun `a two-word term is a key of both stems in either order, and finds the one-word terms`() {
        val t = thesaurus(group("zieht an der Leine", "Leinenführigkeit"))
        val forward = assertNotNull(t.pairOf("zieht", "Leine"))
        val backward = assertNotNull(t.pairOf("Leine", "ziehen"))
        assertEquals(listOf("Leinenführigkeit"), forward.synonyms.map { it.label })
        assertEquals(listOf("Leinenführigkeit"), backward.synonyms.map { it.label })
        assertFalse(forward.separable)
        // The two-word term is no word to find: it only stands for what a query says.
        assertEquals(emptyList(), t.find("Leinenführigkeit"))
        assertEquals(emptyList(), t.find("zieht"))
        assertNull(t.pairOf("zieht", "Leinenführigkeit"))
        assertFalse(t.isEmpty)
    }

    @Test
    fun `a two-word term with a particle is a separable verb`() {
        val t = thesaurus(group("lässt los", "hergeben", "tauschen"), group("kommt zurück", "Rückruf"))
        val letGo = assertNotNull(t.pairOf("lässt", "los"))
        assertTrue(letGo.separable)
        assertEquals(listOf("hergeben", "tauschen"), letGo.synonyms.map { it.label })
        assertTrue(assertNotNull(t.pairOf("zurück", "kommt")).separable)
        // Its one-word terms find each other as usual.
        assertEquals(listOf("tauschen"), t.find("hergeben"))
        // A target that is one of the two words is left out: the query has it already.
        assertNull(thesaurus(group("zieht an der Leine", "Leine")).pairOf("zieht", "Leine"))
    }

    @Test
    fun `one word finds a limited number of others, however many groups it is in`() {
        val t = Thesaurus.of(List(100) { SynonymGroup(listOf("Hund", "Wort$it")) })
        assertEquals(Thesaurus.MAX_SYNONYMS, t.find("Hund").size)
        assertEquals(listOf("Hund"), t.find("Wort99"))
    }

    @Test
    fun `a broken group is left out, the others stay`() {
        @Suppress("UNCHECKED_CAST")
        val broken = SynonymGroup(listOf("Rute", null) as List<String>)
        val t = Thesaurus.of(listOf(broken, group("Schwanz", "Rute")))
        assertEquals(listOf("Rute"), t.find("Schwanz"))
    }
}
