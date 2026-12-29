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
 * Every label of the official packs (content/index.json) is shown before its host, and it says which work of its source
 * text the link leads to, as "Autor Jahr" ("Wells 2001", "Feuerbacher & Wynne 2014", "Hiby et al. 2004"). The app
 * leaves out a label that is no plain name of a work
 * ([io.github.michaelstetefeldt.pfotenwissen.core.content.isWorkName]), such as "Muster 2020: Merkblatt"; PackValidator
 * and the tools of the content warn about such a label by the same rule. Which work a label names, they do not check:
 * "Volltext", "Ziv (2017)" or the "Autor Jahr" of another work pass them, and only this test and ContentFilesTest (the
 * form "Autor Jahr") catch such a label, so a content update runs both before it goes out. A text with several works
 * needs a label on every link (W-6), also when it has fewer links than works: otherwise the row says "doi.org" alone
 * and TalkBack names every work of the text or, with as many links as works, the work at the same place, which need
 * not be the one the link leads to. Since content v3 the packs bring source links with labels, so a run without any
 * label fails as well.
 */
class OfficialLinkLabelsTest {

    @Test
    fun everyLabelOfTheOfficialPacksIsShown() {
        val dir = contentDir()
        val index = ContentJson.parseIndex(File(dir, "index.json").readText())
        assertTrue(index.packs.isNotEmpty(), "content/index.json listet keine Pakete")
        var labels = 0
        val leftOut = ArrayList<String>()
        val misnamed = ArrayList<String>()
        for (entry in index.packs) {
            val pack = ContentJson.parsePack(File(dir, entry.file).readText())
            labels += pack.sourceLinks.sumOf { e -> e.links.count { it.label.isNotBlank() } }
            leftOut += leftOutLabels(pack.sourceLinks).map { "${entry.file}: $it" }
            misnamed += (unnamedLinks(pack.sourceLinks) + misnamedLabels(pack.sourceLinks)).map { "${entry.file}: $it" }
        }
        println("Labels der Quellen-Links: $labels geprüft, ${leftOut.size} würde die App weglassen, ${misnamed.size} nennen ihr Werk nicht.")
        assertTrue(labels > 0, "Die offiziellen Pakete bringen keine Labels mit: Texte mit zwei Werken haben seit Inhalte v3 je Link eines.")
        assertEquals(emptyList(), leftOut, RULE)
        assertEquals(emptyList(), misnamed, NAMING)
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

    /** The check itself: a label names a work of its text by author and year, and a text with several works has one on each link. */
    @Test
    fun theCheckFindsLabelsThatDoNotNameTheirWork() {
        val two = "Muster (2020): Ein Beispieltitel – Beispieljournal; Probe, Vorlage & Entwurf (2021b): Zweiter Titel – Journal B"
        val pair = "Probe & Vorlage (2021): Ein Titel – Journal; Studie et al. (2023): Eine Studie – Journal"
        val book = "Buch (2006): Ein Buch ohne DOI – Verlag; Studie et al. (2023): Eine Studie – Journal"
        val one = "Beispiel (2019): Ein Buch – Beispielverlag"
        val entries = listOf(
            SourceLinkEntry(
                two,
                listOf(
                    SourceLink("https://doi.org/10.1000/a", "Muster 2020"),
                    SourceLink("https://doi.org/10.1000/b", "Probe 2021b"),
                    SourceLink("https://doi.org/10.1000/c", "Probe et al. 2021b"),
                    SourceLink("https://doi.org/10.1000/d", "Probe, Vorlage & Entwurf 2021b"),
                    SourceLink("https://doi.org/10.1000/e", "Vorlage 2021b"),
                    SourceLink("https://doi.org/10.1000/f", "Muster 2021"),
                    SourceLink("https://doi.org/10.1000/g", "Muster (2020)"),
                    SourceLink("https://doi.org/10.1000/h", "Volltext"),
                ),
            ),
            SourceLinkEntry(
                pair,
                listOf(
                    SourceLink("https://doi.org/10.1000/i", "Probe & Vorlage 2021"),
                    SourceLink("https://doi.org/10.1000/j", "Studie et al. 2023"),
                    SourceLink("https://doi.org/10.1000/k", "Studie 2023"),
                ),
            ),
            // Fewer links than works (a book without a DOI): the one link still says which work it is.
            SourceLinkEntry(book, listOf(SourceLink("https://doi.org/10.1000/l", "Studie 2023"))),
            SourceLinkEntry(book, listOf(SourceLink("https://doi.org/10.1000/m"))),
            SourceLinkEntry(one, listOf(SourceLink("https://www.example.org/buch"))),
            SourceLinkEntry(one, listOf(SourceLink("https://www.example.org/buch", "Beispiel 2019"), SourceLink("https://www.example.org/pdf", "Volltext"))),
        )
        assertEquals(listOf("„$book“: 2 Werke, aber Link 1 sagt nicht, zu welchem er führt"), unnamedLinks(entries))
        assertEquals(
            listOf(
                "„Probe, Vorlage & Entwurf 2021b“ nennt kein Werk aus „$two“ als „Autor Jahr“",
                "„Vorlage 2021b“ nennt kein Werk aus „$two“ als „Autor Jahr“",
                "„Muster 2021“ nennt kein Werk aus „$two“ als „Autor Jahr“",
                "„Muster (2020)“ nennt kein Werk aus „$two“ als „Autor Jahr“",
                "„Volltext“ nennt kein Werk aus „$two“ als „Autor Jahr“",
                "„Volltext“ nennt kein Werk aus „$one“ als „Autor Jahr“",
            ),
            misnamedLabels(entries),
        )
    }

    private companion object {
        const val RULE = "Ein Label nennt nur das Werk: lateinische Buchstaben, Ziffern, Leerzeichen und & , ' ’ ( ) - –, dazu „et al.“ " +
            "(etwa „Wells 2001“, „Hiby et al. 2004“). Andere Zeichen, eine Adresse oder ein Host lässt die App weg (siehe isWorkName)."

        const val NAMING = "Ein Label nennt ein Werk seines Quelltexts als „Autor Jahr“: den ersten Autor, wie der Text ihn schreibt, " +
            "auch mit „et al.“, bei einem oder zwei Autoren auch alle, dann das Jahr („Byosiere 2016“ zu „Byosiere, Espinosa & Smuts " +
            "(2016): …“, „Feuerbacher & Wynne 2014“). Nennt ein Text mehrere Werke, hat jeder seiner Links ein Label."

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

        /** Texts with several works ([worksOf]) and a link that does not say which of them it leads to (W-6). */
        fun unnamedLinks(entries: List<SourceLinkEntry>): List<String> = entries.flatMap { entry ->
            val works = worksOf(entry.source).size
            if (works < 2) return@flatMap emptyList()
            entry.links.withIndex().filter { it.value.label.isBlank() }.map { "„${entry.source}“: $works Werke, aber Link ${it.index + 1} sagt nicht, zu welchem er führt" }
        }

        /** The labels of [entries] that name no work of their text as "Autor Jahr" ([namesOf]). */
        fun misnamedLabels(entries: List<SourceLinkEntry>): List<String> = entries.flatMap { entry ->
            val names = worksOf(entry.source).flatMap(::namesOf).toSet()
            entry.links.map { it.label }.filter { it.isNotBlank() && it !in names }.map { "„$it“ nennt kein Werk aus „${entry.source}“ als „Autor Jahr“" }
        }

        /**
         * The labels that name [work] as "Autor Jahr" (the work as [worksOf] gives it, "Byosiere, Espinosa & Smuts 2016"):
         * the first author, also with "et al.", or all of them if there are one or two ("Feuerbacher & Wynne 2014"), then
         * the year ("Byosiere 2016", "Byosiere et al. 2016").
         */
        fun namesOf(work: String): List<String> {
            val authors = work.substringBeforeLast(' ')
            val year = work.substringAfterLast(' ')
            val first = authors.split(", ", " & ", " et al.").first()
            val all = authors.takeUnless { ", " in it }
            return listOfNotNull(first, "$first et al.", all).distinct().map { "$it $year" }
        }
    }
}
