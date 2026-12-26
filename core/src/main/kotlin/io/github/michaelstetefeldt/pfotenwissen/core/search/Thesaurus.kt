package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup

/**
 * The synonym groups of a topic, for [ArticleSearchIndex.build]: a query word also finds the other words of its group
 * ("Schwanz" → "Rute"); how a group works is described at [SynonymGroup].
 *
 * Making one never throws. Unusable terms and groups are skipped, so a broken entry in one pack can never empty the
 * search. So far the thesaurus only keeps the groups; the search does not read them yet.
 */
class Thesaurus private constructor(private val groups: List<SynonymGroup>) {

    companion object {
        /** No synonyms: the search finds what the query says. */
        val EMPTY: Thesaurus = Thesaurus(emptyList())

        /** The thesaurus of [groups], from all installed packs of one topic in pack order. Never throws. */
        fun of(groups: List<SynonymGroup>): Thesaurus = if (groups.isEmpty()) EMPTY else Thesaurus(groups.toList())
    }
}
