package io.github.michaelstetefeldt.pfotenwissen.ui.components

import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLinkEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.linkHost
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Every label of the official packs (content/index.json) is shown before its host. The app leaves out a label that is
 * no plain name of a work ([isWorkName]), and neither the validator nor the tools of the content know that rule: a label
 * such as "Muster 2020: Merkblatt" would pass both and lose its work in the app, and for a text with fewer links than
 * works (W-6) its row would say "doi.org" alone. The packs of December 2026 have no sourceLinks yet; from content v3 on,
 * CI checks every label here.
 */
class OfficialLinkLabelsTest {

    @Test
    fun everyLabelOfTheOfficialPacksIsShown() {
        val dir = contentDir()
        val index = ContentJson.parseIndex(File(dir, "index.json").readText())
        assertTrue(index.packs.isNotEmpty(), "content/index.json listet keine Pakete")
        var labels = 0
        val problems = index.packs.flatMap { entry ->
            val pack = ContentJson.parsePack(File(dir, entry.file).readText())
            labels += pack.sourceLinks.sumOf { e -> e.links.count { it.label.isNotBlank() } }
            leftOutLabels(pack.sourceLinks).map { "${entry.file}: $it" }
        }
        println("Labels der Quellen-Links: $labels geprüft, ${problems.size} würde die App weglassen.")
        assertEquals(emptyList(), problems, RULE)
    }

    /** The check itself: it finds each label the app would leave out, and only those. */
    @Test
    fun theCheckFindsTheLabelsTheAppLeavesOut() {
        val two = "Muster (2020): Ein Beispieltitel – Beispieljournal; Probe & Vorlage (2021): Zweiter Titel – Journal B"
        val one = "Beispiel (2019): Ein Buch – Beispielverlag"
        val entries = listOf(
            SourceLinkEntry(
                two,
                listOf(
                    SourceLink("https://doi.org/10.1000/beispiel-1", "Muster 2020"),
                    SourceLink("https://doi.org/10.1000/beispiel-2", "Probe et al. 2021"),
                    SourceLink("https://doi.org/10.1000/beispiel-3", "Probe & Vorlage 2021–2022"),
                    SourceLink("https://doi.org/10.1000/beispiel-4", "Probe 2021: Teil 2"),
                    SourceLink("https://doi.org/10.1000/beispiel-5", "Muster 2020 · doi.org"),
                ),
            ),
            SourceLinkEntry(one, listOf(SourceLink("https://www.example.org/buch"), SourceLink("https://www.example.org/b", "www.example.org"))),
        )
        assertEquals(
            listOf("„Probe 2021: Teil 2“ zu „$two“", "„Muster 2020 · doi.org“ zu „$two“", "„www.example.org“ zu „$one“"),
            leftOutLabels(entries),
        )
    }

    private companion object {
        const val RULE = "Ein Label nennt nur das Werk: lateinische Buchstaben, Ziffern, Leerzeichen und & , ' ’ ( ) - –, dazu „et al.“ " +
            "(etwa „Wells 2001“, „Hiby et al. 2004“). Andere Zeichen, eine Adresse oder ein Host lässt die App weg (siehe isWorkName)."

        /** content/ of the repository; the unit tests of the app run in app/. */
        fun contentDir(): File = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "content") }
            .firstOrNull { File(it, "index.json").isFile }
            ?: fail("content/index.json nicht gefunden (Arbeitsordner ${File("").absolutePath})")

        /**
         * The labels of [entries] the app does not show: the row of their link would hold the host alone. Links the app
         * does not open at all are left to ContentFilesTest (only safe https addresses).
         */
        fun leftOutLabels(entries: List<SourceLinkEntry>): List<String> = entries.flatMap { entry ->
            entry.links.filter { it.label.isNotBlank() && linkHost(it.url) != null }.mapNotNull { link ->
                val shown = shownLinks(entry.source, listOf(link)).single()
                if (shown.text == linkHost(link.url)) "„${link.label}“ zu „${entry.source}“" else null
            }
        }
    }
}
