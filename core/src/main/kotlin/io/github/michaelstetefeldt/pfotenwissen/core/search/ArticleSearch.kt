package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import kotlin.math.ln

/** An article as the search reads it. */
data class SearchableArticle(val id: String, val title: String, val teaser: String, val body: ArticleBody)

/** Characters [start] until [end] (exclusive) of a text that match the query, to show them in bold. */
data class MatchRange(val start: Int, val end: Int)

/**
 * One article that matches the query.
 *
 * @property matchedWords how many meaningful query words the article contains; articles with more come first
 * @property titleMatches positions in the original title
 * @property snippet the sentence with the most matches (about [ArticleSearchIndex.SNIPPET_LENGTH] characters),
 *   or the teaser if only the title matches
 * @property snippetMatches positions in [snippet]
 * @property inDeeper the snippet comes from „Mehr Tiefe“, which an article shows folded at first
 */
data class SearchHit(
    val articleId: String,
    val score: Double,
    val matchedWords: Int,
    val titleMatches: List<MatchRange>,
    val snippet: String,
    val snippetMatches: List<MatchRange>,
    val inDeeper: Boolean = false,
)

/**
 * @property words the query words that were searched for (normalized), after two written apart also the word they make
 *   together ("maul", "korb", "maulkorb"); empty if there was nothing to search for
 * @property alsoSearched words of the [Thesaurus] that were searched for as well, as the pack writes them, for the
 *   status line ("auch gesucht: Rute"); each once, none the query already has, empty without a thesaurus
 */
data class SearchResult(val words: List<String>, val hits: List<SearchHit>, val alsoSearched: List<String> = emptyList())

/**
 * Full-text search over background articles: title, teaser, "Das Wichtigste in Kürze", sections with their
 * points, tip and "Mehr Tiefe". Built once when the articles are loaded; a search is fast enough for every keystroke.
 *
 * A query word matches a word of the text when (strongest first)
 * - both are the same word or have the same stem ("Welpe" and "Welpen", "beibringen" and "beizubringen"),
 * - its stem starts the word ("beiß" → "Beißhemmung", "welpe" → "Welpengruppe"); a stem of only 4 letters is no
 *   reliable start, then the word itself has to be one ("recht" does not find "rechnen"),
 * - it is part of a compound word ("Angst" → "Geräuschangst", "Leine" → "Hundeleine"). Where the front is no word of
 *   the articles ("Tisch" in "praktisch", "Spiel" in "Beispiel"), those letters are never counted as found, and they
 *   only weakly match (and are shown in bold) if the word occurs nowhere else,
 * - it is misspelled: from 5 letters one error, from 9 letters two (only if the word itself occurs nowhere). The first
 *   letter has to be right, and short words only allow the most common slips ("Leinne", "Gewiter", "aleine"),
 * - a compound that occurs nowhere is split into known words ("Silvesterangst" → "Silvester", "Angst").
 *
 * Two neighbouring query words that the articles write as one ("Maul Korb" → "Maulkorb") are searched for both ways:
 * an article counts by the reading that fits it better, the two words or that one word, which stands for both.
 *
 * An article scores the sum over the query words of rarity (words in nearly every article, such as "Hund",
 * weigh almost nothing) × quality of the best match × weight of the field it stands in. Articles that contain
 * more meaningful query words come first; equal scores keep the order of [build] (chapter, then article).
 */
class ArticleSearchIndex private constructor(
    private val articles: List<IndexedArticle>,
    /** The vocabulary: every normalized word of all articles, once. */
    private val words: Array<String>,
    private val wordIds: Map<String, Int>,
    private val stemIds: Map<String, IntArray>,
    /** Word ids in alphabetical order of the words, for prefix lookups. */
    private val sorted: IntArray,
    /** Per word: a filler word ("wenn", "aber"), which never counts as a match. */
    private val stopword: BooleanArray,
    /** Per word: the articles it occurs in, and the weight of the strongest field it has there. */
    private val postArticles: Array<IntArray>,
    private val postWeights: Array<FloatArray>,
) {
    /** Number of articles in the index. */
    val size: Int get() = articles.size

    fun search(query: String): SearchResult {
        val distance = PrefixDistance()
        val queryTerms = SearchText.queryTerms(query)
        val joined = writtenApart(queryTerms)
        // The word that two query words written apart make together is searched for as well; it is listed after them.
        val queryWords = queryTerms.flatMapIndexed { k, q -> listOfNotNull(q.word, joined[k - 1]?.word) }
        if (queryTerms.isEmpty() || articles.isEmpty()) return SearchResult(queryWords, emptyList())

        val seenStems = queryTerms.mapTo(HashSet()) { it.stem }
        // Per query word everything it matches; a compound that occurs nowhere can become several terms.
        val wordTerms = queryTerms.map { q -> ArrayList<Term>().also { collect(q.word, q.stem, factor = 1f, depth = 0, it, seenStems, distance) } }
        val joinedTerms = joined.mapValues { (_, j) -> match(j.word, j.stem, factor = 1f, maxTypos = 0, distance) }
        val terms = wordTerms.flatten() + joinedTerms.values

        val n = articles.size
        val total = Tally(n)
        var k = 0
        while (k < queryTerms.size) {
            val together = joinedTerms[k]
            if (together == null) {
                total.add(wordTerms[k])
                k++
            } else {
                // Per article the reading that fits it better: the two words, or the word they make together, which
                // stands for both of them ("Maulkorb" is "Maul" and "Korb", "Leinenziehen" is "Leine" and "ziehen").
                val apart = Tally(n).apply { add(wordTerms[k] + wordTerms[k + 1]) }
                val one = Tally(n).apply { add(listOf(together), count = 2) }
                total.addBetter(apart, one)
                k += 2
            }
        }
        val score = total.score
        val matched = total.matched
        val anyMeaningful = terms.any { it.meaningful }
        // Articles that only contain words found nearly everywhere ("Hund") are no real hits - unless every query word is
        // like that. "Hund pöbelt" finds nothing when "pöbelt" occurs nowhere, instead of every article about dogs.
        val everywhere = !anyMeaningful && terms.all { it.df > 0 }
        val ranked = (0 until n)
            .filter { score[it] > 0.0 && (if (anyMeaningful) matched[it] > 0 else everywhere) }
            .sortedWith(compareByDescending<Int> { matched[it] }.thenByDescending { score[it] }.thenBy { it })

        // Bold only what carries meaning, and the rest only if nothing else matched.
        fun shows(term: Term) = if (anyMeaningful) term.meaningful else term.df > 0
        // Each term marked needs a bit of its own (see [Marks]). In this order: one term of every query word, the other
        // parts of split compounds, the words that two written apart make together. With more terms than bits every query
        // word still keeps its mark. Only parts of split compounds can make that many: query words and joined words alone
        // always fit (see [SearchText.MAX_QUERY_WORDS]).
        val perWord = wordTerms.map { it.filter(::shows) }
        val firstOfEach = perWord.mapNotNull { it.firstOrNull() }
        val shown = (firstOfEach + perWord.flatMap { it.drop(1) } + joinedTerms.values.filter(::shows)).take(MAX_MARKED_TERMS)
        val marks = Marks(words.size, shown)
        return SearchResult(queryWords, ranked.map { a -> hit(a, score[a], matched[a], marks) })
    }

    /**
     * "Maul Korb" → "maulkorb": two neighbouring query words that the articles write as one word, by the index of the
     * first. Speech recognition and quick typing often split compound words. The two words are still searched for on
     * their own: "Leinen ziehen" is just as much about "an der Leine ziehen", "Hunde Spiel" about "Spielen will gelernt
     * sein". Only a word the articles have as it is (or with another ending) counts, not the start or part of a longer
     * one: "Futter verteidigen" stays two words, although "Futterverteidigung" starts with "futterverteidig".
     */
    private fun writtenApart(terms: List<QueryTerm>): Map<Int, QueryTerm> {
        val out = HashMap<Int, QueryTerm>()
        var i = 0
        while (i + 1 < terms.size) {
            val next = terms[i + 1]
            val word = terms[i].word + next.word
            val stem = SearchText.stem(word)
            if (next.follows && (isWord(word) || stemIds[stem]?.any { !stopword[it] } == true)) {
                out[i] = QueryTerm(word, stem)
                i += 2
            } else {
                i++
            }
        }
        return out
    }

    /**
     * Matches [word] against the vocabulary. A word that occurs nowhere is, in this order: split into known words if
     * all parts occur ("Silvesterangst"), taken as misspelled ("Gewiter"), or split as far as the parts are known
     * ("Leinenfürigkeit" → "Leinen").
     */
    private fun collect(
        word: String,
        stem: String,
        factor: Float,
        depth: Int,
        out: MutableList<Term>,
        seenStems: MutableSet<String>,
        distance: PrefixDistance,
    ) {
        val direct = match(word, stem, factor, maxTypos = 0, distance)
        if (direct.df > 0) {
            out += direct
            return
        }
        val parts = if (depth < MAX_SPLIT_DEPTH && word.length >= MIN_COMPOUND) split(word) else null
        fun addParts(parts: List<String>) {
            for (part in parts) {
                val partStem = SearchText.stem(part)
                if (seenStems.add(partStem)) collect(part, partStem, DERIVED, depth + 1, out, seenStems, distance)
            }
        }
        if (parts != null && parts.all(::standsAlone)) return addParts(parts)
        // Spelling errors: none below 5 letters, then one, and two where the stem (the letters that are compared) has
        // at least 9. A stem of up to 5 letters only allows the most common slips (see [PrefixDistance]). The rest of a
        // split compound is only a guess, so it gets one error at most.
        val maxTypos = when {
            stem.length >= TYPO_TWO && depth == 0 -> 2
            word.length >= TYPO_ONE -> 1
            else -> 0
        }
        if (maxTypos > 0) {
            val misspelled = match(word, stem, factor, maxTypos, distance, slipsOnly = stem.length <= TYPO_ONE)
            if (misspelled.df > 0) {
                out += misspelled
                return
            }
        }
        if (parts != null) return addParts(parts)
        out += direct
    }

    /**
     * "silvesterangst" → ["silvester", "angst"]: the longest word of the articles at the front, else the longest start of
     * one at a plausible boundary ("jagdtrieb" → "jagd", from "Jagdverhalten"), then the rest without a linking "s".
     */
    private fun split(word: String): List<String>? {
        val cuts = (word.length - MIN_PART) downTo MIN_PART
        val cut = cuts.firstOrNull { isWord(word.substring(0, it)) }
            ?: cuts.firstOrNull { guessedBoundary(word, it) && startsWord(word.substring(0, it)) }
            ?: return null
        val head = word.substring(0, cut)
        val rest = word.substring(cut)
        // "Pfötchen", "Leinenführigkeit": an ending such as "-chen" or "-igkeit" is no word of its own, the front is enough.
        if (rest in SUFFIXES) return listOf(head)
        val withoutLink = rest.drop(1)
        val tail = if (rest.startsWith('s') && withoutLink.length >= MIN_PART && !standsAlone(rest) && standsAlone(withoutLink)) {
            withoutLink
        } else {
            rest
        }
        return listOf(head, tail)
    }

    /**
     * Where the front of a word is not a word itself, only the start of one, the boundary is a guess. It has to look like
     * one: a vowel in front, and the rest starts with a single consonant ("jagd|trieb", but not "verr|uckt", "schl|udig"
     * or "gefu|mmelt", which would turn a misspelled word into fragments).
     */
    private fun guessedBoundary(word: String, cut: Int): Boolean {
        val next = word[cut]
        return (0 until cut).any { word[it] in VOWELS } && next.isLetter() && next !in VOWELS && word.getOrNull(cut + 1) != next
    }

    private fun isWord(word: String): Boolean = wordIds[word]?.let { !stopword[it] } ?: false

    /** True if [word] or its stem starts a word of the articles - not only somewhere inside a compound ("uckt" in "gedruckt"). */
    private fun standsAlone(word: String): Boolean = startsWord(SearchText.stem(word))

    private fun startsWord(prefix: String): Boolean {
        var found = false
        forEachWithPrefix(prefix) { id -> if (!stopword[id]) found = true }
        return found
    }

    private fun match(q: String, qs: String, factor: Float, maxTypos: Int, distance: PrefixDistance, slipsOnly: Boolean = false): Term {
        val quality = LinkedHashMap<Int, Float>()
        val partAt = HashMap<Int, Int>()
        val loose = HashSet<Int>()
        // Filler words in the text never count: "we" should find "Welpe", not "wenn".
        wordIds[q]?.let { if (!stopword[it]) quality[it] = EXACT }
        stemIds[qs]?.forEach { if (!stopword[it]) quality[it] = EXACT }
        SearchText.zuInfinitive(q)?.let { other -> wordIds[other]?.let { if (!stopword[it]) quality[it] = EXACT } }
        forEachWithPrefix(wordStart(q, qs)) { id -> if (!stopword[id]) quality.putIfAbsent(id, PREFIX) }
        val direct = quality.isNotEmpty()

        if (qs.length >= MIN_PART) {
            for (id in words.indices) {
                if (stopword[id] || id in quality) continue
                val at = partStart(words[id], q, qs)
                if (at >= 0) {
                    val compound = isCompoundHead(words[id].substring(0, at))
                    quality[id] = if (compound) PART else LOOSE_PART
                    if (!compound) loose += id
                    partAt[id] = at
                }
            }
        }
        // Spelling errors only for words that occur nowhere: a real word is not "corrected" into its neighbours.
        // The first letter is rarely wrong, and keeping it stops "aleine" from becoming "kleine" instead of "allein".
        if (!direct && maxTypos > 0) {
            for (id in words.indices) {
                if (stopword[id] || id in quality || words[id][0] != qs[0]) continue
                val d = distance.compute(qs, words[id], maxTypos, slipsOnly)
                if (d <= maxTypos) quality[id] = if (d <= 1) TYPO else TYPO_FAR
            }
        }

        val best = FloatArray(articles.size)
        val found = BooleanArray(articles.size)
        fun post(id: Int, solid: Boolean) {
            val posted = postArticles[id]
            val weights = postWeights[id]
            val q = quality.getValue(id) * factor
            for (j in posted.indices) {
                val v = q * weights[j]
                if (v > best[posted[j]]) best[posted[j]] = v
                if (solid) found[posted[j]] = true
            }
        }
        for (id in quality.keys) if (id !in loose) post(id, solid = true)
        // Letters inside other words ("Tisch" in "praktisch", "Spiel" in "Beispiel") only count where the word is found
        // nowhere else: then they are all there is. Next to the real word they would win points, snippets and bold print.
        val ids = if (found.any { it }) {
            quality.keys.filter { it !in loose }
        } else {
            loose.forEach { post(it, solid = false) }
            quality.keys.toList()
        }
        return Term(ids.toIntArray(), IntArray(ids.size) { partAt[ids[it]] ?: WHOLE }, best, found, articles.size)
    }

    /**
     * What other words must start with to count as forms or compounds of [q]: its stem ("beiss" → "Beißhemmung"). A stem
     * of 4 letters is too short for that ("recht" → "rech" is no "rechnen", "kommt" → "komm" no "Kommando"), then the
     * word without its last letter if 5 remain ("zittern" → "zitter" for "zittert"), else the word as typed.
     */
    private fun wordStart(q: String, qs: String): String = when {
        qs.length > MIN_STEM -> qs
        q.length > MIN_STEM + 1 -> q.dropLast(1)
        else -> q
    }

    /**
     * True if the front of a compound is a word of the articles, perhaps with a linking letter ("Geräusch|angst",
     * "Hunde|spiel", "Liege|platz"). Otherwise the query word is only a string of letters inside another word, as
     * "Tisch" in "praktisch", "rennt" in "getrennt" or "Spiel" in "Beispiel".
     */
    private fun isCompoundHead(head: String): Boolean {
        fun known(w: String) = w.length >= MIN_HEAD && (isWord(w) || stemIds[w]?.any { !stopword[it] } == true)
        return known(head) || LINKS.any { head.endsWith(it) && known(head.dropLast(it.length)) }
    }

    private inline fun forEachWithPrefix(prefix: String, action: (Int) -> Unit) {
        var lo = 0
        var hi = sorted.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (words[sorted[mid]] < prefix) lo = mid + 1 else hi = mid
        }
        while (lo < sorted.size && words[sorted[lo]].startsWith(prefix)) action(sorted[lo++])
    }

    /**
     * Where the query word stands inside the compound [w] (at least [PART_MIN_OFFSET] letters in, so "kleine" is no
     * "Leine"), or -1. The rest of the compound must be the query word itself or an inflected form of its stem:
     * "Leinen" finds "Schleppleine", "zieht" finds "Leinenziehen", but "zieht" does not find "Hundeerziehung".
     */
    private fun partStart(w: String, q: String, qs: String): Int {
        var at = w.indexOf(qs, PART_MIN_OFFSET)
        while (at >= 0) {
            if (w.startsWith(q, at)) return at
            val tail = w.substring(at)
            // A bare stem at the end only counts if the query's ending starts with a vowel ("Ängste" → "Trennungsangst").
            if (SearchText.stem(tail) == qs && (tail != qs || q.getOrNull(qs.length) == 'e')) return at
            at = w.indexOf(qs, at + 1)
        }
        return -1
    }

    private fun hit(a: Int, score: Double, matched: Int, marks: Marks): SearchHit {
        val article = articles[a]
        val titleMatches = marks.ranges(article.title, article.titleTokens)
        var best: Passage? = null
        var bestCount = 0
        var bestWeight = 0.0
        for (passage in article.passages) {
            val found = marks.termsIn(passage.tokens)
            if (found == 0L) continue
            val count = found.countOneBits()
            val weight = marks.idfSum(found)
            val better = best == null || count > bestCount ||
                (count == bestCount && (weight > bestWeight || (weight == bestWeight && passage.rank > best.rank)))
            if (better) {
                best = passage
                bestCount = count
                bestWeight = weight
            }
        }
        val (text, ranges) = if (best != null) {
            best.text to marks.ranges(best.text, best.tokens)
        } else {
            article.teaser to marks.ranges(article.teaser, article.teaserTokens)
        }
        val (snippet, snippetMatches) = shorten(text, ranges)
        return SearchHit(article.id, score, matched, titleMatches, snippet, snippetMatches, inDeeper = best?.field == Field.DEEPER)
    }

    /** One query word (or part of a split compound) with everything it matches. */
    private class Term(
        val ids: IntArray,
        /** Per matched word: where the query word starts inside it, or [WHOLE]. */
        val partAt: IntArray,
        /** Per article: quality × field weight of the best match, 0 if none. */
        val best: FloatArray,
        /** Per article: matched by more than letters inside another word (see [isCompoundHead]). */
        private val found: BooleanArray,
        articleCount: Int,
    ) {
        /** Found somewhere by more than letters inside other words; if not, those letters are all there is and count. */
        val solid: Boolean = found.any { it }

        /** Articles with the word. */
        val df: Int = if (solid) found.count { it } else best.count { it > 0f }
        val idf: Double = ln(1.0 + (articleCount - df + 0.5) / (df + 0.5))
        /** Not found in nearly every article (such words weigh almost nothing and do not count as found). */
        val meaningful: Boolean = df > 0 && df <= MEANINGFUL_SHARE * articleCount

        fun foundIn(article: Int): Boolean = if (solid) found[article] else best[article] > 0f
    }

    /** Per article: how many meaningful query words it contains and its score. */
    private class Tally(articleCount: Int) {
        val matched = IntArray(articleCount)
        val score = DoubleArray(articleCount)

        /** Adds [terms]; each one found counts as [count] query words. */
        fun add(terms: List<Term>, count: Int = 1) {
            for (term in terms) {
                if (term.df == 0) continue
                for (a in score.indices) {
                    val best = term.best[a]
                    if (best <= 0f) continue
                    score[a] += term.idf * best
                    if (term.meaningful && term.foundIn(a)) matched[a] += count
                }
            }
        }

        /** Adds, per article, whichever of [first] and [second] fits it better: more query words, then the higher score. */
        fun addBetter(first: Tally, second: Tally) {
            for (a in score.indices) {
                val secondFits = second.matched[a] > first.matched[a] ||
                    (second.matched[a] == first.matched[a] && second.score[a] > first.score[a])
                val better = if (secondFits) second else first
                matched[a] += better.matched[a]
                score[a] += better.score[a]
            }
        }
    }

    /** Which vocabulary words to show in bold, and for which query word: one bit per term, so at most [MAX_MARKED_TERMS]. */
    private class Marks(vocabularySize: Int, private val terms: List<Term>) {
        private val mask = LongArray(vocabularySize)
        private val partAt = IntArray(vocabularySize) { NONE }

        init {
            // A 65th term would share the bit of the first one.
            require(terms.size <= MAX_MARKED_TERMS) { "${terms.size} terms, at most $MAX_MARKED_TERMS can be marked" }
            terms.forEachIndexed { t, term ->
                val bit = 1L shl t
                for (k in term.ids.indices) {
                    val id = term.ids[k]
                    mask[id] = mask[id] or bit
                    val at = term.partAt[k]
                    partAt[id] = when {
                        at == WHOLE || partAt[id] == WHOLE -> WHOLE
                        partAt[id] == NONE -> at
                        else -> minOf(partAt[id], at)
                    }
                }
            }
        }

        fun termsIn(tokens: Tokens): Long {
            var found = 0L
            for (id in tokens.ids) found = found or mask[id]
            return found
        }

        fun idfSum(found: Long): Double {
            var sum = 0.0
            for (t in terms.indices) if (found and (1L shl t) != 0L) sum += terms[t].idf
            return sum
        }

        /** Positions in the original [text]: the whole word, or from where the query word starts inside a compound. */
        fun ranges(text: String, tokens: Tokens): List<MatchRange> {
            val out = ArrayList<MatchRange>()
            for (k in tokens.ids.indices) {
                val id = tokens.ids[k]
                if (mask[id] == 0L) continue
                val start = tokens.starts[k]
                val end = tokens.ends[k]
                val at = partAt[id]
                val from = if (at <= 0) start else SearchText.normalizedOffsets(text, start, end).getOrElse(at) { start }
                out += MatchRange(from, end)
            }
            return out
        }

        private companion object {
            const val NONE = -2
        }
    }

    /**
     * Edit distance between a word and the closest prefix of another (insert, delete, replace, swap neighbours).
     *
     * With `slipsOnly` only the most common slips cost 1, everything else 2: a double letter typed once or a letter typed
     * twice ("Gewiter", "Leinne"), swapped neighbours ("Biesshemmung") and letters that sound alike ("Klick"/"Click",
     * "Haven"/"Hafen"). Short words need that care: one free error turns "Tricks" into "trinken" and "Nagel" into "nagen".
     */
    private class PrefixDistance {
        private var before = IntArray(0)
        private var previous = IntArray(0)
        private var current = IntArray(0)

        /** At most [max], or [max] + 1 for "further away". */
        fun compute(a: String, b: String, max: Int, slipsOnly: Boolean = false): Int {
            val n = a.length
            val m = minOf(b.length, n + max)
            val far = max + 1
            if (m < n - max) return far
            if (current.size < m + 1) {
                before = IntArray(m + 1)
                previous = IntArray(m + 1)
                current = IntArray(m + 1)
            }
            previous[0] = 0
            for (j in 1..m) previous[j] = previous[j - 1] + gapCost(b, j - 1, slipsOnly)
            var edge = 0
            for (i in 1..n) {
                current.fill(far, 0, m + 1)
                edge += gapCost(a, i - 1, slipsOnly)
                current[0] = edge
                var rowMin = edge
                for (j in maxOf(1, i - max)..minOf(m, i + max)) {
                    val replace = if (a[i - 1] == b[j - 1]) 0 else replaceCost(a[i - 1], b[j - 1], slipsOnly)
                    var v = minOf(previous[j] + gapCost(a, i - 1, slipsOnly), current[j - 1] + gapCost(b, j - 1, slipsOnly), previous[j - 1] + replace)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, before[j - 2] + 1)
                    current[j] = v
                    if (v < rowMin) rowMin = v
                }
                if (rowMin > max) return far
                val spare = before
                before = previous
                previous = current
                current = spare
            }
            var best = far
            for (j in maxOf(0, n - max)..m) if (previous[j] < best) best = previous[j]
            return minOf(best, far)
        }

        /** Leaving out or adding the letter at [k] of [s]: a slip if it doubles a neighbour. */
        private fun gapCost(s: String, k: Int, slipsOnly: Boolean): Int =
            if (!slipsOnly || (k > 0 && s[k - 1] == s[k]) || (k + 1 < s.length && s[k + 1] == s[k])) 1 else 2

        private fun replaceCost(x: Char, y: Char, slipsOnly: Boolean): Int =
            if (!slipsOnly || SOUND_ALIKE.any { (it[0] == x && it[1] == y) || (it[0] == y && it[1] == x) }) 1 else 2

        private companion object {
            /** Letters that are easily confused when writing a word as it sounds. */
            val SOUND_ALIKE = listOf("ck", "cz", "fv", "vw", "sz", "dt", "bp", "gk", "iy")
        }
    }

    /** Collects the vocabulary and, per word, the articles it occurs in. */
    private class Vocabulary {
        private val ids = HashMap<String, Int>()
        private val words = ArrayList<String>()
        private val postArticles = ArrayList<IntArray>()
        private val postWeights = ArrayList<FloatArray>()
        private val postSizes = ArrayList<Int>()
        private val current = HashMap<Int, Float>()

        fun tokens(text: String): Tokens {
            val list = SearchText.tokens(text)
            val idsOut = IntArray(list.size)
            val starts = IntArray(list.size)
            val ends = IntArray(list.size)
            list.forEachIndexed { k, token ->
                idsOut[k] = ids.getOrPut(token.word) {
                    words += token.word
                    postArticles += IntArray(2)
                    postWeights += FloatArray(2)
                    postSizes += 0
                    words.size - 1
                }
                starts[k] = token.start
                ends[k] = token.end
            }
            return Tokens(idsOut, starts, ends)
        }

        /** Remembers the strongest field of each word in the current article. */
        fun post(tokens: Tokens, weight: Float) {
            for (id in tokens.ids) {
                if (weight > (current[id] ?: 0f)) current[id] = weight
            }
        }

        fun endArticle(article: Int) {
            for ((id, weight) in current) {
                val size = postSizes[id]
                if (size == postArticles[id].size) {
                    postArticles[id] = postArticles[id].copyOf(size * 2)
                    postWeights[id] = postWeights[id].copyOf(size * 2)
                }
                postArticles[id][size] = article
                postWeights[id][size] = weight
                postSizes[id] = size + 1
            }
            current.clear()
        }

        fun finish(articles: List<IndexedArticle>): ArticleSearchIndex {
            val wordArray = words.toTypedArray()
            val stems = Array(wordArray.size) { SearchText.stem(wordArray[it]) }
            val stemIds = HashMap<String, MutableList<Int>>()
            stems.forEachIndexed { id, stem -> stemIds.getOrPut(stem) { ArrayList(1) } += id }
            val sorted = wordArray.indices.sortedBy { wordArray[it] }.toIntArray()
            // Postings are filled in article order, so they stay sorted by article.
            val articlesOut = Array(wordArray.size) { postArticles[it].copyOf(postSizes[it]) }
            val weightsOut = Array(wordArray.size) { postWeights[it].copyOf(postSizes[it]) }
            val stopwords = BooleanArray(wordArray.size) { SearchText.isStopword(wordArray[it]) }
            return ArticleSearchIndex(
                articles, wordArray, HashMap(ids), stemIds.mapValues { it.value.toIntArray() }, sorted, stopwords, articlesOut, weightsOut,
            )
        }
    }

    companion object {
        /** Snippets are cut to about this many characters (whole words, with "…"). */
        const val SNIPPET_LENGTH = 160

        /** At most this many terms of a query are marked in bold, one bit of a [Long] each. */
        internal const val MAX_MARKED_TERMS = Long.SIZE_BITS

        /** How much of a long sentence stays in front of the first match. */
        private const val SNIPPET_LEAD = 30

        private const val EXACT = 1f
        private const val PREFIX = 0.8f
        private const val TYPO = 0.6f
        private const val PART = 0.5f
        private const val TYPO_FAR = 0.45f

        /** A query word that is only a string of letters inside another word ("Tisch" in "praktisch"). */
        private const val LOOSE_PART = 0.25f

        /** Parts of a split compound are a little weaker than words the user typed as they are. */
        private const val DERIVED = 0.8f

        private const val TYPO_ONE = 5
        private const val TYPO_TWO = 9
        private const val MIN_PART = 4
        private const val MIN_STEM = SearchText.MIN_STEM
        private const val PART_MIN_OFFSET = 3
        private const val MIN_COMPOUND = 8
        private const val MAX_SPLIT_DEPTH = 2
        private const val MEANINGFUL_SHARE = 0.8
        private const val WHOLE = -1

        /** Vowels of normalized words (umlauts are already plain vowels). */
        private const val VOWELS = "aeiouy"

        /** Shortest front of a compound that counts as a word ("Tier|arzt"). */
        private const val MIN_HEAD = 3

        /** Linking letters between the parts of a compound ("Trennung|s|angst", "Hunde|n|..."). */
        private val LINKS = arrayOf("s", "es", "n", "en", "e", "er", "ns")

        /** Endings that make new words but are no words themselves ("Pfötchen", "Führigkeit", "ängstlich"). */
        private val SUFFIXES = setOf(
            "chen", "heit", "keit", "igkeit", "lichkeit", "schaft", "haft", "ungen", "linge", "nisse",
            "lich", "liche", "lichen", "licher", "liches", "isch", "ische", "ischen", "ischer", "isches",
        )

        val EMPTY: ArticleSearchIndex = build(emptyList())

        /**
         * Builds the index; [articles] in display order (chapter, then article), which also breaks ties. [thesaurus]: the
         * synonym groups of the topic (not used by the search yet).
         */
        fun build(articles: List<SearchableArticle>, thesaurus: Thesaurus = Thesaurus.EMPTY): ArticleSearchIndex {
            val vocabulary = Vocabulary()
            val indexed = articles.mapIndexed { a, article -> index(a, article, vocabulary) }
            return vocabulary.finish(indexed)
        }

        private fun index(a: Int, article: SearchableArticle, vocabulary: Vocabulary): IndexedArticle {
            val passages = ArrayList<Passage>()
            fun add(field: Field, text: String, heading: Boolean = false) {
                for (sentence in if (heading) listOf(text.trim()) else sentences(text)) {
                    if (sentence.isNotEmpty()) passages += Passage(field, heading, sentence, vocabulary.tokens(sentence))
                }
            }
            val body = article.body
            add(Field.TEASER, article.teaser)
            body.summary.forEach { add(Field.SUMMARY, it) }
            for (section in body.sections) {
                add(Field.HEADING, section.heading, heading = true)
                add(Field.TEXT, section.text)
                section.points.forEach { add(Field.TEXT, it) }
            }
            add(Field.TIP, body.tip)
            for (section in body.deeper) {
                add(Field.DEEPER, section.heading, heading = true)
                add(Field.DEEPER, section.text)
                section.points.forEach { add(Field.DEEPER, it) }
            }
            val title = vocabulary.tokens(article.title)
            vocabulary.post(title, Field.TITLE.weight)
            passages.forEach { vocabulary.post(it.tokens, it.field.weight) }
            vocabulary.endArticle(a)
            return IndexedArticle(article.id, article.title, title, article.teaser, vocabulary.tokens(article.teaser), passages)
        }

        /** Splits at ".", "!" and "?" followed by a space; "14. Lebenswoche" stays together. */
        internal fun sentences(text: String): List<String> {
            val out = ArrayList<String>()
            var start = 0
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '.' || c == '!' || c == '?') {
                    var end = i + 1
                    while (end < text.length && text[end] in CLOSING) end++
                    val ordinal = c == '.' && i > 0 && text[i - 1].isDigit()
                    if (!ordinal && (end == text.length || text[end].isWhitespace())) {
                        text.substring(start, end).trim().takeIf { it.isNotEmpty() }?.let(out::add)
                        start = end
                        i = end
                        continue
                    }
                }
                i++
            }
            text.substring(start).trim().takeIf { it.isNotEmpty() }?.let(out::add)
            return out
        }

        private const val CLOSING = "“”\"’'»«)]"

        /** Cuts a long sentence to whole words around its first match and marks the cuts with "…". */
        internal fun shorten(text: String, ranges: List<MatchRange>): Pair<String, List<MatchRange>> {
            if (text.length <= SNIPPET_LENGTH) return text to ranges
            val first = ranges.firstOrNull()?.start ?: 0
            val anchor = wordStartAtOrBefore(text, first)
            var from = if (anchor <= SNIPPET_LEAD) 0 else wordStartAtOrAfter(text, anchor - SNIPPET_LEAD, anchor)
            var to = from + SNIPPET_LENGTH
            if (to >= text.length) {
                // Near the end: use the full length by starting earlier.
                to = text.length
                from = if (text.length - SNIPPET_LENGTH <= 0) 0 else wordStartAtOrAfter(text, text.length - SNIPPET_LENGTH, anchor)
            } else {
                to = wordEndAtOrBefore(text, to, ranges.firstOrNull()?.end ?: (from + 1))
            }
            // No dangling punctuation next to the "…".
            while (to < text.length && to > from && (text[to - 1].isWhitespace() || text[to - 1] in DANGLING)) to--
            val prefix = if (from > 0) "… " else ""
            val suffix = if (to < text.length) " …" else ""
            val shifted = ranges.filter { it.start >= from && it.end <= to }.map { MatchRange(it.start - from + prefix.length, it.end - from + prefix.length) }
            return prefix + text.substring(from, to) + suffix to shifted
        }

        private const val DANGLING = ",;:–-"

        private fun wordStartAtOrBefore(text: String, index: Int): Int {
            var i = index.coerceIn(0, text.length)
            while (i > 0 && !text[i - 1].isWhitespace()) i--
            return i
        }

        /** The first word start at or after [index], but never after [limit]. */
        private fun wordStartAtOrAfter(text: String, index: Int, limit: Int): Int {
            var i = index.coerceIn(0, limit)
            if (i == 0 || text[i - 1].isWhitespace()) return i
            while (i < limit && !text[i].isWhitespace()) i++
            while (i < limit && text[i].isWhitespace()) i++
            return i
        }

        /** The last word end at or before [index], but never before [limit]. */
        private fun wordEndAtOrBefore(text: String, index: Int, limit: Int): Int {
            var i = index.coerceAtMost(text.length)
            if (i == text.length || text[i].isWhitespace()) return i
            while (i > limit && !text[i - 1].isWhitespace()) i--
            return if (i <= limit) index.coerceAtLeast(limit) else i
        }
    }
}

/** Where a passage stands; a word counts by the strongest field it has in an article. */
internal enum class Field(val weight: Float) {
    TITLE(10f),
    TEASER(6f),
    SUMMARY(6f),
    HEADING(4.5f),
    TIP(3.5f),
    TEXT(2.5f),
    DEEPER(1f),
}

/** The words of a text: vocabulary ids and positions in the original text. */
internal class Tokens(val ids: IntArray, val starts: IntArray, val ends: IntArray)

/** A sentence (or heading) of an article, a candidate for the snippet. */
internal class Passage(val field: Field, heading: Boolean, val text: String, val tokens: Tokens) {
    /** Preference as a snippet when two passages match equally well; headings are the last resort. */
    val rank: Float = if (heading) 0f else field.weight
}

internal class IndexedArticle(
    val id: String,
    val title: String,
    val titleTokens: Tokens,
    val teaser: String,
    val teaserTokens: Tokens,
    val passages: List<Passage>,
)
