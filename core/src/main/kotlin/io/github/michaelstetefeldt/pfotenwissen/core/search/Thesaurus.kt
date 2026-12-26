package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup

/**
 * The synonym groups of a topic, for [ArticleSearchIndex.build]: a query word also finds the other words of its group
 * ("Schwanz" → "Rute"); how a group works is described at [SynonymGroup].
 *
 * A term is read like a query ([SearchText.queryTerms]): normalized, without filler words, each stem once. A term of one
 * word is looked up by its stem. A term of two words ("zieht an der Leine" → "zieht", "leine") is looked up by both stems,
 * in either order, and only stands for what a query says: it finds the one-word terms of its group. Each term leads to
 * the other one-word terms of its group, or, if the group has [SynonymGroup.to], only to those. A word in several groups
 * finds the words of all of them, but no further: there are no chains from group to group.
 *
 * Making one never throws. Unusable terms (empty, only filler words, more than two words, longer than
 * [MAX_TERM_LENGTH] characters) and groups without a second usable term are skipped, so a broken entry in one pack can
 * never empty the search.
 */
class Thesaurus private constructor(
    /** Per stem of a one-word term: the words it also finds. */
    private val words: Map<String, List<Synonym>>,
    /** Per pair of stems of a two-word term ([pairKey]): the words both together also find. */
    private val pairs: Map<String, SynonymPair>,
) {
    /** True if the thesaurus has no usable group: the search finds what the query says. */
    internal val isEmpty: Boolean get() = words.isEmpty() && pairs.isEmpty()

    internal val hasPairs: Boolean get() = pairs.isNotEmpty()

    /** What a query word with [stem] also finds; empty if no term of the thesaurus has that stem. */
    internal fun synonyms(stem: String): List<Synonym> = words[stem].orEmpty()

    /** What two query words with the stems [first] and [second], in either order, find together; null if no term has both. */
    internal fun pair(first: String, second: String): SynonymPair? = if (pairs.isEmpty()) null else pairs[pairKey(first, second)]

    companion object {
        /** No synonyms: the search finds what the query says. */
        val EMPTY: Thesaurus = Thesaurus(emptyMap(), emptyMap())

        /** The thesaurus of [groups], from all installed packs of one topic in pack order. Never throws. */
        fun of(groups: List<SynonymGroup>): Thesaurus = try {
            build(groups)
        } catch (e: Exception) {
            EMPTY
        }

        /** Longer terms are skipped; the packs allow 60 characters (PackValidator), a word or two. */
        internal const val MAX_TERM_LENGTH = 60

        /** More groups are left out; a pack may have 2 000. */
        internal const val MAX_GROUPS = 10_000

        /** A word finds at most this many others, however many groups it is in. */
        internal const val MAX_SYNONYMS = 32

        private fun build(groups: List<SynonymGroup>): Thesaurus {
            if (groups.isEmpty()) return EMPTY
            val words = HashMap<String, LinkedHashMap<String, Synonym>>()
            val pairs = HashMap<String, Pair<LinkedHashMap<String, Synonym>, Boolean>>()
            for (group in groups.asSequence().take(MAX_GROUPS)) {
                // One broken group (a null where the pack format allows none) is left out, the others stay.
                try {
                    add(group, words, pairs)
                } catch (e: Exception) {
                    continue
                }
            }
            if (words.isEmpty() && pairs.isEmpty()) return EMPTY
            return Thesaurus(
                words.mapValues { it.value.values.toList() },
                pairs.mapValues { (_, value) -> SynonymPair(value.first.values.toList(), separable = value.second) },
            )
        }

        private fun add(
            group: SynonymGroup,
            words: MutableMap<String, LinkedHashMap<String, Synonym>>,
            pairs: MutableMap<String, Pair<LinkedHashMap<String, Synonym>, Boolean>>,
        ) {
            val terms = group.terms.mapNotNull(::read)
            // Two-word terms only stand for what a query says: what is found are one-word terms.
            val ends = if (group.to.isEmpty()) {
                terms.filter { it.words.size == 1 }
            } else {
                group.to.mapNotNull(::read).filter { it.words.size == 1 }
            }.map { Synonym(it.words[0].word, it.words[0].stem, it.label) }
            if (ends.isEmpty()) return
            for (term in terms) {
                val stems = term.words.map { it.stem }
                val found = ends.filter { it.stem !in stems }
                if (found.isEmpty()) continue
                val into = if (stems.size == 1) {
                    words.getOrPut(stems[0]) { LinkedHashMap() }
                } else {
                    val separable = term.words.any { SearchText.isParticle(it.word) }
                    pairs.getOrPut(pairKey(stems[0], stems[1])) { LinkedHashMap<String, Synonym>() to separable }.first
                }
                for (synonym in found) if (into.size < MAX_SYNONYMS) into.putIfAbsent(synonym.stem, synonym)
            }
        }

        /** A term as a query reads it, or null if it cannot be one: too long, no word to search for, more than two. */
        private fun read(text: String): ReadTerm? {
            if (text.length > MAX_TERM_LENGTH) return null
            val words = SearchText.queryTerms(text)
            if (words.size !in 1..2) return null
            return ReadTerm(words, text.trim().split(WHITESPACE).joinToString(" "))
        }

        private val WHITESPACE = Regex("\\s+")

        /** The key of two stems, the same in either order. */
        private fun pairKey(first: String, second: String): String = if (first <= second) "$first $second" else "$second $first"
    }

    private class ReadTerm(val words: List<QueryTerm>, val label: String)
}

/** A word that a query word also finds: normalized [word] and its [stem]; [label] as the pack writes it ("Rute"). */
internal class Synonym(val word: String, val stem: String, val label: String)

/**
 * What two query words find together ([synonyms]). [separable] if one of the two is a particle ("lässt … los", "kommt …
 * zurück"): its verb may stand one word further away.
 */
internal class SynonymPair(val synonyms: List<Synonym>, val separable: Boolean)
