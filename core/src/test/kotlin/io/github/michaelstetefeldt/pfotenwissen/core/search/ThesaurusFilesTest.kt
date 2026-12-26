package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The synonym groups of the packs in the repository, checked with the rules of the search, which `validate.py` does not
 * know (stop words, stems): every term is one or two words to search for, and every group finds something in the
 * articles of its pack. PackValidator only checks the structure.
 */
class ThesaurusFilesTest {

    private val contentDir: File? = System.getProperty("pfotenwissen.contentDir")?.let(::File)?.takeIf { File(it, "index.json").exists() }

    @Test
    fun `every group of the packs is usable and finds something in the articles of its pack`() {
        val dir = contentDir ?: return
        val packs = ContentJson.parseIndex(File(dir, "index.json").readText()).packs.map { ContentJson.parsePack(File(dir, it.file).readText()) }
        assertTrue(packs.isNotEmpty())
        val problems = packs.flatMap { pack -> problems(pack).map { "${pack.id}: $it" } }
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))
    }

    @Test
    fun `the check finds unusable terms and dead groups`() {
        val pack = pack(
            listOf(
                article("tail", "Die Rute lesen", "Wedeln mit der Rute heißt nicht immer Freude."),
                article("leash", "Leinenführigkeit", "Locker gehen lernt dein Hund in kleinen Schritten."),
                article("young", "Junge Hunde", "In der Lernphase übt er jeden Tag ein wenig."),
            ),
            listOf(
                SynonymGroup(listOf("Rute", "Schwanz")),
                SynonymGroup(listOf("zieht an der Leine", "Leinenführigkeit")),
                SynonymGroup(listOf("Reh", "Hase"), to = listOf("Wild")),
                SynonymGroup(listOf("Leine an der lockeren Leine im Park", "der", "Rute")),
                SynonymGroup(listOf("Zebra", "Giraffe")),
                SynonymGroup(listOf("zieht an der Leine", "geht an der lockeren Leine")),
                SynonymGroup(listOf("Rute"), to = listOf("Schwanz wedeln")),
                // "Hase" only as letters inside "Lernphase": no word of the articles.
                SynonymGroup(listOf("Kaninchen", "Hase")),
            ),
        )
        assertEquals(
            listOf(
                "Gruppe 3 (Reh, Hase → Wild): kein Ziel kommt in einem Artikel des Pakets vor",
                "Gruppe 4: „Leine an der lockeren Leine im Park“ hat 3 Inhaltswörter (erlaubt 1–2)",
                "Gruppe 4: „der“ hat 0 Inhaltswörter (erlaubt 1–2)",
                "Gruppe 5 (Zebra, Giraffe): kein Ziel kommt in einem Artikel des Pakets vor",
                "Gruppe 6: „geht an der lockeren Leine“ hat 3 Inhaltswörter (erlaubt 1–2)",
                "Gruppe 6 (zieht an der Leine, geht an der lockeren Leine): kein Ziel kommt in einem Artikel des Pakets vor",
                "Gruppe 7: „Schwanz wedeln“ in „to“ hat 2 Wörter, gefunden werden nur Einwort-Begriffe",
                "Gruppe 7 (Rute → Schwanz wedeln): kein Ziel kommt in einem Artikel des Pakets vor",
                "Gruppe 8 (Kaninchen, Hase): kein Ziel kommt in einem Artikel des Pakets vor",
            ),
            problems(pack),
        )
    }

    /**
     * What is wrong with the groups of [pack]: terms that are not one or two words to search for (1–2 "Inhaltswörter"),
     * two-word terms in "to", which can never be found, and groups none of whose targets (what a query word finds through
     * the group: its one-word terms, or those in "to") occurs in an article of the pack.
     */
    private fun problems(pack: ContentPack): List<String> {
        if (pack.synonyms.isEmpty()) return emptyList()
        val index = ArticleSearchIndex.build(pack.articles.map { SearchableArticle(it.id, it.title, it.teaser, it.body()) })
        val out = ArrayList<String>()
        pack.synonyms.forEachIndexed { k, group ->
            val name = "Gruppe ${k + 1}"
            for (term in group.terms + group.to) {
                val words = SearchText.queryWords(term).size
                if (words !in 1..2) out += "$name: „$term“ hat $words Inhaltswörter (erlaubt 1–2)"
            }
            for (term in group.to) {
                if (SearchText.queryWords(term).size == 2) out += "$name: „$term“ in „to“ hat 2 Wörter, gefunden werden nur Einwort-Begriffe"
            }
            val targets = (group.to.ifEmpty { group.terms }).filter { SearchText.queryWords(it).size == 1 }
            if (targets.none(index::finds)) {
                val label = group.terms.joinToString() + if (group.to.isEmpty()) "" else " → " + group.to.joinToString()
                out += "$name ($label): kein Ziel kommt in einem Artikel des Pakets vor"
            }
        }
        return out
    }

    private fun article(id: String, title: String, text: String) =
        PackArticle(id = id, category = "c", title = title, teaser = "", sections = listOf(ArticleSection("Worum es geht", text)))

    /** A pack of format 1 like every official one: synonym groups are an optional field of it. */
    private fun pack(articles: List<PackArticle>, synonyms: List<SynonymGroup>) = ContentPack(
        id = "test", version = 1, title = "Test", description = "", language = "de", topic = PackTopic("t", "T"),
        articles = articles, synonyms = synonyms,
    )
}
