package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.sha256Hex
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Validates the real content of the repository (content/index.json and every pack),
 * so a broken pack can never be published: CI runs this on every push.
 */
class ContentFilesTest {

    private val contentDir: File? = System.getProperty("pfotenwissen.contentDir")?.let(::File)?.takeIf { it.isDirectory }

    @Test
    fun `index and packs are consistent and valid`() {
        val dir = contentDir ?: return
        val indexFile = File(dir, "index.json")
        if (!indexFile.exists()) return
        val index = ContentJson.parseIndex(indexFile.readText())
        assertTrue(index.packs.isNotEmpty(), "index.json listet keine Pakete")
        assertEquals(index.packs.size, index.packs.map { it.id }.toSet().size, "doppelte Paket-IDs im Index")
        val allIds = mutableMapOf<String, String>()
        for (entry in index.packs) {
            val file = File(dir, entry.file)
            assertTrue(file.exists(), "Paketdatei fehlt: ${entry.file}")
            val bytes = file.readBytes()
            entry.sha256?.let { assertEquals(it, sha256Hex(bytes), "Prüfsumme veraltet für ${entry.file} – tools/build_index.py ausführen") }
            entry.size?.let { assertEquals(it, bytes.size.toLong(), "Größe veraltet für ${entry.file}") }
            val pack = ContentJson.parsePack(bytes.decodeToString())
            assertEquals(entry.id, pack.id)
            assertEquals(entry.version, pack.version, "Version im Index passt nicht zu ${entry.file}")
            assertEquals(entry.topic, pack.topic.id)
            assertEquals(entry.questions, pack.questions.size, "Fragenanzahl im Index veraltet")
            assertEquals(entry.gameItems, pack.games.size, "Spielinhalte im Index veraltet")
            assertEquals(entry.articles, pack.articles.size, "Artikelanzahl im Index veraltet")
            val result = PackValidator.validate(pack)
            if (!result.isValid) fail("${entry.file}:\n" + result.errors.joinToString("\n"))
            assertTrue(result.warnings.isEmpty(), "${entry.file}: " + result.warnings.joinToString())
            // Item ids must be unique across packs, because learning progress is stored per id.
            val ids = pack.questions.map { it.id } + pack.games.truefalse.map { it.id } + pack.games.pairs.map { it.id } +
                pack.games.categorize.map { it.id } + pack.games.sequences.map { it.id } + pack.games.scenarios.map { it.id } +
                pack.articles.map { it.id }
            for (id in ids) {
                val previous = allIds.put(id, pack.id)
                assertTrue(previous == null || previous == pack.id, "ID $id kommt in ${pack.id} und $previous vor")
            }
        }
    }
}
