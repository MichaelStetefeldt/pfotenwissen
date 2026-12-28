package io.github.michaelstetefeldt.pfotenwissen.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.linkHost
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import java.text.Normalizer

/*
 * Sources, with the setting "Quellen als Links" (off by default). Off, or for a source without links, a source is plain
 * italic text as it always was: nothing to tap, and the app never goes online for it. On, every safe link of a source
 * gets a row of its own below it (at least 48 dp, underlined, with its host) that opens in the browser (see LinkOpener).
 */

/** The setting "Quellen als Links", for the routes: their screens get the value passed in. */
@Composable
fun sourceLinksEnabled(): Boolean {
    val settings = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle()
    // Only this one value: other settings changing does not recompose the screen.
    val enabled by remember(settings) { derivedStateOf { settings.value.sourceLinks } }
    return enabled
}

/** "Quellen" under an article or an exercise; [links] are those of its own pack, by the exact source text. */
@Composable
fun SourceList(sources: List<String>, links: Map<String, List<SourceLink>>, enabled: Boolean, modifier: Modifier = Modifier) {
    if (sources.isEmpty()) return
    val shown = remember(sources, links, enabled) { sources.map { source -> if (enabled) shownLinks(source, links[source]) else emptyList() } }
    val opener = if (shown.any { it.isNotEmpty() }) rememberLinkOpener() else null
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalDivider()
        Text("Quellen", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
        sources.forEachIndexed { i, source ->
            Text(source, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (opener != null) shown[i].forEach { link -> LinkRow(link, onClick = { opener.open(link.url) }) }
        }
    }
}

/** "Quelle: …" in the explanation of a question, with the links of its own pack. */
@Composable
fun SourceLine(source: String, links: List<SourceLink>, enabled: Boolean, modifier: Modifier = Modifier) {
    val shown = remember(source, links, enabled) { if (enabled) shownLinks(source, links) else emptyList() }
    if (shown.isEmpty()) {
        Text("Quelle: $source", style = MaterialTheme.typography.labelMedium, fontStyle = FontStyle.Italic, modifier = modifier)
    } else {
        val opener = rememberLinkOpener()
        Column(modifier) {
            Text("Quelle: $source", style = MaterialTheme.typography.labelMedium, fontStyle = FontStyle.Italic)
            shown.forEach { link -> LinkRow(link, onClick = { opener.open(link.url) }) }
        }
    }
}

/** A link as shown: [text] on screen, [description] for TalkBack. */
internal class ShownLink(val url: String, val text: String, val description: String)

/**
 * The links of [source] that may be opened ([linkHost] refuses all others), each with its host on screen and, if it
 * has one, its label first ("Wells 2001 · doi.org"). A label alone could pass any host off as another one, so it must
 * not change how the host looks either: it is cleaned ([plainLabel]) and set apart as a bidi isolate, whatever its
 * writing direction. The host then always stands last and as it is. Nor may a label look like a host or like the end
 * of a row itself ("Muster 2020 · doi.org" before the real host): only the plain name of a work is shown ([isWorkName]),
 * any other label is left out as if there were none.
 *
 * TalkBack hears which work a link belongs to, then the host: "Ziv 2017, doi.org", and from the click label "im Browser
 * öffnen". Several "doi.org" in a row would say nothing on their own. A label names the work of its link ("Wells
 * 2001"), so only links without one go by their position among the works of the text. If the text names a single work,
 * every link belongs to it, and a label that says something else ("Volltext") comes after it.
 */
internal fun shownLinks(source: String, links: List<SourceLink>?): List<ShownLink> {
    if (links.isNullOrEmpty()) return emptyList()
    val works = worksOf(source)
    return links.mapIndexedNotNull { i, link ->
        val host = linkHost(link.url) ?: return@mapIndexedNotNull null
        val label = plainLabel(link.label).takeIf { isWorkName(it) && !it.equals(host, ignoreCase = true) }.orEmpty()
        val work = when {
            label.isEmpty() && works.size == links.size -> works[i]
            label.isEmpty() && works.isNotEmpty() -> works.joinToString(" und ")
            label.isEmpty() -> source.substringBefore(": ").trim()
            works.size == 1 && !sameWork(works.single(), label) -> "${works.single()}, $label"
            else -> label
        }
        val text = if (label.isEmpty()) host else "$ISOLATE_START$label$ISOLATE_END · $host"
        ShownLink(link.url, text, listOf(work, host).filter { it.isNotEmpty() }.distinct().joinToString(", "))
    }
}

/**
 * [label] as it may stand before a host: on one line, without control and format characters and composed (NFC, "ó"
 * as one letter). Packs can come from foreign sources: a bidi override (U+202E) in a label would turn the host after it
 * around on screen, and "gro.elpmaxe.www" would show as "www.example.org". `isSafeHttpsLink` keeps these characters out
 * of the address.
 */
internal fun plainLabel(label: String): String = buildString {
    label.codePoints().forEach { c ->
        val type = Character.getType(c)
        when {
            Character.isWhitespace(c) || Character.isSpaceChar(c) -> if (isNotEmpty() && last() != ' ') append(' ')
            type == Character.CONTROL.toInt() || type == Character.FORMAT.toInt() -> Unit
            else -> appendCodePoint(c)
        }
    }
}.trimEnd().let { Normalizer.normalize(it, Normalizer.Form.NFC) }

/**
 * True if [label] (cleaned by [plainLabel]) is the plain name of a work, as the labels of the official packs are
 * ("Feuerbacher & Wynne 2014", "Faragó 2010", "Ziv (2017)", "Volltext"): Latin letters, the digits 0 to 9, spaces and
 * & , ' ’ ( ) - – only, and the full stop of "et al." before a space, a comma or the end ("Hiby et al. 2004"). Anything
 * else could make a label look like a host or like the separator before one: any other full stop, a middle dot or a
 * bullet, ONE DOT LEADER (U+2024), but also letters and digits of other scripts that look like a dot (Lisu U+A4F8,
 * Canadian syllabics U+1427, the Arabic-Indic zero U+0660). Only upper and lower case letters count, which leaves out
 * the Latin modifier letters and LATIN LETTER SINOLOGICAL DOT (U+A78F), a middle dot.
 *
 * Neither the validator nor the tools of the content know this rule, so OfficialLinkLabelsTest holds the official packs
 * to it: a label left out takes the work away from its row ("doi.org" alone, and TalkBack names every work of the text).
 */
internal fun isWorkName(label: String): Boolean = label.isNotEmpty() && label.replace(ET_AL, " et al").codePoints().allMatch { c ->
    c in '0'.code..'9'.code || c in WORK_NAME_MARKS ||
        Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN && Character.getType(c) in CASED_LETTERS
}

/** "et al." of a work by several authors, before a space, a comma or nothing: no host can be made of that full stop. */
private val ET_AL = Regex(""" et al\.(?=[ ,]|$)""")

private val WORK_NAME_MARKS = " &,'’()-–".map { it.code }.toSet()

private val CASED_LETTERS = setOf(Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.TITLECASE_LETTER).map { it.toInt() }.toSet()

/** True if [label] names [work] in another spelling ("Ziv (2017)" for "Ziv 2017"): the same letters and digits. */
private fun sameWork(work: String, label: String): Boolean = workKey(work) == workKey(label)

private fun workKey(text: String) = text.filter { it.isLetterOrDigit() }.lowercase()

/*
 * A label stands in its own bidi isolate: right-to-left letters in it cannot move the host or the separator. A cleaned
 * label (plainLabel) cannot end the isolate early: it has no U+2069 of its own and no line or paragraph break.
 */
private const val ISOLATE_START = '\u2068' // FIRST STRONG ISOLATE
private const val ISOLATE_END = '\u2069' // POP DIRECTIONAL ISOLATE

/** Who and when for each work [source] names: "Ziv (2017): …; Wells (2001): …" gives "Ziv 2017" and "Wells 2001". */
internal fun worksOf(source: String): List<String> =
    WORK.findAll(source).map { "${it.groupValues[1].trim()} ${it.groupValues[2]}" }.toList()

/** "Author (2017)" at the start or after "; " - a title may contain a semicolon of its own. */
private val WORK = Regex("""(?:^|; )([^;:()]+?) \((\d{4}[a-z]?)\)""")

@Composable
private fun LinkRow(link: ShownLink, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = "im Browser öffnen", role = Role.Button, onClick = onClick)
            .semantics { contentDescription = link.description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Underlined: a link must not be told apart by its colour alone. The icon is decoration.
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(
            link.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
