package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.CONTENT_FORMAT
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeSet
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentCounts
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentIndex
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameItemCodec
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackExercise
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackGames
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLinkEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import io.github.michaelstetefeldt.pfotenwissen.core.content.TrueFalseItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.UpdatePlanner
import io.github.michaelstetefeldt.pfotenwissen.core.content.contentCounts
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
        tags = mapOf("t1" to "Thema 1"), categories = listOf(PackCategory("c1", "Kapitel 1")),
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

    private fun article(id: String = "ar1", questions: List<String> = listOf("q1")) = PackArticle(
        id = id, category = "c1", title = "Ein Artikel", teaser = "Worum es geht.",
        summary = listOf("Punkt eins.", "Punkt zwei.", "Punkt drei."),
        sections = listOf(ArticleSection("Abschnitt", "Text.", points = listOf("a", "b"))),
        tip = "Tipp.", deeper = listOf(ArticleSection("Mehr", "Tiefe.")),
        sources = listOf("Autor (2020): Titel – Zeitschrift"), questions = questions, tags = listOf("t1"),
    )

    @Test
    fun `articles are validated and must link existing questions`() {
        assertTrue(PackValidator.validate(pack().copy(articles = listOf(article()))).isValid)

        val result = PackValidator.validate(
            pack().copy(
                articles = listOf(
                    article("ar1", questions = listOf("q1", "q1")),
                    article("ar2", questions = listOf("gibt-es-nicht")),
                    article("ar3").copy(sections = emptyList()),
                    article("ar4").copy(category = "nope"),
                    article("q1"),
                ),
            ),
        )
        val all = result.errors.joinToString("\n")
        assertTrue("ar1: verknüpft eine Frage doppelt" in all, all)
        assertTrue("ar2: verknüpft die unbekannte Frage 'gibt-es-nicht'" in all, all)
        assertTrue("ar3: braucht mindestens einen Abschnitt" in all, all)
        assertTrue("ar4: unbekannte Kategorie" in all, all)
        assertTrue("ID 'q1' ist doppelt" in all, "an article id must not reuse a question id: $all")

        val huge = article().copy(sections = listOf(ArticleSection("Abschnitt", "x".repeat(3_001))))
        assertFalse(PackValidator.validate(pack().copy(articles = listOf(huge))).isValid)
    }

    @Test
    fun `articles alone are not a pack and huge articles are refused`() {
        // The first beta would offer an articles-only pack and refuse it only after the download.
        val onlyArticles = pack(questions = emptyList()).copy(games = PackGames(), articles = listOf(article(questions = emptyList())))
        assertFalse(PackValidator.validate(onlyArticles).isValid)

        // Every single text within its limit, the whole article not: one row must fit Android's cursor window.
        val sections = List(12) { ArticleSection("Abschnitt $it", "x".repeat(2_900), points = List(12) { "y".repeat(2_900) }) }
        val huge = article().copy(sections = sections, deeper = sections)
        val errors = PackValidator.validate(pack().copy(articles = listOf(huge))).errors.joinToString()
        assertTrue("Artikel ist zu lang" in errors, errors)

        val control = article().copy(tip = "Tipp\u0001")
        assertTrue("Steuerzeichen" in PackValidator.validate(pack().copy(articles = listOf(control))).errors.joinToString())
    }

    @Test
    fun `older apps can read packs with articles`() {
        // An app before articles existed has no "articles" property; ignoreUnknownKeys keeps it working.
        val text = ContentJson.encodePack(pack().copy(articles = listOf(article())))
        assertTrue("\"articles\"" in text)
        val reparsed = ContentJson.parsePack(text)
        assertEquals(1, reparsed.articles.size)
        assertEquals(article().body(), reparsed.articles.single().body())
        assertEquals(article().body(), ContentJson.decodeArticleBody(ContentJson.encodeArticleBody(article().body())))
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
    fun `same version with articles the installed copy lacks counts as an update`() {
        val entry = IndexEntry("p", "t", "P", version = 2, file = "packs/p.json", articles = 50)
        assertEquals(PackStatus.UPDATE_AVAILABLE, UpdatePlanner.statusFor(entry, installedVersion = 2, installedCounts = ContentCounts(articles = 0)))
        assertEquals(PackStatus.INSTALLED, UpdatePlanner.statusFor(entry, installedVersion = 2, installedCounts = ContentCounts(articles = 50)))
        assertEquals(PackStatus.INSTALLED, UpdatePlanner.statusFor(entry, installedVersion = 2, installedCounts = null), "unknown: old behaviour")
        assertEquals(PackStatus.INSTALLED, UpdatePlanner.statusFor(entry, installedVersion = 3, installedCounts = ContentCounts()), "never downgrade")
    }

    /**
     * Apps before 0.12 import a pack without exercises, synonym groups and source links. The same version with more of
     * any of them in the index is fetched again; once the counts are the same it is installed (no loop).
     */
    @Test
    fun `same version with exercises, synonyms or source links the installed copy lacks counts as an update`() {
        val entry = IndexEntry("p", "t", "P", version = 3, file = "packs/p.json", articles = 80, exercises = 13, synonyms = 40, sourceLinks = 270)
        val complete = ContentCounts(articles = 80, exercises = 13, synonyms = 40, sourceLinks = 270)
        assertEquals(complete, entry.contentCounts)
        val dropped = listOf(
            "by an app before 0.12" to ContentCounts(articles = 80),
            "exercises" to complete.copy(exercises = 12),
            "synonyms" to complete.copy(synonyms = 0),
            "source links" to complete.copy(sourceLinks = 269),
            "articles" to complete.copy(articles = 79),
        )
        for ((what, installed) in dropped) {
            assertEquals(PackStatus.UPDATE_AVAILABLE, UpdatePlanner.statusFor(entry, installedVersion = 3, installedCounts = installed), what)
            assertTrue(installed.lacksAnyOf(entry.contentCounts), what)
        }
        assertEquals(PackStatus.INSTALLED, UpdatePlanner.statusFor(entry, installedVersion = 3, installedCounts = complete), "after the update: nothing again")
        assertEquals(
            PackStatus.INSTALLED,
            UpdatePlanner.statusFor(entry, installedVersion = 3, installedCounts = ContentCounts(articles = 90, exercises = 20, synonyms = 50, sourceLinks = 300)),
            "more installed than offered (a file of the same version) is no reason",
        )
        assertEquals(PackStatus.INSTALLED, UpdatePlanner.statusFor(entry, installedVersion = 4, installedCounts = ContentCounts()), "never downgrade")
        assertEquals(PackStatus.UPDATE_AVAILABLE, UpdatePlanner.statusFor(entry, installedVersion = 2, installedCounts = complete))
        assertEquals(PackStatus.NEW, UpdatePlanner.statusFor(entry, installedVersion = null, installedCounts = null))
        assertEquals(PackStatus.INCOMPATIBLE, UpdatePlanner.statusFor(entry.copy(format = 2), installedVersion = 3, installedCounts = ContentCounts()))

        // plan() takes the counts per pack; a pack without counts goes by its version alone.
        val index = ContentIndex(packs = listOf(entry, entry.copy(id = "q", file = "packs/q.json")))
        val offers = UpdatePlanner.plan("https://example.org/index.json", index, mapOf("p" to 3, "q" to 3), installedCounts = mapOf("p" to ContentCounts(articles = 80)))
        assertEquals(listOf(PackStatus.UPDATE_AVAILABLE, PackStatus.INSTALLED), offers.map { it.status })
        // Only the update to the installed version itself completes it; a higher version or a new pack does not.
        assertEquals(listOf(true, false), offers.map { it.completesInstalled })
        val others = UpdatePlanner.plan("https://example.org/index.json", index, mapOf("p" to 2), installedCounts = mapOf("p" to ContentCounts(articles = 80)))
        assertEquals(listOf(PackStatus.UPDATE_AVAILABLE, PackStatus.NEW), others.map { it.status })
        assertEquals(listOf(false, false), others.map { it.completesInstalled })

        val pack = withNewContent(synonyms = listOf(SynonymGroup(listOf("Rute", "Schwanz"))))
        assertEquals(ContentCounts(articles = 1, exercises = 1, synonyms = 1, sourceLinks = 0), pack.contentCounts)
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

    /**
     * Two added sources offer the installed version of a pack imported from a file by 0.11: one with an index of before
     * 0.12 (no counts, so it is installed), one with the counts (an update that completes the copy). The completion
     * wins, whichever source comes first; a higher version still goes before it.
     */
    @Test
    fun `merge prefers the completion of the same version, whatever the order of the sources`() {
        val installed = mapOf("x" to 3)
        val counts = mapOf("x" to ContentCounts())
        fun offer(url: String, entry: IndexEntry) = UpdatePlanner.plan(url, ContentIndex(packs = listOf(entry)), installed, installedCounts = counts).single()
        val stale = offer("https://a.example/index.json", IndexEntry("x", "t", "X", version = 3, file = "x.json"))
        val complete = offer("https://b.example/index.json", IndexEntry("x", "t", "X", version = 3, file = "x.json", exercises = 13))
        assertEquals(PackStatus.INSTALLED to PackStatus.UPDATE_AVAILABLE, stale.status to complete.status)
        for (offers in listOf(listOf(stale, complete), listOf(complete, stale))) {
            val merged = UpdatePlanner.merge(offers).single()
            assertEquals("https://b.example/index.json", merged.sourceUrl, "order ${offers.map { it.sourceUrl }}")
            assertTrue(merged.completesInstalled)
        }
        val newer = offer("https://a.example/index.json", IndexEntry("x", "t", "X", version = 4, file = "x.json"))
        assertEquals(4, UpdatePlanner.merge(listOf(complete, newer)).single().entry.version)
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

    // New in 0.12, optional fields of format 1: exercises, synonym groups, source links.

    private val steps = listOf(
        ExerciseStep("s1", "Aus dem Sitzen locken", "Futter an die Nase, dann langsam am Boden nach vorn.", "Klappt 8 von 10 Mal"),
        ExerciseStep("s2", "Schwerer machen", "Dauer, Abstand oder Ablenkung steigern, immer nur eins davon."),
    )

    private fun exercise(id: String = "ue1") = PackExercise(
        id = id, category = "c1", title = "Platz", goal = "Dein Hund legt sich auf „Platz“ hin.",
        distinction = "„Platz“ heißt hinlegen, wo er ist.", steps = steps,
        rules = listOf("Steht er auf, war die Hand zu schnell."), alternatives = listOf("Einfangen: Belohnen, wenn er sich von selbst hinlegt."),
        expectation = "Im Haus oft nach zwei bis drei Wochen.", safety = listOf("Auf rutschfestem Boden üben."), basis = "vor allem Praxiswissen",
        articles = listOf("ar1"), sources = listOf("Autor (2020): Titel – Zeitschrift"), tags = listOf("t1"),
    )

    private fun withNewContent(
        exercises: List<PackExercise> = listOf(exercise()),
        synonyms: List<SynonymGroup> = emptyList(),
        sourceLinks: List<SourceLinkEntry> = emptyList(),
    ) = pack().copy(articles = listOf(article()), exercises = exercises, synonyms = synonyms, sourceLinks = sourceLinks)

    private fun errorsOf(pack: ContentPack) = PackValidator.validate(pack).errors.joinToString("\n")

    /** Variant A (K7): older apps keep getting every content update; they skip what they do not know. */
    @Test
    fun `exercises, synonyms and source links are optional fields of format 1`() {
        assertEquals(1, CONTENT_FORMAT)
        val variants = listOf(
            withNewContent(),
            withNewContent(exercises = emptyList(), synonyms = listOf(SynonymGroup(listOf("Rute", "Schwanz")))),
            withNewContent(exercises = emptyList(), sourceLinks = listOf(SourceLinkEntry("Autor (2020): Titel – Zeitschrift", listOf(SourceLink("https://doi.org/10.1000/x"))))),
        )
        for (variant in variants) {
            assertEquals(1, variant.format)
            val result = PackValidator.validate(variant)
            assertTrue(result.isValid, result.errors.joinToString())
            assertTrue(result.warnings.isEmpty(), "no warning about the format: ${result.warnings}")
            assertEquals(variant, ContentJson.parsePack(ContentJson.encodePack(variant)))
        }
        // An app of today offers such a pack to an app before 0.12 like any update (it is format 1); the LegacyAppsTest
        // checks that with the copies of 0.9, 0.10 and 0.11.
        val entry = IndexEntry("p", "t", "P", version = 3, file = "packs/p.json", articles = 1, exercises = 1, synonyms = 1, sourceLinks = 1)
        assertEquals(PackStatus.UPDATE_AVAILABLE, UpdatePlanner.statusFor(entry, installedVersion = 2, installedCounts = ContentCounts(articles = 1), supportedFormat = 1))
        // A format above the app's is still refused with a clear message, and shown as incompatible.
        assertTrue("neuere App-Version" in PackValidator.validate(withNewContent().copy(format = 2)).errors.single())
        assertEquals(PackStatus.INCOMPATIBLE, UpdatePlanner.statusFor(entry.copy(format = 2), installedVersion = 2, installedCounts = ContentCounts(articles = 1)))
    }

    @Test
    fun `exercises are validated`() {
        fun broken(vararg exercises: PackExercise) = errorsOf(withNewContent(exercises = exercises.toList()))
        val longText = List(25) { "x".repeat(2_500) }
        val cases = mapOf(
            "Schritt-ID 's1' ist doppelt" to broken(exercise().copy(steps = steps + steps.first().copy(title = "Noch mal"))),
            "ungültige Schritt-ID 's 1'" to broken(exercise().copy(steps = listOf(steps[0].copy(id = "s 1")))),
            "ungültige Schritt-ID 's#1'" to broken(exercise().copy(steps = listOf(steps[0].copy(id = "s#1")))),
            "'goal' ist leer" to broken(exercise().copy(goal = " ")),
            "'title' ist leer" to broken(exercise().copy(title = "")),
            "braucht 1–12 Schritte (13)" to broken(exercise().copy(steps = List(13) { ExerciseStep("s$it", "Schritt $it", "Text $it.") })),
            "braucht 1–12 Schritte (0)" to broken(exercise().copy(steps = emptyList())),
            "'steps.title' ist leer" to broken(exercise().copy(steps = listOf(steps[0].copy(title = "")))),
            "'steps.text' ist leer" to broken(exercise().copy(steps = listOf(steps[0].copy(text = "")))),
            "'steps.criterion' ist zu lang" to broken(exercise().copy(steps = listOf(steps[0].copy(criterion = "x".repeat(201))))),
            "ue1: enthält Steuerzeichen" to broken(exercise().copy(steps = listOf(steps[0].copy(text = "Text\u0007")))),
            "Übung ist zu lang" to broken(exercise().copy(rules = longText.take(12), safety = longText.drop(12).take(12))),
            "ue1: unbekannte Kategorie 'nope'" to broken(exercise().copy(category = "nope")),
            "ID 'q1' ist doppelt" to broken(exercise(id = "q1")),
            "ID 'ue1' ist doppelt" to broken(exercise(), exercise()),
            "zu viele Einträge in 'rules' (13)" to broken(exercise().copy(rules = List(13) { "Regel $it." })),
            "zu viele Einträge in 'alternatives' (13)" to broken(exercise().copy(alternatives = List(13) { "Weg $it." })),
            "'safety' ist leer" to broken(exercise().copy(safety = listOf(""))),
            "verknüpft einen Artikel doppelt" to broken(exercise().copy(articles = listOf("ar1", "ar1"))),
            "ungültige Artikel-ID 'kein artikel'" to broken(exercise().copy(articles = listOf("kein artikel"))),
            "zu viele Quellen (13)" to broken(exercise().copy(sources = List(13) { "Quelle $it" })),
            "'basis' ist zu lang" to broken(exercise().copy(basis = "x".repeat(201))),
            "'distinction' ist zu lang" to broken(exercise().copy(distinction = "x".repeat(1_001))),
            "Zu viele Übungen (2001)" to broken(*Array(2_001) { exercise(id = "ue$it") }),
        )
        for ((expected, errors) in cases) assertTrue(expected in errors, "expected „$expected“ in:\n$errors")

        // Only the form of an article id: a link to an article the app does not have is hidden by the screen.
        assertTrue(PackValidator.validate(withNewContent(exercises = listOf(exercise().copy(articles = listOf("gibt-es-nicht"))))).isValid)
        // The smallest exercise: one step, no criterion.
        val minimal = PackExercise("ue2", "c1", "Sitz", goal = "Er setzt sich.", steps = listOf(ExerciseStep("1", "Locken", "Futter über den Kopf.")))
        assertTrue(PackValidator.validate(withNewContent(exercises = listOf(minimal))).isValid)
    }

    @Test
    fun `exercises alone do not make a pack`() {
        // Apps up to 0.11 would offer such a pack and only refuse it after the download.
        val onlyExercises = withNewContent().copy(questions = emptyList(), games = PackGames(), articles = emptyList(), exercises = listOf(exercise().copy(articles = emptyList())))
        assertTrue("keine Fragen und keine Spielinhalte" in errorsOf(onlyExercises))
    }

    @Test
    fun `exercises survive a json round trip and skip unknown fields`() {
        val original = withNewContent()
        val json = ContentJson.encodePack(original)
        assertEquals(original, ContentJson.parsePack(json))
        val withExtra = json.replace("\"goal\":", "\"spaeter\":[1,2],\"goal\":").replace("\"criterion\":", "\"punkte\":[\"a\"],\"criterion\":")
        assertTrue(withExtra != json)
        assertEquals(original, ContentJson.parsePack(withExtra))
        val body = original.exercises.single().body()
        assertEquals(body, ContentJson.decodeExerciseBody(ContentJson.encodeExerciseBody(body)))
    }

    @Test
    fun `synonym groups are checked for their structure only`() {
        fun groups(vararg g: SynonymGroup) = errorsOf(withNewContent(synonyms = g.toList()))
        val fine = listOf(
            SynonymGroup(listOf("Rute", "Schwanz")),
            SynonymGroup(listOf("Reh", "Hase"), to = listOf("Wild")),
            SynonymGroup(listOf("pöbeln"), to = listOf("Leinenreaktivität")),
            SynonymGroup(listOf("zieht an der Leine", "Leinenziehen")),
        )
        val result = PackValidator.validate(withNewContent(synonyms = fine))
        assertTrue(result.isValid, result.errors.joinToString())
        assertTrue(result.warnings.isEmpty(), result.warnings.joinToString())

        val cases = mapOf(
            "Synonymgruppe 1: 'terms' ist leer" to groups(SynonymGroup(emptyList(), to = listOf("Wild", "Tier"))),
            "Synonymgruppe 1: braucht 2–12 Begriffe in 'terms' und 'to' (1)" to groups(SynonymGroup(listOf("Rute"))),
            "Synonymgruppe 2: braucht 2–12 Begriffe in 'terms' und 'to' (13)" to groups(fine[0], SynonymGroup(List(10) { "Wort$it" }, to = List(3) { "Ziel$it" })),
            "Synonymgruppe 1: 'term' ist leer" to groups(SynonymGroup(listOf("Rute", " "))),
            "Synonymgruppe 1: 'term' ist zu lang" to groups(SynonymGroup(listOf("Rute", "x".repeat(61)))),
            "Synonymgruppe 1: Ein Begriff enthält Steuer- oder Formatzeichen" to groups(SynonymGroup(listOf("Rute", "Schwa\nnz"))),
            "Zu viele Synonymgruppen (2001)" to groups(*Array(2_001) { SynonymGroup(listOf("a$it", "b$it")) }),
        )
        for ((expected, errors) in cases) assertTrue(expected in errors, "expected „$expected“ in:\n$errors")

        // The search shows terms as they are ("· auch gesucht: …"): a bidi control would turn the line around, and no
        // invisible character belongs in a term. By code point, like a link's label; in terms and in targets.
        val hidden = mapOf(
            "RIGHT-TO-LEFT OVERRIDE" to "\u202E", "RIGHT-TO-LEFT ISOLATE" to "\u2067", "ARABIC LETTER MARK" to "\u061C",
            "ZERO WIDTH SPACE" to "\u200B", "BYTE ORDER MARK" to "\uFEFF", "SOFT HYPHEN" to "\u00AD", "DELETE" to "\u007F",
            "NEXT LINE" to "\u0085", "LINE SEPARATOR" to "\u2028", "LANGUAGE TAG (outside the first plane)" to "\uDB40\uDC01", "tab" to "\t",
        )
        for ((name, c) in hidden) {
            for (group in listOf(SynonymGroup(listOf("Rute$c", "Schwanz")), SynonymGroup(listOf("pöbeln"), to = listOf("Leinen${c}reaktivität")))) {
                val errors = groups(group)
                assertTrue("Synonymgruppe 1: Ein Begriff enthält Steuer- oder Formatzeichen" in errors, "$name in $group:\n$errors")
            }
        }
        val letters = PackValidator.validate(withNewContent(synonyms = listOf(SynonymGroup(listOf("Müller\u00A0Lyer", "Ζ Ш 東京 עברית")))))
        assertTrue(letters.isValid, letters.errors.joinToString())
    }

    @Test
    fun `source links are checked`() {
        val articleSource = "Autor (2020): Titel – Zeitschrift"
        val questionSource = "Amt (2026): Merkblatt; Beispiel (2001): Studie"
        val withSource = pack(listOf(question("q1").copy(source = "  $questionSource "))).copy(
            articles = listOf(article()), exercises = listOf(exercise().copy(sources = listOf("Nur Übung (2019)"))),
        )
        fun links(vararg entries: SourceLinkEntry) = PackValidator.validate(withSource.copy(sourceLinks = entries.toList()))
        val fine = links(
            SourceLinkEntry(articleSource, listOf(SourceLink("https://doi.org/10.1000/autor-2020"))),
            // A question's source counts as written in the app: trimmed.
            SourceLinkEntry(questionSource, listOf(SourceLink("https://www.example.org/merkblatt", "Amt 2026"), SourceLink("https://doi.org/10.1000/b", "Beispiel 2001"))),
            SourceLinkEntry("Nur Übung (2019)", listOf(SourceLink("https://example.org:8443/pfad?x=1#teil"))),
        )
        assertTrue(fine.isValid, fine.errors.joinToString())
        assertTrue(fine.warnings.isEmpty(), fine.warnings.joinToString())

        val unsafe = listOf(
            "http://doi.org/10.1000/x", "javascript:alert(1)", "intent://x#Intent;end", "market://details?id=x",
            "https://doi.org@example.com/", "https:// doi.org/x", "https://" + "a".repeat(300), "HTTPS://doi.org/x", "",
        )
        for (url in unsafe) {
            val result = links(SourceLinkEntry(articleSource, listOf(SourceLink(url))))
            assertTrue(result.errors.any { "keine sichere https-Adresse" in it }, "„$url“: ${result.errors}")
            assertTrue(result.errors.none { url.isNotEmpty() && url in it }, "the address stays out of the message")
        }
        val link = SourceLink("https://doi.org/10.1000/x")
        val cases = mapOf(
            "steht mehr als einmal in 'sourceLinks'" to links(SourceLinkEntry(articleSource, listOf(link)), SourceLinkEntry(articleSource, listOf(link))),
            "braucht 1–4 Links (0)" to links(SourceLinkEntry(articleSource, emptyList())),
            "braucht 1–4 Links (5)" to links(SourceLinkEntry(articleSource, List(5) { SourceLink("https://doi.org/10.1000/$it", "Werk $it") })),
            "'label' ist zu lang" to links(SourceLinkEntry(articleSource, listOf(link.copy(label = "x".repeat(61))))),
            "Das Label von Link 1 enthält Steuer- oder Formatzeichen" to links(SourceLinkEntry(articleSource, listOf(link.copy(label = "Werk\u0000")))),
            "'source' ist zu lang" to links(SourceLinkEntry("x".repeat(201), listOf(link))),
            "'source' ist leer" to links(SourceLinkEntry("", listOf(link))),
            "Zu viele Einträge in 'sourceLinks' (5001)" to links(*Array(5_001) { SourceLinkEntry("Quelle $it", listOf(link)) }),
        )
        for ((expected, result) in cases) assertTrue(result.errors.any { expected in it }, "expected „$expected“ in:\n${result.errors}")

        // Bidi controls and invisible characters (U2-1): in a label they could turn the host after it around, in the
        // source text the line above the links. Refused like in the address itself (isSafeHttpsLink).
        val hidden = mapOf(
            "RIGHT-TO-LEFT OVERRIDE" to "\u202E", "LEFT-TO-RIGHT OVERRIDE" to "\u202D", "RIGHT-TO-LEFT ISOLATE" to "\u2067",
            "POP DIRECTIONAL ISOLATE" to "\u2069", "RIGHT-TO-LEFT MARK" to "\u200F", "ZERO WIDTH SPACE" to "\u200B",
            "ZERO WIDTH JOINER" to "\u200D", "WORD JOINER" to "\u2060", "BYTE ORDER MARK" to "\uFEFF", "SOFT HYPHEN" to "\u00AD",
            "ARABIC LETTER MARK" to "\u061C", "LANGUAGE TAG (outside the first plane)" to "\uDB40\uDC01", "LINE SEPARATOR" to "\u2028",
            "DELETE" to "\u007F", "NEXT LINE" to "\u0085", "line break" to "\n", "tab" to "\t",
        )
        for ((name, c) in hidden) {
            val label = links(SourceLinkEntry(articleSource, listOf(link.copy(label = "Wells${c} 2001"))))
            assertTrue(label.errors.any { "Das Label von Link 1 enthält Steuer- oder Formatzeichen" in it }, "$name in a label: ${label.errors}")
            // The same characters in the source text of the entry (and in the element that names it).
            val text = "Autor${c} (2020): Titel"
            val source = PackValidator.validate(
                withSource.copy(articles = listOf(article().copy(sources = listOf(text))), sourceLinks = listOf(SourceLinkEntry(text, listOf(link)))),
            )
            assertTrue(source.errors.any { "Die Quelle enthält Steuer- oder Formatzeichen" in it }, "$name in a source: ${source.errors}")
            assertTrue(source.errors.none { c in it }, "$name stays out of the message")
        }
        // Letters of every script and ordinary spaces are fine: only the invisible ones go.
        val plain = links(
            SourceLinkEntry(articleSource, listOf(link.copy(label = "Müller\u00A02001 · Ζ Ш 東京 עברית"))),
        )
        assertTrue(plain.isValid, plain.errors.joinToString())

        // Warnings: several links without a label, and an entry no element of the pack names.
        val unlabelled = links(SourceLinkEntry(questionSource, listOf(SourceLink("https://www.example.org/merkblatt"), SourceLink("https://doi.org/10.1000/b", "Beispiel 2001"))))
        assertTrue(unlabelled.isValid)
        assertTrue(unlabelled.warnings.any { "braucht jeder ein Label" in it }, unlabelled.warnings.toString())
        val orphan = links(SourceLinkEntry("Niemand (1999): Zitiert", listOf(link)))
        assertTrue(orphan.isValid)
        assertTrue(orphan.warnings.any { "kein Element des Pakets nennt sie" in it }, orphan.warnings.toString())
        // Articles and exercises by the exact text: a source with other spaces is another source.
        val inexact = links(SourceLinkEntry("$articleSource ", listOf(link)))
        assertTrue(inexact.warnings.any { "kein Element des Pakets nennt sie" in it }, inexact.warnings.toString())
    }

    /**
     * A label the app leaves out (no plain name of a work, isWorkName) is a warning: the pack stays valid, but the row of
     * the link would name the host alone. The app's own rule, after the app's own cleaning (plainLabel).
     */
    @Test
    fun `a link label the app leaves out is a warning`() {
        val source = "Autor (2020): Titel – Zeitschrift"
        val withSource = pack().copy(articles = listOf(article()))
        fun warnings(vararg labels: String): List<String> {
            val links = labels.mapIndexed { i, label -> SourceLink("https://doi.org/10.1000/werk-$i", label) }
            val result = PackValidator.validate(withSource.copy(sourceLinks = listOf(SourceLinkEntry(source, links))))
            assertTrue(result.isValid, result.errors.joinToString())
            return result.warnings
        }
        val shown = listOf(
            "Wells 2001", "Feuerbacher & Wynne 2014–2015", "Hiby et al. 2004", "Hiby et al., 2004", "O’Hara 2019", "Ziv (2017)",
            "Volltext", "Farago\u0301 2010", "Müller\u00A02001", "",
        )
        for (label in shown) assertEquals(emptyList(), warnings(label), "„$label“")

        val leftOut = listOf(
            "Merkblatt Nr. 199", "Probe 2021: Teil 2", "Muster 2020 · doi.org", "www.example.org", "doi.org", "Hiby et al.2004",
            "Ζ Ш 東京", "\u05D0 doi \u05D1", "doi\u2024org",
        )
        for (label in leftOut) {
            val found = warnings(label)
            assertEquals(1, found.size, "„$label“: $found")
            assertTrue("Das Label von Link 1 ist kein schlichter Werkname" in found.single(), found.single())
            assertTrue(label !in found.single(), "the label stays out of the message")
        }
        // Each link by its number; a label that is fine says nothing.
        val second = warnings("Wells 2001", "Wells 2001: Volltext")
        assertEquals(1, second.size, second.toString())
        assertTrue("Das Label von Link 2 ist kein schlichter Werkname" in second.single(), second.single())
    }
}
