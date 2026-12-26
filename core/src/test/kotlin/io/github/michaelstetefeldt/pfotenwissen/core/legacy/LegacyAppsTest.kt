package io.github.michaelstetefeldt.pfotenwissen.core.legacy

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentIndex
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackExercise
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackGames
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.PairItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLinkEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import io.github.michaelstetefeldt.pfotenwissen.core.content.TrueFalseItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.sha256Hex
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_10.CONTENT_FORMAT as CONTENT_FORMAT_0_10
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_10.ContentJson as ContentJson010
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_10.PackValidator as PackValidator010
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_10.UpdatePlanner as UpdatePlanner010
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_11.CONTENT_FORMAT as CONTENT_FORMAT_0_11
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_11.ContentJson as ContentJson011
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_11.PackValidator as PackValidator011
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_11.UpdatePlanner as UpdatePlanner011
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_9.CONTENT_FORMAT as CONTENT_FORMAT_0_9
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_9.ContentJson as ContentJson09
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_9.PackValidator as PackValidator09
import io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_9.UpdatePlanner as UpdatePlanner09

/**
 * Apps 0.9 to 0.11 keep getting every content update (variant A, K7): they load the packs of 0.12 and later and skip
 * the exercises, synonym groups and source links without a word; 0.12 fetches those again (see UpdatePlanner.statusFor).
 *
 * The old apps read content/ here with the code they were released with: frozen copies of their Models, ContentJson,
 * PackValidator and UpdatePlanner in `v0_9` (tag v0.9.0-beta.1, b46d754), `v0_10` (v0.10.0-beta.1, 4e1d804) and
 * `v0_11` (v0.11.1-beta.1, 9710abc). Only the package line differs from git; [theCopiesAreFrozen] holds them to that.
 * The content code of 0.11 is the one of 0.10, 0.11.0 included.
 *
 * Every pack in content/ and a pack with every field of 0.12 parse and pass the old check before an import; every
 * index entry is an update over the version before it, never "braucht eine neuere App-Version", and once installed
 * nothing is offered again: an old app does not loop on counts it does not know.
 */
class LegacyAppsTest {

    private data class Offered(val id: String, val version: Int, val format: Int, val articles: Int)

    /** What an old app stores of a pack: it drops every list it does not know. */
    private data class Kept(val questions: Int, val gameItems: Int, val articles: Int)

    private data class Checked(val errors: List<String>, val kept: Kept)

    /** An old app's view of the content, in its own classes. */
    private interface OldApp {
        val name: String

        /** 0.9 has no articles: it drops them like the later apps drop exercises, synonym groups and source links. */
        val knowsArticles: Boolean

        /** The highest format it reads, for packs and for the list ("Quelle hinzufügen" refuses a list above it). */
        val contentFormat: Int
        fun indexFormat(index: String): Int
        fun entries(index: String): List<Offered>

        /** Parsing and its own check before an import: the errors (an import needs none) and what it would store. */
        fun check(pack: String): Checked

        /** Status per pack id, as its library shows it, for [installed] versions and [articles] per installed pack. */
        fun statuses(index: String, installed: Map<String, Int>, articles: Map<String, Int>): Map<String, String>
    }

    private val apps: List<OldApp> = listOf(
        object : OldApp {
            override val name = "0.9.0"
            override val knowsArticles = false
            override val contentFormat = CONTENT_FORMAT_0_9
            override fun indexFormat(index: String) = ContentJson09.parseIndex(index).format
            override fun entries(index: String) = ContentJson09.parseIndex(index).packs.map { Offered(it.id, it.version, it.format, articles = 0) }
            override fun check(pack: String) = ContentJson09.parsePack(pack).let { p ->
                Checked(PackValidator09.validate(p).errors, Kept(p.questions.size, p.games.size, articles = 0))
            }
            // 0.9 knows no articles: its plan() has no counts at all.
            override fun statuses(index: String, installed: Map<String, Int>, articles: Map<String, Int>) =
                UpdatePlanner09.plan(SOURCE, ContentJson09.parseIndex(index), installed).associate { it.entry.id to it.status.name }
        },
        object : OldApp {
            override val name = "0.10.0"
            override val knowsArticles = true
            override val contentFormat = CONTENT_FORMAT_0_10
            override fun indexFormat(index: String) = ContentJson010.parseIndex(index).format
            override fun entries(index: String) = ContentJson010.parseIndex(index).packs.map { Offered(it.id, it.version, it.format, it.articles) }
            override fun check(pack: String) = ContentJson010.parsePack(pack).let { p ->
                Checked(PackValidator010.validate(p).errors, Kept(p.questions.size, p.games.size, p.articles.size))
            }
            override fun statuses(index: String, installed: Map<String, Int>, articles: Map<String, Int>) =
                UpdatePlanner010.plan(SOURCE, ContentJson010.parseIndex(index), installed, installedArticles = articles).associate { it.entry.id to it.status.name }
        },
        object : OldApp {
            override val name = "0.11.1"
            override val knowsArticles = true
            override val contentFormat = CONTENT_FORMAT_0_11
            override fun indexFormat(index: String) = ContentJson011.parseIndex(index).format
            override fun entries(index: String) = ContentJson011.parseIndex(index).packs.map { Offered(it.id, it.version, it.format, it.articles) }
            override fun check(pack: String) = ContentJson011.parsePack(pack).let { p ->
                Checked(PackValidator011.validate(p).errors, Kept(p.questions.size, p.games.size, p.articles.size))
            }
            override fun statuses(index: String, installed: Map<String, Int>, articles: Map<String, Int>) =
                UpdatePlanner011.plan(SOURCE, ContentJson011.parseIndex(index), installed, installedArticles = articles).associate { it.entry.id to it.status.name }
        },
    )

    private val contentDir: File = System.getProperty("pfotenwissen.contentDir")?.let(::File)?.takeIf { it.isDirectory }
        ?: fail("pfotenwissen.contentDir ist nicht gesetzt")

    private fun packFiles(): List<File> =
        File(contentDir, "packs").listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }.also { assertTrue(it.isNotEmpty(), "keine Pakete in content/packs") }

    private fun kept(app: OldApp, pack: ContentPack) = Kept(pack.questions.size, pack.games.size, if (app.knowsArticles) pack.articles.size else 0)

    @Test
    fun everyPackInContentPassesTheCheckOfEveryOldApp() {
        for (file in packFiles()) {
            val text = file.readText()
            val pack = ContentJson.parsePack(text)
            for (app in apps) {
                val checked = app.check(text)
                assertTrue(checked.errors.isEmpty(), "${app.name} lehnt ${file.name} ab: ${checked.errors.take(5)}")
                assertEquals(kept(app, pack), checked.kept, "${app.name} liest ${file.name} anders")
            }
        }
    }

    @Test
    fun aPackWithEveryFieldOf012PassesTheCheckOfEveryOldApp() {
        val pack = everyNewField()
        val today = PackValidator.validate(pack)
        assertTrue(today.isValid && today.warnings.isEmpty(), "the pack itself is fine: $today")
        val text = ContentJson.encodePack(pack)
        for (key in listOf("exercises", "alternatives", "criterion", "safety", "basis", "synonyms", "\"to\"", "sourceLinks", "label")) {
            assertTrue(key in text, "the pack has $key")
        }
        for (app in apps) {
            val checked = app.check(text)
            assertTrue(checked.errors.isEmpty(), "${app.name}: ${checked.errors}")
            assertEquals(kept(app, pack), checked.kept, "${app.name} keeps what it knows and drops the rest")
        }
    }

    @Test
    fun everyIndexEntryIsAnUpdateForEveryOldAppAndNeverIncompatible() {
        val official = File(contentDir, "index.json").readText()
        val pack = everyNewField()
        val bytes = ContentJson.encodePack(pack).encodeToByteArray()
        // The entry as tools/build_index.py writes it: every count, format 1.
        val synthetic = ContentJson.encodeIndex(
            ContentIndex(
                name = "Pfotenwissen",
                packs = listOf(
                    IndexEntry(
                        pack.id, pack.topic.id, pack.title, version = pack.version, file = "packs/${pack.id}.json", sha256 = sha256Hex(bytes),
                        size = bytes.size.toLong(), questions = pack.questions.size, gameItems = pack.games.size, articles = pack.articles.size,
                        exercises = pack.exercises.size, synonyms = pack.synonyms.size, sourceLinks = pack.sourceLinks.size, format = pack.format,
                    ),
                ),
            ),
        )
        assertTrue("\"sourceLinks\":2" in synthetic && "\"synonyms\":3" in synthetic && "\"exercises\":1" in synthetic, synthetic)

        for (index in listOf(official, synthetic)) {
            for (app in apps) {
                assertTrue(app.indexFormat(index) <= app.contentFormat, "${app.name} nimmt die Liste unter „Quelle hinzufügen“ nicht an")
                val entries = app.entries(index)
                assertTrue(entries.isNotEmpty())
                entries.forEach { assertTrue(it.format <= app.contentFormat, "${app.name}: ${it.id} hat Format ${it.format}") }

                val everyNew = app.statuses(index, emptyMap(), emptyMap())
                assertEquals(entries.associate { it.id to "NEW" }, everyNew, "${app.name}, nothing installed")

                val older = app.statuses(index, entries.associate { it.id to it.version - 1 }, entries.associate { it.id to it.articles })
                assertEquals(entries.associate { it.id to "UPDATE_AVAILABLE" }, older, "${app.name}, the version before installed")

                val same = app.statuses(index, entries.associate { it.id to it.version }, entries.associate { it.id to it.articles })
                assertEquals(entries.associate { it.id to "INSTALLED" }, same, "${app.name}, after the update: nothing offered again")
            }
        }
    }

    /**
     * The copies are what the apps were released with: the files of the tags, with only the package line changed. A
     * copy that was "fixed" would test an app nobody has.
     */
    @Test
    fun theCopiesAreFrozen() {
        val root = File(contentDir.parentFile, "core/src/test/kotlin/io/github/michaelstetefeldt/pfotenwissen/core/legacy")
        for ((path, sha256) in FROZEN) {
            val copy = File(root, path)
            assertTrue(copy.isFile, "fehlt: $copy")
            val lines = copy.readText().split('\n')
            val pkg = path.substringBefore('/')
            assertEquals("package io.github.michaelstetefeldt.pfotenwissen.core.legacy.$pkg", lines.first(), path)
            val original = (listOf("package io.github.michaelstetefeldt.pfotenwissen.core.content") + lines.drop(1)).joinToString("\n")
            assertEquals(sha256, sha256Hex(original.encodeToByteArray()), "$path ist nicht mehr die Datei aus git")
        }
        val copies = root.walk().filter { it.isFile && it.extension == "kt" && it.parentFile != root }.map { it.relativeTo(root).path }.toSet()
        assertEquals(FROZEN.keys, copies, "only the frozen files belong into the version folders")
    }

    /** A pack as 0.12 can bring it: exercises with every field, synonym groups (one way, two words), linked sources. */
    private fun everyNewField(): ContentPack {
        val study = "Muster (2017): Ein Titel – Zeitschrift"
        val twoWorks = "Amt (2026): Merkblatt; Beispiel (2001): Studie"
        return ContentPack(
            id = "hundeerziehung-neu",
            version = 3,
            title = "Neu",
            description = "Alles, was 0.12 kennt.",
            topic = PackTopic("hundeerziehung", "Hundeerziehung", "Belohnungsbasiert.", "🐕"),
            tags = mapOf("signale" to "Signale"),
            categories = listOf(PackCategory("signale", "Signale"), PackCategory("alltag", "Alltag")),
            questions = listOf(
                PackQuestion("hund-neu-mc-001", "signale", "Frage?", listOf("A", "B", "C"), listOf(0), "Weil.", source = study, tags = listOf("signale")),
                PackQuestion("hund-neu-mc-002", "alltag", "Noch eine?", listOf("A", "B"), listOf(1), "Darum.", nuance = "Kommt darauf an.", source = " $twoWorks "),
            ),
            games = PackGames(
                truefalse = listOf(TrueFalseItem("hund-neu-tf-001", "signale", "Aussage.", true, "Stimmt.")),
                pairs = listOf(PairItem("hund-neu-pa-001", "alltag", "Box", "Ein sicherer Rückzugsort")),
            ),
            articles = listOf(
                PackArticle(
                    "hund-neu-ar-001", "signale", "Signale", teaser = "Worum es geht.", summary = listOf("Eins.", "Zwei.", "Drei."),
                    sections = listOf(ArticleSection("Abschnitt", "Die Rute zeigt viel.", points = listOf("a", "b"))), tip = "Tipp.",
                    deeper = listOf(ArticleSection("Mehr Tiefe", "Studien.")), sources = listOf(study), questions = listOf("hund-neu-mc-001"),
                    tags = listOf("signale"),
                ),
            ),
            exercises = listOf(
                PackExercise(
                    id = "hund-signale-ue-001",
                    category = "signale",
                    title = "Platz",
                    goal = "Dein Hund legt sich auf „Platz“ hin.",
                    distinction = "„Platz“ heißt hinlegen, wo er ist. „Decke“ heißt zum Liegeplatz gehen.",
                    steps = listOf(
                        ExerciseStep("s1", "Locken", "Futter an die Nase, dann langsam zum Boden.", "Klappt 8 von 10 Mal"),
                        ExerciseStep("s2", "Schwerer machen", "Dauer, Abstand oder Ablenkung steigern, immer nur eins davon."),
                    ),
                    rules = listOf("Steht er auf, war die Hand zu schnell."),
                    alternatives = listOf("Einfangen: Belohnen, wenn er sich von selbst hinlegt. Braucht Geduld."),
                    expectation = "Im Haus oft nach zwei bis drei Wochen.",
                    safety = listOf("Rechtlicher Hinweis (Stand: Dezember 2026): Beispiel."),
                    basis = "vor allem Praxiswissen",
                    articles = listOf("hund-neu-ar-001"),
                    sources = listOf(twoWorks),
                    tags = listOf("signale"),
                ),
            ),
            synonyms = listOf(
                SynonymGroup(listOf("Rute", "Schwanz")),
                SynonymGroup(listOf("Reh", "Hase"), to = listOf("Wild")),
                SynonymGroup(listOf("zieht an der Leine", "Leinenziehen")),
            ),
            sourceLinks = listOf(
                SourceLinkEntry(study, listOf(SourceLink("https://doi.org/10.1000/muster-2017"))),
                SourceLinkEntry(twoWorks, listOf(SourceLink("https://www.example.org/merkblatt", "Amt 2026"), SourceLink("https://doi.org/10.1000/b", "Beispiel 2001"))),
            ),
        )
    }

    private companion object {
        const val SOURCE = "https://raw.githubusercontent.com/MichaelStetefeldt/pfotenwissen/main/content/index.json"

        /** SHA-256 of each file as git has it at the tag (with its original package line). */
        val FROZEN = mapOf(
            "v0_9/Models.kt" to "204a63dd4537ae733710060bf11545a2b0cf3f8f4fa9981798251c5b52784901",
            "v0_9/ContentJson.kt" to "8a64c1b5f834ece9dc690e328872a18d277eb8464a65bf70d4c462019b5c3323",
            "v0_9/PackValidator.kt" to "82dd820abdbe7b0c641ae4f7bbd980d51537509d26950b5d68c271cefba11b4f",
            "v0_9/UpdatePlanner.kt" to "cb1910386f263a7b0235c3e0b5d14e67e39ade9731bef47fd20557f08007c5cb",
            "v0_10/Models.kt" to "ff9856afe6f1bb7c65700ae77b64c66830fe77c935c7f78b6126efc961b2c351",
            "v0_10/ContentJson.kt" to "afaa0e2d8556a51f9c166bdc2e7e8cd805d401c4493ced467c7894a8cab39ba0",
            "v0_10/PackValidator.kt" to "098abc947285490e492bea8dd2f511c62168ee4f9a244e72726bdec454b6b3b9",
            "v0_10/UpdatePlanner.kt" to "3c0962edac3ee697e5187824152c9fa6acd3ae1ae56c8e0d131a2698f48584eb",
            "v0_11/Models.kt" to "ff9856afe6f1bb7c65700ae77b64c66830fe77c935c7f78b6126efc961b2c351",
            "v0_11/ContentJson.kt" to "afaa0e2d8556a51f9c166bdc2e7e8cd805d401c4493ced467c7894a8cab39ba0",
            "v0_11/PackValidator.kt" to "098abc947285490e492bea8dd2f511c62168ee4f9a244e72726bdec454b6b3b9",
            "v0_11/UpdatePlanner.kt" to "3c0962edac3ee697e5187824152c9fa6acd3ae1ae56c8e0d131a2698f48584eb",
        )
    }
}
