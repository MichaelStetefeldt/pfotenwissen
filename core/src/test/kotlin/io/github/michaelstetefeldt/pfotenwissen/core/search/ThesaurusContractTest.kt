package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What the data layer relies on, however the thesaurus works inside: making one never throws, whatever the packs
 * bring, and without one the search stays exactly as it was.
 */
class ThesaurusContractTest {

    private fun article(id: String, title: String, text: String) =
        SearchableArticle(id, title, "", ArticleBody(sections = listOf(ArticleSection("Abschnitt", text))))

    private val articles = listOf(
        article("rute", "Die Rute lesen", "Eine hoch getragene Rute heißt nicht immer Freude."),
        article("leine", "Leinenführigkeit", "Locker an der Leine gehen lernt dein Hund in kleinen Schritten."),
        article("welpe", "Der erste Tag mit dem Welpen", "Ruhe, ein fester Schlafplatz und kurze Ausflüge."),
    )

    @Test
    fun `making a thesaurus never throws`() {
        val broken = listOf(
            SynonymGroup(emptyList()),
            SynonymGroup(listOf("")),
            SynonymGroup(listOf("   ", "\u0000\u0001")),
            SynonymGroup(listOf("Rute")),
            SynonymGroup(emptyList(), to = listOf("Wild")),
            SynonymGroup(listOf("Rute", "rute", "RUTE", "Rüte")),
            SynonymGroup(listOf("der", "die", "das")),
            SynonymGroup(listOf("a", "b")),
            SynonymGroup(listOf("Schwanz", "Rute"), to = listOf("Schwanz")),
            SynonymGroup(listOf("x".repeat(100_000), "🐕 🐾")),
            SynonymGroup(listOf("zieht an der Leine", "Leinenziehen an der lockeren Leine im Park")),
            SynonymGroup(listOf("1", "2", "-", "–", "…")),
        )
        val many = List(5_000) { SynonymGroup(listOf("wort$it", "begriff$it")) }
        for (groups in listOf(emptyList(), broken, many, broken + many)) {
            val index = ArticleSearchIndex.build(articles, Thesaurus.of(groups))
            for (query in listOf("Rute", "Schwanz", "zieht an der Leine", "", "der die das", "x".repeat(300))) {
                assertTrue(index.search(query).hits.size <= articles.size, query)
            }
        }
    }

    @Test
    fun `without a thesaurus the search is what it was`() {
        val plain = ArticleSearchIndex.build(articles)
        val empty = ArticleSearchIndex.build(articles, Thesaurus.EMPTY)
        val none = ArticleSearchIndex.build(articles, Thesaurus.of(emptyList()))
        for (query in listOf("Rute", "Leine", "Welpe Schlafplatz", "Hund", "")) {
            val expected = plain.search(query)
            assertEquals(expected, empty.search(query), query)
            assertEquals(expected, none.search(query), query)
            assertEquals(emptyList(), expected.alsoSearched, query)
        }
    }
}
