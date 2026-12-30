package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentIndex
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.INDEX_FORMAT
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.isSafeHttpsLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.linkHost
import io.github.michaelstetefeldt.pfotenwissen.core.content.sha256Hex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Validates the real content of the repository (content/index.json, every pack and content/retired.json),
 * so a broken pack can never be published: CI runs this on every push. A run without the content fails instead of
 * passing with nothing checked.
 */
class ContentFilesTest {

    private val contentDir: File = System.getProperty("pfotenwissen.contentDir")?.let(::File)?.takeIf { it.isDirectory }
        ?: fail("pfotenwissen.contentDir ist nicht gesetzt oder kein Ordner (core/build.gradle.kts)")

    /** The index and its packs. */
    private fun official(): Pair<ContentIndex, List<Pair<IndexEntry, ContentPack>>> {
        val indexFile = File(contentDir, "index.json")
        assertTrue(indexFile.isFile, "content/index.json fehlt")
        val index = ContentJson.parseIndex(indexFile.readText())
        return index to index.packs.map { entry ->
            val file = File(contentDir, entry.file)
            assertTrue(file.exists(), "Paketdatei fehlt: ${entry.file}")
            entry to ContentJson.parsePack(file.readText())
        }
    }

    private fun ContentPack.itemIds(): List<String> =
        questions.map { it.id } + games.truefalse.map { it.id } + games.pairs.map { it.id } + games.categorize.map { it.id } +
            games.sequences.map { it.id } + games.scenarios.map { it.id } + articles.map { it.id } + exercises.map { it.id }

    /** Source texts as the importer looks them up: a question's trimmed, the others exactly. */
    private fun ContentPack.usedSources(): Set<String> =
        questions.mapNotNull { it.source?.trim()?.takeIf(String::isNotEmpty) }.toSet() + articles.flatMap { it.sources } + exercises.flatMap { it.sources }

    @Test
    fun `index and packs are consistent and valid`() {
        val (index, packs) = official()
        // Every app version reads this one list, and from 0.12 on an app skips a list above its INDEX_FORMAT completely.
        // A new pack format goes into the entries, never into the format of the list.
        assertEquals(INDEX_FORMAT, index.format, "index.json: Das Format der Liste bleibt $INDEX_FORMAT, das Paketformat steht je Eintrag")
        assertTrue(index.packs.isNotEmpty(), "index.json listet keine Pakete")
        assertEquals(index.packs.size, index.packs.map { it.id }.toSet().size, "doppelte Paket-IDs im Index")
        val allIds = mutableMapOf<String, String>()
        for ((entry, pack) in packs) {
            val bytes = File(contentDir, entry.file).readBytes()
            entry.sha256?.let { assertEquals(it, sha256Hex(bytes), "Prüfsumme veraltet für ${entry.file} – tools/build_index.py ausführen") }
            entry.size?.let { assertEquals(it, bytes.size.toLong(), "Größe veraltet für ${entry.file}") }
            assertEquals(entry.id, pack.id)
            assertEquals(entry.version, pack.version, "Version im Index passt nicht zu ${entry.file}")
            assertEquals(entry.topic, pack.topic.id)
            assertEquals(entry.questions, pack.questions.size, "Fragenanzahl im Index veraltet")
            assertEquals(entry.gameItems, pack.games.size, "Spielinhalte im Index veraltet")
            // The counts are the update rule: an app with the same version and fewer of them fetches the pack again.
            // Too high a count would offer the same update again and again, too low one would never complete a copy
            // that an app before 0.12 imported without exercises, synonym groups and source links.
            assertEquals(entry.articles, pack.articles.size, "Artikelanzahl im Index veraltet")
            assertEquals(entry.exercises, pack.exercises.size, "Übungsanzahl im Index veraltet")
            assertEquals(entry.synonyms, pack.synonyms.size, "Zahl der Synonymgruppen im Index veraltet")
            assertEquals(entry.sourceLinks, pack.sourceLinks.size, "Zahl der Einträge in sourceLinks im Index veraltet")
            // Variant A (K7): apps 0.9 to 0.11 read format 1 only, and they keep getting every content update. The new
            // content is optional fields of format 1; a format above it would cut those apps off.
            assertEquals(LEGACY_FORMAT, entry.format, "${entry.file}: Index-Einträge bleiben Format $LEGACY_FORMAT")
            assertEquals(LEGACY_FORMAT, pack.format, "${entry.file}: Pakete bleiben Format $LEGACY_FORMAT")
            val result = PackValidator.validate(pack)
            if (!result.isValid) fail("${entry.file}:\n" + result.errors.joinToString("\n"))
            assertTrue(result.warnings.isEmpty(), "${entry.file}: " + result.warnings.joinToString())
            // Item ids must be unique across packs, because learning progress, read marks and ticks are stored per id.
            for (id in pack.itemIds()) {
                val previous = allIds.put(id, pack.id)
                assertTrue(previous == null || previous == pack.id, "ID $id kommt in ${pack.id} und $previous vor")
            }
            val articleIds = pack.articles.map { it.id }.toSet()
            for (exercise in pack.exercises) {
                val steps = exercise.steps.map { it.id }
                assertEquals(steps.size, steps.toSet().size, "${exercise.id}: doppelte Schritt-IDs")
                // The app puts "Weiter, wenn: " in front of a criterion that does not start with it, and after the last
                // step there is no next one: "Weiter, wenn: Geschafft, wenn …" was on the page and read aloud.
                for (step in exercise.steps.dropLast(1)) {
                    assertTrue(step.criterion.startsWith("Weiter, wenn "), "${exercise.id}#${step.id}: Kriterium ohne „Weiter, wenn“ am Anfang: „${step.criterion}“")
                }
                assertEquals("", exercise.steps.last().criterion, "${exercise.id}: Der letzte Schritt hat kein Kriterium")
                val missing = exercise.articles.filterNot { it in articleIds }
                assertTrue(missing.isEmpty(), "${exercise.id} verweist auf Artikel, die es in ${pack.id} nicht gibt: $missing")
            }
        }
    }

    /**
     * Links must be valid wherever they are (K5): https only (the rules of isSafeHttpsLink), DOIs as https://doi.org/10.…,
     * no entry or link twice, no entry without a source of the pack, labels where a source has several links, each label
     * the plain name of a work as "Autor Jahr", the same text with the same links in every pack. Which sources have a
     * link is only reported: missing links come later with a content update.
     */
    @Test
    fun `source links are valid and their coverage is reported`() {
        val (_, packs) = official()
        val linksByText = mutableMapOf<String, Pair<String, List<SourceLink>>>()
        for ((entry, pack) in packs) {
            val used = pack.usedSources()
            val texts = pack.sourceLinks.map { it.source }
            assertEquals(texts.size, texts.toSet().size, "${entry.file}: ein Quelltext steht mehrmals in sourceLinks")
            for (link in pack.sourceLinks) {
                assertTrue(link.source in used, "${entry.file}: „${link.source}“ hat Links, aber kein Element nennt die Quelle")
                assertTrue(link.links.isNotEmpty(), "${entry.file}: „${link.source}“ ohne Link")
                val urls = link.links.map { it.url }
                assertEquals(urls.size, urls.toSet().size, "${entry.file}: „${link.source}“ hat einen Link doppelt")
                for (l in link.links) {
                    assertTrue(isSafeHttpsLink(l.url), "${entry.file}: keine sichere https-Adresse: ${l.url}")
                    val doi = linkHost(l.url)?.let { it in DOI_HOSTS } == true
                    if (doi) assertTrue(DOI_LINK.matches(l.url), "${entry.file}: DOI bitte als https://doi.org/10.…: ${l.url}")
                    if (l.label.isNotEmpty()) {
                        assertTrue(isWorkLabel(l.label), "${entry.file}: Label „${l.label}“ zu „${link.source}“ ist kein schlichter Werkname der Form „Autor Jahr“")
                    }
                }
                if (link.links.size > 1) assertTrue(link.links.all { it.label.isNotBlank() }, "${entry.file}: „${link.source}“: mehrere Links brauchen je ein Label")
                val earlier = linksByText.putIfAbsent(link.source, pack.id to link.links)
                if (earlier != null) {
                    assertEquals(earlier.second, link.links, "„${link.source}“ hat in ${earlier.first} und ${pack.id} verschiedene Links")
                }
            }
            val linked = used.count { it in texts }
            println("Quellen-Links ${pack.id}: $linked von ${used.size} Quelltexten haben Links.")
            used.filterNot { it in texts }.sorted().take(REPORTED_MISSING).forEach { println("  ohne Link: $it") }
        }
    }

    /** The label rule itself: plain names of works as "Autor Jahr", and nothing that could pass for a host or another text. */
    @Test
    fun `a label is the name of a work and nothing else`() {
        val names = listOf(
            "Wells 2001", "Feuerbacher & Wynne 2014", "Hiby et al. 2004", "Faragó 2010", "Fara\u0301go 2010",
            "TVT 2026", "Echterling-Savage 2015", "O’Hara 2019", "van der Borg 2014", "Deutscher Tierschutzbund 2025", "Muster 2017a",
        )
        for (label in names) assertTrue(isWorkLabel(label), label)
        val others = listOf(
            "", " ", "Volltext", "doi.org", "Wells 2001 ", " Wells 2001", "Wells  2001", "Wells (2001)", "Wells 01", "Wells, 2001",
            "Muster 2020: Merkblatt", "Muster 2020 · doi.org", "Muster 2020 doi.org", "St. Clair 2010", "Hiby, Rooney & Bradshaw 2004",
            "Probe & Vorlage 2021–2022", "Muster & Probe & Vorlage 2021", "Mus\u00B7ter 2020", "Mus\uA78Fter 2020", "\u041Custer 2020",
            "Muster \u0662\u0660\u0662\u0660", "Muster\u202E 2020", "www.example.org 2020",
        )
        for (label in others) assertTrue(!isWorkLabel(label), "„$label“ passes")
    }

    /**
     * content/retired.json lists the ids that are gone for good (K14): learning progress, read marks, ticks and comments
     * hang on them, so none may come back in any pack - also not as another kind of item. Steps are written as
     * "exercise-id#step-id".
     */
    @Test
    fun `retired ids never come back`() {
        val file = File(contentDir, "retired.json")
        assertTrue(file.exists(), "content/retired.json fehlt")
        val root = assertIs<JsonObject>(Json.parseToJsonElement(file.readText()), "retired.json ist kein Objekt")
        val unknown = root.keys - (RETIRED_LISTS + "note")
        assertTrue(unknown.isEmpty(), "retired.json: unbekannte Felder $unknown")
        val lists = RETIRED_LISTS.associateWith { key ->
            val list = assertIs<JsonArray>(root[key], "retired.json: '$key' fehlt oder ist keine Liste")
            list.map { value ->
                val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                text ?: fail("retired.json: '$key' enthält etwas anderes als Text: $value")
            }
        }
        val items = RETIRED_LISTS.filter { it != "steps" }.flatMap { lists.getValue(it) }
        items.forEach { assertTrue(ITEM_ID.matches(it), "retired.json: ungültige ID '$it'") }
        assertEquals(items.size, items.toSet().size, "retired.json: eine ID steht mehrmals")
        val steps = lists.getValue("steps")
        assertEquals(steps.size, steps.toSet().size, "retired.json: ein Schritt steht mehrmals")
        val retiredSteps = steps.map { entry ->
            val exercise = entry.substringBefore('#', missingDelimiterValue = "")
            val step = entry.substringAfter('#', missingDelimiterValue = "")
            assertTrue(ITEM_ID.matches(exercise) && PackValidator.STEP_ID.matches(step), "retired.json: Schritt '$entry' nicht als übungs-id#schritt-id")
            exercise to step
        }.toSet()

        val (_, packs) = official()
        val retired = items.toSet()
        for ((entry, pack) in packs) {
            val back = pack.itemIds().filter { it in retired }
            assertTrue(back.isEmpty(), "${entry.file}: ausgemusterte IDs sind wieder da: $back")
            val backSteps = pack.exercises.flatMap { e -> e.steps.map { e.id to it.id } }.filter { it in retiredSteps }
            assertTrue(backSteps.isEmpty(), "${entry.file}: ausgemusterte Schritte sind wieder da: ${backSteps.map { "${it.first}#${it.second}" }}")
        }
    }

    /** True if [label] is the label of an official link: the name of its work as "Autor Jahr" ([WORK_LABEL]), composed as the app shows it. */
    private fun isWorkLabel(label: String) = WORK_LABEL.matches(Normalizer.normalize(label, Normalizer.Form.NFC))

    private companion object {
        /** The only pack format apps 0.9 to 0.11 read. */
        const val LEGACY_FORMAT = 1

        /** Same rule as the app (PackValidator). */
        val ITEM_ID = Regex("^[A-Za-z0-9._-]{1,100}$")
        val RETIRED_LISTS = listOf("questions", "games", "articles", "exercises", "steps")
        val DOI_HOSTS = setOf("doi.org", "dx.doi.org", "www.doi.org")
        val DOI_LINK = Regex("^https://doi\\.org/10\\.\\d{4,9}/\\S+$")
        const val REPORTED_MISSING = 10

        /** A name in Latin letters ("Wells", "Faragó", "Echterling-Savage", "O’Hara"), several for one author ("van der Borg"). */
        private const val NAME = """[\p{IsLatin}&&[\p{Lu}\p{Ll}\p{Lt}]]+(?:['’-][\p{IsLatin}&&[\p{Lu}\p{Ll}\p{Lt}]]+)*"""
        private const val AUTHOR = "$NAME(?: $NAME)*"

        /**
         * The label of an official link names its work as "Autor Jahr" ("Wells 2001", "Feuerbacher & Wynne 2014", "Hiby
         * et al. 2004"): one author or two with "&", maybe "et al.", then the year. The only full stop is the one of
         * "et al.", so a label cannot look like a host or the separator before one; the app would leave such a label out
         * (isWorkName). OfficialLinkLabelsTest checks that the label names a work of its own text.
         */
        val WORK_LABEL = Regex("^$AUTHOR(?: & $AUTHOR)?(?: et al\\.)? \\d{4}[a-z]?$")
    }
}
