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
import kotlin.test.fail

/**
 * The synonym groups of the packs in the repository, checked with the rules of the search, which `validate.py` only
 * approximates (it knows no stop words and stems roughly): every term is one or two words to search for, and every
 * group finds something in the articles of its topic. PackValidator only checks the structure.
 *
 * The articles are those of every official pack of the topic, because that is what the app searches: one index over
 * the articles of all packs of a topic, with the groups of all of them (ArticleRepository.observeSearchIndex). All groups
 * come with the bundled pack (assemble.py), also those for words that only the articles of another pack have; without
 * that pack such a group finds nothing and changes nothing. Which groups depend on a pack that is not bundled is
 * printed. The same rule stands in content/SPEC.md ("Synonymgruppen für die Suche") and content/README.md; the three
 * change together.
 */
class ThesaurusFilesTest {

    private val contentDir: File = System.getProperty("pfotenwissen.contentDir")?.let(::File)?.takeIf { File(it, "index.json").isFile }
        ?: fail("pfotenwissen.contentDir ist nicht gesetzt oder ohne index.json (core/build.gradle.kts)")

    @Test
    fun `every group of the packs is usable and finds something in the articles of its topic`() {
        val entries = ContentJson.parseIndex(File(contentDir, "index.json").readText()).packs
        val packs = entries.map { ContentJson.parsePack(File(contentDir, it.file).readText()) }
        assertTrue(packs.isNotEmpty(), "content/index.json listet keine Pakete")
        assertTrue(packs.any { it.synonyms.isNotEmpty() }, "Die offiziellen Pakete bringen keine Synonymgruppen mit.")
        val problems = problemsByTopic(packs)
        assertTrue(problems.isEmpty(), problems.joinToString("\n"))

        // A report, no error: groups that find nothing in the bundled packs alone (the app on a fresh install).
        val bundled = entries.filter { it.bundled }.map { it.id }.toSet()
        for ((topic, ofTopic) in packs.groupBy { it.topic.id }) {
            val onlyBundled = index(ofTopic.filter { it.id in bundled }.flatMap { it.articles })
            val waiting = ofTopic.flatMap { pack ->
                pack.synonyms.withIndex().filter { (_, group) -> targets(group).none(onlyBundled::finds) }.map { (k, group) -> "${pack.id}: ${describe(k, group)}" }
            }
            println("Synonymgruppen $topic: ${ofTopic.sumOf { it.synonyms.size }}, davon ${waiting.size} nur mit nicht mitgelieferten Paketen wirksam.")
            waiting.forEach { println("  $it") }
        }
    }

    @Test
    fun `the check finds unusable terms and dead groups`() {
        val articles = listOf(
            article("tail", "Die Rute lesen", "Wedeln mit der Rute heißt nicht immer Freude."),
            article("leash", "Leinenführigkeit", "Locker gehen lernt dein Hund in kleinen Schritten."),
            article("young", "Junge Hunde", "In der Lernphase übt er jeden Tag ein wenig."),
        )
        val groups = listOf(
            SynonymGroup(listOf("Rute", "Schwanz")),
            SynonymGroup(listOf("zieht an der Leine", "Leinenführigkeit")),
            SynonymGroup(listOf("Reh", "Hase"), to = listOf("Wild")),
            SynonymGroup(listOf("Leine an der lockeren Leine im Park", "der", "Rute")),
            SynonymGroup(listOf("Zebra", "Giraffe")),
            SynonymGroup(listOf("zieht an der Leine", "geht an der lockeren Leine")),
            SynonymGroup(listOf("Rute"), to = listOf("Schwanz wedeln")),
            // "Hase" only as letters inside "Lernphase": no word of the articles.
            SynonymGroup(listOf("Kaninchen", "Hase")),
            SynonymGroup(listOf("Rute", LONG)),
        )
        assertEquals(
            listOf(
                "Gruppe 3 (Reh, Hase → Wild): kein Ziel kommt in einem Artikel des Themas vor",
                "Gruppe 4: „Leine an der lockeren Leine im Park“ hat 3 Inhaltswörter (erlaubt 1–2)",
                "Gruppe 4: „der“ hat 0 Inhaltswörter (erlaubt 1–2)",
                "Gruppe 5 (Zebra, Giraffe): kein Ziel kommt in einem Artikel des Themas vor",
                "Gruppe 6: „geht an der lockeren Leine“ hat 3 Inhaltswörter (erlaubt 1–2)",
                "Gruppe 6 (zieht an der Leine, geht an der lockeren Leine): kein Ziel kommt in einem Artikel des Themas vor",
                "Gruppe 7: „Schwanz wedeln“ in „to“ hat 2 Wörter, gefunden werden nur Einwort-Begriffe",
                "Gruppe 7 (Rute → Schwanz wedeln): kein Ziel kommt in einem Artikel des Themas vor",
                "Gruppe 8 (Kaninchen, Hase): kein Ziel kommt in einem Artikel des Themas vor",
                "Gruppe 9: „$LONG“ hat ${LONG.length} Zeichen, die Suche nimmt höchstens ${Thesaurus.MAX_TERM_LENGTH}",
            ),
            problems(groups, index(articles)),
        )
    }

    @Test
    fun `a group counts the articles of every pack of its topic and of no other topic`() {
        val bundled = pack(
            "base",
            "hund",
            listOf(article("tail", "Die Rute lesen", "Wedeln mit der Rute heißt nicht immer Freude.")),
            listOf(SynonymGroup(listOf("Rudelführer", "Leitwolf"), to = listOf("Alpha")), SynonymGroup(listOf("Zebra", "Giraffe"))),
        )
        val more = pack("more", "hund", listOf(article("alpha", "Rudel und Alpha", "Die Idee vom Alpha im Rudel ist alt.")), emptyList())
        val other = pack("zoo", "zoo", listOf(article("zoo", "Im Zoo", "Ein Zebra steht neben der Giraffe.")), emptyList())
        assertEquals(
            listOf("base: Gruppe 2 (Zebra, Giraffe): kein Ziel kommt in einem Artikel des Themas vor"),
            problemsByTopic(listOf(bundled, more, other)),
        )
        assertEquals(
            listOf(
                "base: Gruppe 1 (Rudelführer, Leitwolf → Alpha): kein Ziel kommt in einem Artikel des Themas vor",
                "base: Gruppe 2 (Zebra, Giraffe): kein Ziel kommt in einem Artikel des Themas vor",
            ),
            problemsByTopic(listOf(bundled, other)),
        )
    }

    /** What is wrong with the groups of [packs], each group checked against the articles of all packs of its topic. */
    private fun problemsByTopic(packs: List<ContentPack>): List<String> = packs.groupBy { it.topic.id }.values.flatMap { ofTopic ->
        val index = index(ofTopic.flatMap { it.articles })
        ofTopic.flatMap { pack -> problems(pack.synonyms, index).map { "${pack.id}: $it" } }
    }

    /**
     * What is wrong with [groups] for the articles of [index]: terms that are not one or two words to search for (1–2
     * "Inhaltswörter") or too long for the search, two-word terms in "to", which can never be found, and groups none of
     * whose targets ([targets]) occurs in an article.
     */
    private fun problems(groups: List<SynonymGroup>, index: ArticleSearchIndex): List<String> {
        val out = ArrayList<String>()
        groups.forEachIndexed { k, group ->
            val name = "Gruppe ${k + 1}"
            for (term in group.terms + group.to) {
                val words = SearchText.queryWords(term).size
                if (words !in 1..2) out += "$name: „$term“ hat $words Inhaltswörter (erlaubt 1–2)"
                if (term.length > Thesaurus.MAX_TERM_LENGTH) out += "$name: „$term“ hat ${term.length} Zeichen, die Suche nimmt höchstens ${Thesaurus.MAX_TERM_LENGTH}"
            }
            for (term in group.to) {
                if (SearchText.queryWords(term).size == 2) out += "$name: „$term“ in „to“ hat 2 Wörter, gefunden werden nur Einwort-Begriffe"
            }
            if (targets(group).none(index::finds)) out += "${describe(k, group)}: kein Ziel kommt in einem Artikel des Themas vor"
        }
        return out
    }

    /** What a query word finds through [group]: its one-word terms, or those in "to". */
    private fun targets(group: SynonymGroup): List<String> = group.to.ifEmpty { group.terms }.filter { SearchText.queryWords(it).size == 1 }

    /** "Gruppe 3 (Reh, Hase → Wild)": the number of [group] in its pack and its words. */
    private fun describe(k: Int, group: SynonymGroup): String =
        "Gruppe ${k + 1} (" + group.terms.joinToString() + (if (group.to.isEmpty()) "" else " → " + group.to.joinToString()) + ")"

    private fun index(articles: List<PackArticle>): ArticleSearchIndex =
        ArticleSearchIndex.build(articles.map { SearchableArticle(it.id, it.title, it.teaser, it.body()) })

    private fun article(id: String, title: String, text: String) =
        PackArticle(id = id, category = "c", title = title, teaser = "", sections = listOf(ArticleSection("Worum es geht", text)))

    /** A pack of format 1 like every official one: synonym groups are an optional field of it. */
    private fun pack(id: String, topic: String, articles: List<PackArticle>, synonyms: List<SynonymGroup>) = ContentPack(
        id = id, version = 1, title = id, description = "", language = "de", topic = PackTopic(topic, topic),
        articles = articles, synonyms = synonyms,
    )

    private companion object {
        /** One word, longer than the search reads a term. */
        val LONG = "Rutenwedeln".repeat(6)
    }
}
