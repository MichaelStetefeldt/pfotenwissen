package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeSet
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentIndex
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameItemCodec
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackGames
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.TrueFalseItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.UpdatePlanner
import io.github.michaelstetefeldt.pfotenwissen.core.content.sha256Hex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContentTest {

    private fun question(id: String, correct: List<Int> = listOf(0)) = PackQuestion(
        id = id, category = "c1", question = "Frage $id?", answers = listOf("A1", "A2", "A3", "A4"),
        correct = correct, explanation = "Weil.", difficulty = 1, tags = listOf("t1"),
    )

    private fun pack(questions: List<PackQuestion> = listOf(question("q1"))) = ContentPack(
        id = "test-pack", version = 2, title = "Test", topic = PackTopic("test", "Test"),
        tags = mapOf("t1" to "Tag 1"), categories = listOf(PackCategory("c1", "Kapitel 1")),
        questions = questions,
        games = PackGames(
            truefalse = listOf(TrueFalseItem("tf1", "c1", "Aussage", true, "Darum")),
            categorize = listOf(
                CategorizeSet(
                    "ka1", "c1", "Sortieren", listOf("Links", "Rechts"),
                    listOf(CategorizeEntry("a", 0), CategorizeEntry("b", 1), CategorizeEntry("c", 0), CategorizeEntry("d", 1)),
                ),
            ),
        ),
    )

    @Test
    fun `valid pack passes`() {
        val result = PackValidator.validate(pack())
        assertTrue(result.isValid, result.errors.joinToString())
    }

    @Test
    fun `broken questions are rejected`() {
        val bad = pack(
            listOf(
                question("q1", correct = listOf(7)),
                question("q1"),
                question("q3", correct = listOf(0, 1, 2, 3)),
                question("q4").copy(category = "nope"),
                question("q5").copy(answers = listOf("x", "x", "y")),
            ),
        )
        val errors = PackValidator.validate(bad).errors.joinToString("\n")
        assertTrue("außerhalb" in errors, errors)
        assertTrue("doppelt" in errors, errors)
        assertTrue("mindestens eine Antwort muss falsch" in errors, errors)
        assertTrue("unbekannte Kategorie" in errors, errors)
        assertTrue("doppelte Antworten" in errors, errors)
    }

    @Test
    fun `oversized texts anywhere in the pack are refused`() {
        // A single huge row would not fit into Android's 2 MB cursor window and crash the app at start.
        val huge = "x".repeat(3_000_001)
        val base = pack()
        val variants = listOf(
            base.copy(topic = base.topic.copy(description = huge)),
            base.copy(tags = mapOf("t1" to huge)),
            base.copy(categories = listOf(PackCategory("c1", "Kapitel 1", huge))),
            base.copy(description = huge),
            base.copy(games = base.games.copy(truefalse = listOf(TrueFalseItem("tf1", "c1", "Aussage", true, huge)))),
            base.copy(
                games = base.games.copy(
                    categorize = listOf(base.games.categorize.single().let { it.copy(items = it.items + CategorizeEntry("e", 0, why = huge)) }),
                ),
            ),
        )
        variants.forEachIndexed { i, variant ->
            val result = PackValidator.validate(variant)
            assertFalse(result.isValid, "variant $i should be refused")
            assertTrue(result.errors.any { "zu lang" in it }, "variant $i: ${result.errors}")
        }
        val manyEntries = base.games.categorize.single().let { set -> set.copy(items = List(200) { CategorizeEntry("e$it", it % 2) }) }
        assertFalse(PackValidator.validate(base.copy(games = base.games.copy(categorize = listOf(manyEntries)))).isValid)
    }

    @Test
    fun `newer format is refused`() {
        val result = PackValidator.validate(pack().copy(format = 99))
        assertFalse(result.isValid)
    }

    @Test
    fun `pack survives a json round trip and ignores unknown fields`() {
        val original = pack()
        val json = ContentJson.encodePack(original)
        assertEquals(original, ContentJson.parsePack(json))
        val withExtra = json.replaceFirst("{", "{\"zukunftsfeld\":42,")
        assertEquals(original, ContentJson.parsePack(withExtra))
    }

    @Test
    fun `game payloads round trip`() {
        val tf = TrueFalseItem("tf1", "c1", "Aussage", false, "Erklärung", listOf("t1"))
        assertEquals(tf, GameItemCodec.decodeTrueFalse(GameItemCodec.encode(tf)))
    }

    @Test
    fun `update planner detects new, updated, installed and incompatible packs`() {
        val index = ContentIndex(
            packs = listOf(
                IndexEntry("a", "t", "A", version = 1, file = "packs/a.json"),
                IndexEntry("b", "t", "B", version = 3, file = "packs/b.json"),
                IndexEntry("c", "t", "C", version = 1, file = "packs/c.json"),
                IndexEntry("d", "t", "D", version = 1, file = "packs/d.json", format = 99),
            ),
        )
        val url = "https://example.org/content/index.json"
        val offers = UpdatePlanner.plan(url, index, mapOf("b" to 2, "c" to 1)).associateBy { it.entry.id }
        assertEquals(PackStatus.NEW, offers.getValue("a").status)
        assertEquals(PackStatus.UPDATE_AVAILABLE, offers.getValue("b").status)
        assertEquals(PackStatus.INSTALLED, offers.getValue("c").status)
        assertEquals(PackStatus.INCOMPATIBLE, offers.getValue("d").status)
        assertEquals("https://example.org/content/packs/a.json", offers.getValue("a").packUrl)
    }

    @Test
    fun `merge keeps the highest installable version`() {
        val url = "https://example.org/index.json"
        val low = UpdatePlanner.plan(url, ContentIndex(packs = listOf(IndexEntry("a", "t", "A", version = 1, file = "a.json"))), emptyMap())
        val high = UpdatePlanner.plan(url, ContentIndex(packs = listOf(IndexEntry("a", "t", "A", version = 4, file = "a.json"))), emptyMap())
        val merged = UpdatePlanner.merge(low + high)
        assertEquals(1, merged.size)
        assertEquals(4, merged.single().entry.version)
    }

    @Test
    fun `only https sources are accepted`() {
        assertTrue(UpdatePlanner.isValidSourceUrl("https://raw.githubusercontent.com/x/y/main/content/index.json"))
        assertFalse(UpdatePlanner.isValidSourceUrl("http://example.org/index.json"))
        assertFalse(UpdatePlanner.isValidSourceUrl("https://example.org/index.html"))
        assertFailsWith<IllegalArgumentException> { UpdatePlanner.resolve("https://example.org/index.json", "http://evil.org/p.json") }
    }

    @Test
    fun `sha256 matches known value`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256Hex("abc".toByteArray()),
        )
    }
}
