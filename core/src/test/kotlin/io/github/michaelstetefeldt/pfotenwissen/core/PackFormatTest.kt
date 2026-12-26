package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentCounts
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentIndex
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.DEFAULT_FORMAT
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.core.content.INDEX_FORMAT
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackExercise
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLinkEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import io.github.michaelstetefeldt.pfotenwissen.core.content.contentCounts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The pack format of 0.12: exercises, synonym groups and source links are new optional fields of format 1, which
 * apps before 0.12 pass over (variant A). Packs without them read as before, and so does every value of the packs in
 * content/.
 */
class PackFormatTest {

    private val step1 = ExerciseStep("s1", "Aus dem Sitzen locken", "Futter an die Nase, dann langsam am Boden nach vorn.", "Klappt 8 von 10 Mal")
    private val step2 = ExerciseStep("s2", "Schwerer machen", "Dauer, Abstand oder Ablenkung steigern, immer nur eins davon.")

    private val exercise = PackExercise(
        id = "hund-signale-ue-002",
        category = "signale",
        title = "Platz",
        goal = "Dein Hund legt sich auf „Platz“ hin, wo er gerade ist.",
        distinction = "„Platz“ heißt hinlegen, wo er ist. „Decke“ heißt zum Liegeplatz gehen.",
        steps = listOf(step1, step2),
        rules = listOf("Steht er auf, war die Hand zu schnell oder zu weit vorn."),
        alternatives = listOf("Einfangen: Belohnen, wenn er sich von selbst hinlegt. Braucht Geduld, kommt ohne Locken aus."),
        expectation = "Im Haus oft nach zwei bis drei Wochen; Liegenbleiben mit Ablenkung dauert Monate.",
        safety = listOf("Auf rutschfestem Boden üben, nur wenige Wiederholungen am Stück."),
        basis = "vor allem Praxiswissen",
        articles = listOf("hund-signale-ar-001"),
        sources = listOf("Muster (2017): Ein Titel – Zeitschrift"),
        tags = listOf("signale"),
    )

    private val oneWork = SourceLinkEntry("Muster (2017): Ein Titel – Zeitschrift", listOf(SourceLink("https://doi.org/10.1000/muster-2017")))
    private val twoWorks = SourceLinkEntry(
        "Amt (2026): Merkblatt; Beispiel (2001): Studie",
        listOf(SourceLink("https://www.example.org/merkblatt", "Amt 2026"), SourceLink("https://doi.org/10.1000/beispiel-2001", "Beispiel 2001")),
    )

    private val pack = ContentPack(
        id = "neu",
        version = 3,
        title = "Neu",
        topic = PackTopic("hund", "Hund"),
        categories = listOf(PackCategory("signale", "Signale")),
        questions = listOf(PackQuestion("q1", "signale", "Frage?", listOf("A", "B"), listOf(0), source = twoWorks.source)),
        articles = listOf(PackArticle("hund-signale-ar-001", "signale", "Signale", sections = listOf(ArticleSection("H", "T")), sources = listOf(oneWork.source))),
        exercises = listOf(exercise),
        synonyms = listOf(SynonymGroup(listOf("Rute", "Schwanz")), SynonymGroup(listOf("Reh", "Hase"), to = listOf("Wild"))),
        sourceLinks = listOf(oneWork, twoWorks),
    )

    @Test
    fun `without format a pack, an index entry and an index are format 1`() {
        assertEquals(1, DEFAULT_FORMAT)
        assertEquals(1, INDEX_FORMAT)
        val pack = ContentJson.parsePack("""{"id": "alt", "version": 1, "title": "Alt", "topic": {"id": "hund", "title": "Hund"}}""")
        assertEquals(1, pack.format)
        val index = ContentJson.parseIndex("""{"packs": [{"id": "alt", "topic": "hund", "title": "Alt", "version": 1, "file": "packs/alt.json"}]}""")
        assertEquals(1, index.format)
        assertEquals(1, index.packs.single().format)
        assertEquals(1, ContentIndex().format)
        assertEquals(1, IndexEntry("alt", "hund", "Alt", version = 1, file = "packs/alt.json").format)
    }

    @Test
    fun `packs without the new fields read with empty defaults`() {
        // A pack as 0.11 knew it, and an article body as 0.11 stored it.
        val pack = ContentJson.parsePack(
            """
            {"format": 1, "id": "alt", "version": 2, "title": "Alt", "topic": {"id": "hund", "title": "Hund"},
             "categories": [{"id": "c1", "title": "Kapitel"}],
             "questions": [{"id": "q1", "category": "c1", "question": "Frage?", "answers": ["A", "B"], "correct": [0], "source": "Muster (2017)"}],
             "articles": [{"id": "ar1", "category": "c1", "title": "Artikel", "sections": [{"heading": "H", "text": "T"}], "sources": ["Muster (2017)"]}]}
            """,
        )
        assertTrue(pack.exercises.isEmpty())
        assertTrue(pack.synonyms.isEmpty())
        assertTrue(pack.sourceLinks.isEmpty())
        assertTrue(pack.articles.single().body().sourceLinks.isEmpty())
        val body = ContentJson.decodeArticleBody("""{"summary": ["Kurz."], "sections": [], "tip": "", "deeper": [], "sources": ["Muster (2017)"]}""")
        assertEquals(ArticleBody(summary = listOf("Kurz."), sources = listOf("Muster (2017)")), body)
        val index = ContentJson.parseIndex("""{"format": 1, "packs": [{"id": "alt", "topic": "hund", "title": "Alt", "version": 2, "file": "a.json", "articles": 1}]}""")
        assertEquals(0, index.packs.single().exercises)
    }

    @Test
    fun `the new fields read under the names of the format`() {
        val text = """
            {"format": 1, "id": "neu", "version": 3, "title": "Neu", "topic": {"id": "hund", "title": "Hund"},
             "categories": [{"id": "signale", "title": "Signale"}],
             "questions": [{"id": "q1", "category": "signale", "question": "Frage?", "answers": ["A", "B"], "correct": [0],
                            "source": "Amt (2026): Merkblatt; Beispiel (2001): Studie"}],
             "articles": [{"id": "hund-signale-ar-001", "category": "signale", "title": "Signale", "sections": [{"heading": "H", "text": "T"}],
                           "sources": ["Muster (2017): Ein Titel – Zeitschrift"]}],
             "exercises": [{
               "id": "hund-signale-ue-002", "category": "signale", "title": "Platz",
               "goal": "Dein Hund legt sich auf „Platz“ hin, wo er gerade ist.",
               "distinction": "„Platz“ heißt hinlegen, wo er ist. „Decke“ heißt zum Liegeplatz gehen.",
               "steps": [
                 {"id": "s1", "title": "Aus dem Sitzen locken", "text": "Futter an die Nase, dann langsam am Boden nach vorn.", "criterion": "Klappt 8 von 10 Mal"},
                 {"id": "s2", "title": "Schwerer machen", "text": "Dauer, Abstand oder Ablenkung steigern, immer nur eins davon."}
               ],
               "rules": ["Steht er auf, war die Hand zu schnell oder zu weit vorn."],
               "alternatives": ["Einfangen: Belohnen, wenn er sich von selbst hinlegt. Braucht Geduld, kommt ohne Locken aus."],
               "expectation": "Im Haus oft nach zwei bis drei Wochen; Liegenbleiben mit Ablenkung dauert Monate.",
               "safety": ["Auf rutschfestem Boden üben, nur wenige Wiederholungen am Stück."],
               "basis": "vor allem Praxiswissen",
               "articles": ["hund-signale-ar-001"],
               "sources": ["Muster (2017): Ein Titel – Zeitschrift"],
               "tags": ["signale"]
             }],
             "synonyms": [{"terms": ["Rute", "Schwanz"]}, {"terms": ["Reh", "Hase"], "to": ["Wild"]}],
             "sourceLinks": [
               {"source": "Muster (2017): Ein Titel – Zeitschrift", "links": [{"url": "https://doi.org/10.1000/muster-2017"}]},
               {"source": "Amt (2026): Merkblatt; Beispiel (2001): Studie", "links": [
                 {"url": "https://www.example.org/merkblatt", "label": "Amt 2026"},
                 {"url": "https://doi.org/10.1000/beispiel-2001", "label": "Beispiel 2001"}]}
             ]}
        """
        assertEquals(pack, ContentJson.parsePack(text))
        // The index entry counts the lists of its pack, under their names (tools/build_index.py writes them).
        val entry = ContentJson.parseIndex(
            """{"packs": [{"id": "neu", "topic": "hund", "title": "Neu", "version": 3, "file": "n.json", "format": 1,
               "articles": 1, "exercises": 12, "synonyms": 40, "sourceLinks": 270}]}""",
        ).packs.single()
        assertEquals(ContentCounts(articles = 1, exercises = 12, synonyms = 40, sourceLinks = 270), entry.contentCounts)
        assertEquals(1, entry.format)
    }

    @Test
    fun `new fields survive a json round trip and skip unknown fields`() {
        val json = ContentJson.encodePack(pack)
        assertEquals(pack, ContentJson.parsePack(json))
        // Fields that only the work folder knows (or a later format adds) do not break the pack.
        val extra = json
            .replace("\"criterion\":", "\"zukunft\":1,\"criterion\":")
            .replace("\"terms\":", "\"id\":\"rute\",\"note\":\"Notiz\",\"terms\":")
            .replace("\"url\":", "\"type\":\"doi\",\"checked\":\"2026-12-27\",\"url\":")
        assertTrue(extra != json)
        assertEquals(pack, ContentJson.parsePack(extra))

        val index = ContentIndex(packs = listOf(IndexEntry("neu", "hund", "Neu", version = 3, file = "packs/neu.json", exercises = 12, synonyms = 40, sourceLinks = 270)))
        assertEquals(index, ContentJson.parseIndex(ContentJson.encodeIndex(index)))
    }

    @Test
    fun `exercise bodies and source links round trip as stored values`() {
        val links = pack.sourceLinks.associate { it.source to it.links }
        val body = exercise.body(links)
        assertEquals(
            ExerciseBody(
                exercise.distinction, exercise.steps, exercise.rules, exercise.alternatives, exercise.expectation, exercise.safety,
                exercise.basis, exercise.sources, mapOf(oneWork.source to oneWork.links),
            ),
            body,
        )
        assertEquals(body, ContentJson.decodeExerciseBody(ContentJson.encodeExerciseBody(body)))
        assertEquals(ExerciseBody(), ContentJson.decodeExerciseBody("{}"))

        val article = pack.articles.single().body(links)
        assertEquals(article, ContentJson.decodeArticleBody(ContentJson.encodeArticleBody(article)))

        assertEquals(twoWorks.links, ContentJson.decodeSourceLinks(ContentJson.encodeSourceLinks(twoWorks.links)))
        assertEquals(emptyList(), ContentJson.decodeSourceLinks(ContentJson.encodeSourceLinks(emptyList())))
        assertEquals(emptyList(), ContentJson.decodeSourceLinks(""))
        assertEquals(listOf(SourceLink("https://doi.org/10.1/x")), ContentJson.decodeSourceLinks("""[{"url": "https://doi.org/10.1/x"}]"""))
    }

    @Test
    fun `a body keeps only the links of its own sources`() {
        val links = mapOf(
            "Muster (2017)" to listOf(SourceLink("https://doi.org/10.1/z")),
            "Fremd (2020)" to listOf(SourceLink("https://doi.org/10.1/f")),
        )
        val exercise = PackExercise("ue1", "c1", "Platz", sources = listOf("Muster (2017)", "Ohne Link (2019)"))
        assertEquals(mapOf("Muster (2017)" to links.getValue("Muster (2017)")), exercise.body(links).sourceLinks)
        assertTrue(exercise.body().sourceLinks.isEmpty())

        val article = PackArticle(
            "ar1", "c1", "Artikel", summary = listOf("Kurz."), sections = listOf(ArticleSection("H", "T")), tip = "Tipp",
            deeper = listOf(ArticleSection("Tiefe", "Mehr")), sources = listOf("Fremd (2020)"),
        )
        assertEquals(mapOf("Fremd (2020)" to links.getValue("Fremd (2020)")), article.body(links).sourceLinks)
        // Without links the body is the one 0.11 built.
        assertEquals(ArticleBody(article.summary, article.sections, article.tip, article.deeper, article.sources), article.body())
    }

    @Test
    fun `the packs in content keep every value they have`() {
        val dir = System.getProperty("pfotenwissen.contentDir")?.let(::File)?.takeIf { it.isDirectory }
            ?: fail("pfotenwissen.contentDir ist nicht gesetzt")
        val indexText = File(dir, "index.json").readText()
        val index = ContentJson.parseIndex(indexText)
        assertKeepsValues("index.json", indexText, ContentJson.encodeIndex(index))
        assertTrue(index.packs.isNotEmpty())
        for (entry in index.packs) {
            val text = File(dir, entry.file).readText()
            val pack = ContentJson.parsePack(text)
            assertEquals(pack, ContentJson.parsePack(ContentJson.encodePack(pack)), entry.file)
            assertKeepsValues(entry.file, text, ContentJson.encodePack(pack))
        }
    }

    /** Every value of [original] comes back in [encoded], which may add defaults; a lost or changed value fails. */
    private fun assertKeepsValues(name: String, original: String, encoded: String) {
        fun check(path: String, value: JsonElement, again: JsonElement?) {
            when (value) {
                is JsonObject -> {
                    val obj = assertIs<JsonObject>(again, "$name$path")
                    for ((key, child) in value) if (child != JsonNull) check("$path.$key", child, obj[key])
                }
                is JsonArray -> {
                    val array = assertIs<JsonArray>(again, "$name$path")
                    assertEquals(value.size, array.size, "$name$path")
                    value.forEachIndexed { i, child -> check("$path[$i]", child, array[i]) }
                }
                else -> assertEquals(value, again, "$name$path")
            }
        }
        check("", Json.parseToJsonElement(original), Json.parseToJsonElement(encoded))
    }
}
