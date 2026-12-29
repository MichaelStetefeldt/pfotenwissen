package io.github.michaelstetefeldt.pfotenwissen.core.search

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import java.util.concurrent.ConcurrentHashMap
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
 * @property alsoSearched words of the [Thesaurus] that were searched for as well and found in the articles, as the pack
 *   writes them, for the status line ("auch gesucht: Rute"); each once, none the query already has, empty without a
 *   thesaurus. Other forms of the same word ("fressen" for "frisst") are no such words.
 */
data class SearchResult(val words: List<String>, val hits: List<SearchHit>, val alsoSearched: List<String> = emptyList())

/**
 * Full-text search over background articles: title, teaser, "Das Wichtigste in Kürze", sections with their
 * points, tip and "Mehr Tiefe". Built once when the articles are loaded; a search is fast enough for every keystroke.
 *
 * A query word matches a word of the text when (strongest first)
 * - both are the same word or have the same stem ("Welpe" and "Welpen", "beibringen" and "beizubringen"), or are forms
 *   of the same verb ("frisst" and "fressen", see [SearchText.wordForms]; "springt … an" and "anspringen", see
 *   [SearchText.separableVerbs]),
 * - its stem starts the word ("beiß" → "Beißhemmung", "welpe" → "Welpengruppe"); a stem of only 4 letters is no
 *   reliable start, then the word itself has to be one ("recht" does not find "rechnen"). The other forms of a strong
 *   verb are no start of words either, those would be words of other verbs ("lesen" finds "liest", but no "ließen"),
 * - it is part of a compound word ("Angst" → "Geräuschangst", "Leine" → "Hundeleine"). Where the front is no word of
 *   the articles ("Tisch" in "praktisch", "Spiel" in "Beispiel"), those letters are never counted as found, and they
 *   only weakly match (and are shown in bold) if the word occurs nowhere else,
 * - the [Thesaurus] of the topic has the word for it ("Schwanz" → "Rute"), at half the strength of the word itself: in
 *   the same field the word itself comes first, a synonym in the title still beats the word itself in „Mehr Tiefe“; a
 *   synonym only counts where it stands as a word, never as letters inside another ("Hase" in "Lernphase"),
 * - it is misspelled: from 5 letters one error, from 9 letters two (only if the word itself occurs nowhere and the
 *   thesaurus has no word for it). The first letter has to be right, and short words only allow the most common slips
 *   ("Leinne", "Gewiter", "aleine"). The thesaurus words of the word it is taken for count too, as much weaker as the
 *   error makes it ("Leinenfürigkeit" → "Leinenführigkeit" → "Leinentraining"),
 * - a compound that occurs nowhere is split into known words ("Silvesterangst" → "Silvester", "Angst"), words of the
 *   thesaurus included ("Schwanzwedeln" → "Schwanz", which finds "Rute").
 *
 * What a query word finds through other words (forms, synonyms) counts as that query word: once for the ranking, with
 * one bold mark, and the synonym is shown in bold where it stands.
 *
 * Two neighbouring query words that the articles write as one ("Maul Korb" → "Maulkorb") are searched for both ways:
 * an article counts by the reading that fits it better, the two words or that one word, which stands for both. The same
 * goes for two query words that a two-word term of the thesaurus has ("zieht an der Leine" → "Leinenführigkeit"), also
 * in other forms ("frisst Kot" for "Kot fressen").
 *
 * An article scores the sum over the query words of rarity (words in nearly every article, such as "Hund",
 * weigh almost nothing) × quality of the best match × weight of the field it stands in. Articles that contain
 * more meaningful query words come first; equal scores keep the order of [build] (chapter, then article).
 *
 * Searching is safe from several threads at once. The thesaurus comes from the packs: should it ever break a search,
 * the query is searched for without it.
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
    /** The synonym groups of the topic. */
    private val thesaurus: Thesaurus,
) {
    /** Number of articles in the index. */
    val size: Int get() = articles.size

    /**
     * What a word other than the one typed matches, at full strength: a synonym, another form of a verb, a separable verb
     * (the forms of strong verbs that are no infinitive are in [formTerms]). Matching a word goes once over the whole
     * vocabulary, so each is matched once per index and kept, for searches on any thread. Only words of the thesaurus,
     * of the fixed list of verb forms and words the articles know get here.
     */
    private val alternativeTerms = ConcurrentHashMap<String, Term>()

    /** The same for forms of strong verbs that are no infinitive ("liest", "lies"): they start no words ([formTerm]). */
    private val formTerms = ConcurrentHashMap<String, Term>()

    /** This index without the thesaurus, should the thesaurus break a search ([search]); everything else is shared. */
    private val withoutThesaurus: ArticleSearchIndex by lazy {
        ArticleSearchIndex(articles, words, wordIds, stemIds, sorted, stopword, postArticles, postWeights, Thesaurus.EMPTY)
    }

    /**
     * The articles that match [query], best first. The thesaurus comes from the packs and is only read here: should it
     * ever break a search, the query is searched for again without it. That search loses the synonyms of every group,
     * not only those of a broken one, but still finds what its own words find.
     */
    fun search(query: String): SearchResult = try {
        find(query)
    } catch (e: RuntimeException) {
        if (thesaurus.isEmpty) throw e
        withoutThesaurus.find(query)
    }

    /**
     * [search] without the second try: what [query] finds with the thesaurus as it is, or the error that breaks the
     * search. For tests, as [search] would hide that error.
     */
    internal fun find(query: String): SearchResult {
        val distance = PrefixDistance()
        val queryTerms = SearchText.queryTerms(query)
        val joined = writtenApart(queryTerms)
        // The word that two query words written apart make together is searched for as well; it is listed after them.
        val queryWords = queryTerms.flatMapIndexed { k, q -> listOfNotNull(q.word, joined[k - 1]?.word) }
        if (queryTerms.isEmpty() || articles.isEmpty()) return SearchResult(queryWords, emptyList())

        val seenStems = queryTerms.mapTo(HashSet()) { it.stem }
        // Words of the thesaurus that were searched for as well, by stem, as the pack writes them.
        val also = LinkedHashMap<String, String>()
        // Stems of the alternatives a query word took, and which one (its index): one word of an article never counts for
        // two query words.
        val claimed = HashMap<String, Int>()
        val verbs = separableVerbs(query, queryTerms)
        // Per query word everything it matches; a compound that occurs nowhere can become several terms.
        val wordTerms = queryTerms.mapIndexed { k, q ->
            ArrayList<Term>().also { collect(q.word, q.stem, factor = 1f, depth = 0, it, seenStems, distance, also, claimed, k, verbs[k].orEmpty()) }
        }
        // The readings of two words compete with the words on their own (see below), so they may use any alternative.
        val joinedTerms = joined.mapValues { (k, j) ->
            withAlternatives(match(j.word, j.stem, factor = 1f, maxTypos = 0, distance), alternatives(j.word, j.stem, 1f, seenStems, HashMap(), k), also)
        }
        val pairs = thesaurusPairs(queryTerms, joined, verbs, seenStems, claimed, also)
        val terms = wordTerms.flatten() + joinedTerms.values + pairs.values.map { it.second }

        // Two query words that also make one reading: written apart ("Maul Korb"), or a two-word term of the thesaurus.
        val readings = HashMap<Int, Pair<Int, Term>>(pairs)
        for ((k, together) in joinedTerms) readings[k] = (k + 1) to together
        val second = BooleanArray(queryTerms.size)
        for ((j, _) in readings.values) second[j] = true

        val n = articles.size
        val total = Tally(n)
        for (k in queryTerms.indices) {
            if (second[k]) continue
            val reading = readings[k]
            if (reading == null) {
                total.add(wordTerms[k])
            } else {
                // Per article the reading that fits it better: the two words, or the word they make together, which
                // stands for both of them ("Maulkorb" is "Maul" and "Korb", "Leinenziehen" is "Leine" and "ziehen").
                val (j, together) = reading
                val apart = Tally(n).apply { add(wordTerms[k] + wordTerms[j]) }
                val one = Tally(n).apply { add(listOf(together), count = 2) }
                total.addBetter(apart, one)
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
        // Each term marked needs a bit of its own (see [Marks]); the alternatives of a query word share its bit. In this
        // order: one term of every query word, the other parts of split compounds, the words that two written apart make
        // together and the two-word terms of the thesaurus. With more terms than bits every query word still keeps its mark.
        // Only parts of split compounds can make that many: query words and readings of two words alone always fit, as no
        // query word is part of two such readings (see [SearchText.MAX_QUERY_WORDS]).
        val perWord = wordTerms.map { it.filter(::shows) }
        val firstOfEach = perWord.mapNotNull { it.firstOrNull() }
        val together = joinedTerms.values + pairs.values.map { it.second }
        val shown = (firstOfEach + perWord.flatMap { it.drop(1) } + together.filter(::shows)).take(MAX_MARKED_TERMS)
        val marks = Marks(words.size, shown)
        return SearchResult(queryWords, ranked.map { a -> hit(a, score[a], matched[a], marks) }, also.values.toList())
    }

    /**
     * Two query words that a two-word term of the thesaurus has, in either order, by the index of the first: the second
     * and what the term finds. Neighbours only, filler words between them do not count ("zieht an der Leine"); for a
     * separable verb one other word may stand between them ("lässt den Ball nicht los"). As for a word alone, a term
     * also counts for the other forms of its words ([sameWord]: "frisst Kot" for "Kot fressen"). Words written apart
     * ([joined]) come first: a pair only takes words that are still free. Of what the term finds, a pair leaves out what
     * another query word took ([claimed]), which counts for that word; what its own two words took it may use, as it
     * competes with them (see [search]).
     */
    private fun thesaurusPairs(
        terms: List<QueryTerm>,
        joined: Map<Int, QueryTerm>,
        verbs: Map<Int, List<String>>,
        seenStems: Set<String>,
        claimed: MutableMap<String, Int>,
        also: MutableMap<String, String>,
    ): Map<Int, Pair<Int, Term>> {
        if (!thesaurus.hasPairs || terms.size < 2) return emptyMap()
        val taken = BooleanArray(terms.size)
        for (k in joined.keys) {
            taken[k] = true
            taken[k + 1] = true
        }
        // The stems a query word is looked up by: its own, then those of its other forms.
        val keys = terms.mapIndexed { k, q -> (listOf(q.stem) + sameWord(q.word, verbs[k].orEmpty()).map(SearchText::stem)).distinct() }
        val out = HashMap<Int, Pair<Int, Term>>()
        for (i in terms.indices) {
            if (taken[i]) continue
            for (j in i + 1..minOf(i + MAX_SEPARABLE_GAP, terms.lastIndex)) {
                if (taken[j]) continue
                val gap = terms[j].position - terms[i].position
                val synonyms = LinkedHashMap<String, Synonym>()
                for (a in keys[i]) {
                    for (b in keys[j]) {
                        val pair = thesaurus.pair(a, b) ?: continue
                        if (gap > (if (pair.separable) MAX_SEPARABLE_GAP else 1)) continue
                        for (synonym in pair.synonyms) synonyms.putIfAbsent(synonym.stem, synonym)
                    }
                }
                val used = ArrayList<Alternative>()
                for (synonym in synonyms.values) {
                    val by = claimed[synonym.stem]
                    if (synonym.stem in seenStems || (by != null && by != i && by != j)) continue
                    val term = alternativeTerm(synonym.word)
                    if (term.solid && mixable(term)) used += Alternative(term, SYNONYM, synonym.stem, synonym)
                }
                if (used.isEmpty()) continue
                for (alternative in used) {
                    claimed.putIfAbsent(alternative.stem, i)
                    alternative.synonym?.let { also.putIfAbsent(it.stem, it.label) }
                }
                out[i] = j to merge(used, atLeastMeaningful = false)
                taken[i] = true
                taken[j] = true
                break
            }
        }
        return out
    }

    /**
     * Per query word (by index), the separable verbs it may be part of: "springt … an" → "anspringt"; "gibt … her" →
     * "hergibt", for "her", as "gibt" is no query word. Only verbs the articles know, perhaps in another form
     * ("hergeben"), or the thesaurus does.
     */
    private fun separableVerbs(query: String, terms: List<QueryTerm>): Map<Int, List<String>> {
        val verbs = SearchText.separableVerbs(query)
        if (verbs.isEmpty()) return emptyMap()
        val byStem = HashMap<String, Int>()
        terms.forEachIndexed { k, term -> byStem.putIfAbsent(term.stem, k) }
        val out = HashMap<Int, MutableList<String>>()
        for (verb in verbs) {
            for (word in verb.words) {
                val k = byStem[SearchText.stem(word)] ?: byStem[SearchText.stem(verb.particle)] ?: continue
                val candidate = verb.particle + word
                if (!knowsVerb(candidate) && SearchText.wordForms(candidate).none(::knowsVerb) && !thesaurusFinds(candidate)) continue
                val list = out.getOrPut(k) { ArrayList() }
                if (candidate !in list) list += candidate
            }
        }
        return out
    }

    /**
     * What a query word also finds, besides itself: the same word in another form at full strength ([sameWord]; the forms
     * of a strong verb only as words, see [formTerm]), then the words the thesaurus has for any of them, at [SYNONYM].
     * Left out: words that find nothing or only letters inside other words ("Hase" in "Lernphase", a guess like a
     * spelling error), words another query word stands for ("Rute Schwanz" counts once), words a query word took already
     * ([claimed], which gets the stems of those used here, as taken by the query word [owner]), and words in nearly every
     * article, which would make the query word worthless ("Hund" for "Leine").
     */
    private fun alternatives(
        word: String,
        stem: String,
        factor: Float,
        seenStems: Set<String>,
        claimed: MutableMap<String, Int>,
        owner: Int,
        verbs: List<String> = emptyList(),
    ): Alternatives {
        // The same word in another form; then the synonyms of the word and of those forms, unless already there.
        val same = sameWord(word, verbs)
        if (same.isEmpty() && thesaurus.isEmpty) return Alternatives.NONE
        val synonyms = LinkedHashMap<String, Synonym>()
        if (!thesaurus.isEmpty) {
            for (key in listOf(stem) + same.map(SearchText::stem)) {
                for (synonym in thesaurus.synonyms(key)) if (synonym.word !in same) synonyms.putIfAbsent(synonym.word, synonym)
            }
        }
        var known = false
        val used = ArrayList<Alternative>()
        for (w in same + synonyms.keys) {
            val synonym = synonyms[w]
            val s = synonym?.stem ?: SearchText.stem(w)
            if (s == stem) continue
            // A separable verb still finds the words its stem starts, forms the light stem does not join ("biete … an" →
            // "anbiete" → "anbietet", "kündigt … an" → "Ankündigung").
            val term = if (synonym == null && w !in verbs) formTerm(w) else alternativeTerm(w)
            if (!term.solid) continue
            known = true
            if (s in seenStems || s in claimed || !mixable(term)) continue
            used += Alternative(term, factor * (if (synonym == null) SAME_WORD else SYNONYM), s, synonym)
        }
        for (alternative in used) claimed.putIfAbsent(alternative.stem, owner)
        return if (used.isEmpty() && !known) Alternatives.NONE else Alternatives(used, known)
    }

    /**
     * [word] in its other forms: those of a strong verb ([SearchText.wordForms]), and the separable verbs [verbs] it may
     * be part of, with theirs ("springt … an" → "anspringt").
     */
    private fun sameWord(word: String, verbs: List<String>): Set<String> {
        val same = LinkedHashSet<String>(SearchText.wordForms(word))
        for (verb in verbs) {
            same += verb
            same += SearchText.wordForms(verb)
        }
        return same
    }

    /** [own] with the [alternatives] that were found mixed in; the synonyms among them are noted in [also]. */
    private fun withAlternatives(own: Term, alternatives: Alternatives, also: MutableMap<String, String>): Term {
        if (alternatives.used.isEmpty()) return own
        for (alternative in alternatives.used) alternative.synonym?.let { also.putIfAbsent(it.stem, it.label) }
        return merge(listOf(Alternative(own, 1f, "")) + alternatives.used, atLeastMeaningful = own.meaningful)
    }

    /**
     * One term of several: per article the best match of any of them, found where any of them is found, and df from all of
     * them together. Letters inside other words only count if none of them is found otherwise (see [match]). Meaningful at
     * least if [atLeastMeaningful]: what a query word finds as well never makes it count less than it did alone.
     */
    private fun merge(parts: List<Alternative>, atLeastMeaningful: Boolean): Term {
        val n = articles.size
        val solid = parts.any { it.term.solid }
        val best = FloatArray(n)
        val found = BooleanArray(n)
        val partAt = LinkedHashMap<Int, Int>()
        for (part in parts) {
            val term = part.term
            if (term.df == 0 || (solid && !term.solid)) continue
            for (a in 0 until n) {
                val v = term.best[a] * part.factor
                if (v > best[a]) best[a] = v
                if (solid && term.foundIn(a)) found[a] = true
            }
            for (k in term.ids.indices) {
                val id = term.ids[k]
                val at = term.partAt[k]
                val before = partAt[id]
                partAt[id] = if (before == null) at else if (before == WHOLE || at == WHOLE) WHOLE else minOf(before, at)
            }
        }
        val ids = partAt.keys.toIntArray()
        return Term(ids, IntArray(ids.size) { partAt.getValue(ids[it]) }, best, found, n, atLeastMeaningful)
    }

    /** What [word] matches, at factor 1 and without spelling errors, matched once per index. */
    private fun alternativeTerm(word: String): Term =
        alternativeTerms.computeIfAbsent(word) { match(it, SearchText.stem(it), factor = 1f, maxTypos = 0, PrefixDistance()) }

    /**
     * What another form of a strong verb matches ([SearchText.wordForms]): the infinitive like [alternativeTerm]. Any
     * other form ("liest", "lies", "misst", "sticht") only as the word itself, with another ending or as part of a
     * compound, never as the start of a longer word: that would be a word of another verb, or of none ("ließen",
     * "Misstrauen", "Stichprobe"). The fixed list has all the forms that count.
     */
    private fun formTerm(word: String): Term = if (word.endsWith('n')) {
        alternativeTerm(word)
    } else {
        formTerms.computeIfAbsent(word) { match(it, SearchText.stem(it), factor = 1f, maxTypos = 0, PrefixDistance(), starts = false) }
    }

    /** An alternative found in nearly every article is not mixed in: it would make its query word count for nothing. */
    private fun mixable(term: Term): Boolean = term.df <= MEANINGFUL_SHARE * articles.size

    /** True if the thesaurus has words for [word] that the articles have ("Schwanz" → "Rute"), see [finds]. */
    private fun thesaurusFinds(word: String): Boolean =
        !thesaurus.isEmpty && thesaurus.synonyms(SearchText.stem(word)).any { alternativeTerm(it.word).solid }

    /** True if the articles have [word] as it is or with another ending, not only as the start or part of a longer one. */
    private fun hasWord(word: String): Boolean = isWord(word) || stemIds[SearchText.stem(word)]?.any { !stopword[it] } == true

    /** A verb the articles have, also as the infinitive with zu ([hasWord]; "herzugeben" for "hergeben"). */
    private fun knowsVerb(word: String): Boolean = hasWord(word) || SearchText.zuInfinitive(word)?.let(::hasWord) == true

    /**
     * True if [word] in this index finds what a word of the thesaurus has to find to be of use: it occurs in an article, as
     * it is, with another ending, at the start of a word or as part of a compound. Letters inside another word ("Hase" in
     * "Lernphase") are not enough, the search does not use them for a synonym. For checking the groups of the packs of
     * a topic.
     */
    internal fun finds(word: String): Boolean {
        val terms = SearchText.queryTerms(word)
        return terms.size == 1 && alternativeTerm(terms[0].word).solid
    }

    /**
     * "Maul Korb" → "maulkorb": two neighbouring query words that the articles write as one word, by the index of the
     * first. Speech recognition and quick typing often split compound words. The two words are still searched for on
     * their own: "Leinen ziehen" is just as much about "an der Leine ziehen", "Hunde Spiel" about "Spielen will gelernt
     * sein". Only a word the articles have as it is (or with another ending) counts, not the start or part of a longer
     * one: "Futter verteidigen" stays two words, although "Futterverteidigung" starts with "futterverteidig". A word the
     * thesaurus has for words the articles have counts too ("Hunde Baby" → "Hundebaby" → "Welpe").
     */
    private fun writtenApart(terms: List<QueryTerm>): Map<Int, QueryTerm> {
        val out = HashMap<Int, QueryTerm>()
        var i = 0
        while (i + 1 < terms.size) {
            val next = terms[i + 1]
            val word = terms[i].word + next.word
            val stem = SearchText.stem(word)
            if (next.follows && (hasWord(word) || thesaurusFinds(word))) {
                out[i] = QueryTerm(word, stem)
                i += 2
            } else {
                i++
            }
        }
        return out
    }

    /**
     * Matches [word] against the vocabulary, together with its [alternatives] ([verbs]: separable verbs it may be part of).
     * A word that occurs nowhere, and that the thesaurus does not know either, is, in this order: split into known words if
     * all parts occur ("Silvesterangst"), taken as misspelled ("Gewiter"), or split as far as the parts are known
     * ("Leinenfürigkeit" → "Leinen", where no article has "Leinenführigkeit"). The parts of a split word get their
     * alternatives as well, a little weaker ([DERIVED]): "Schwanzwedeln" → "Schwanz" → "Rute"; so does a misspelled word,
     * the synonyms of the word it is taken for ([correctedAlternatives]). What they take counts as taken by the query word
     * [owner].
     */
    private fun collect(
        word: String,
        stem: String,
        factor: Float,
        depth: Int,
        out: MutableList<Term>,
        seenStems: MutableSet<String>,
        distance: PrefixDistance,
        also: MutableMap<String, String>,
        claimed: MutableMap<String, Int>,
        owner: Int,
        verbs: List<String> = emptyList(),
    ) {
        val direct = match(word, stem, factor, maxTypos = 0, distance)
        val alternatives = alternatives(word, stem, factor, seenStems, claimed, owner, verbs)
        // The thesaurus before guesses: a word it knows is neither misspelled nor a compound ("Schwanz" is no "schwankt").
        if (direct.df > 0 || alternatives.known) {
            out += withAlternatives(direct, alternatives, also)
            return
        }
        val parts = if (depth < MAX_SPLIT_DEPTH && word.length >= MIN_COMPOUND) split(word) else null
        fun addParts(parts: List<String>) {
            for (part in parts) {
                val partStem = SearchText.stem(part)
                if (seenStems.add(partStem)) collect(part, partStem, DERIVED, depth + 1, out, seenStems, distance, also, claimed, owner)
            }
        }
        if (parts != null && parts.all(::knownPart)) return addParts(parts)
        // Spelling errors: none below 5 letters, then one, and two where the stem (the letters that are compared) has
        // at least 9. A stem of up to 5 letters only allows the most common slips (see [PrefixDistance]). The rest of a
        // split compound is only a guess, so it gets one error at most.
        val maxTypos = when {
            stem.length >= TYPO_TWO && depth == 0 -> 2
            word.length >= TYPO_ONE -> 1
            else -> 0
        }
        if (maxTypos > 0) {
            val slipsOnly = stem.length <= TYPO_ONE
            val misspelled = match(word, stem, factor, maxTypos, distance, slipsOnly)
            if (misspelled.df > 0) {
                val corrected = correctedAlternatives(word, stem, misspelled, factor, maxTypos, slipsOnly, distance, seenStems, claimed, owner)
                out += withAlternatives(misspelled, corrected, also)
                return
            }
        }
        if (parts != null) return addParts(parts)
        out += direct
    }

    /**
     * What the thesaurus has for the word a misspelled query word is taken for, as much weaker as the spelling error makes
     * it ([TYPO] or [TYPO_FAR], times [SYNONYM]): "Leinenfürigkeit" is "Leinenführigkeit", which the articles also call
     * "Leinentraining". Only a word of the articles the query word is as a whole counts, allowing for an ending on either
     * side ([wholeDistance]), and only the closest of those. A misspelled word also matches the start of longer words
     * ("Leinne": "Leinenreaktivität"), but it is not taken for them: their synonyms are about something else. Left out
     * as in [alternatives]: words another query word stands for or took ([claimed], which gets the stems of those used
     * here, for [owner]), words that find nothing or only letters inside other words, and words in nearly every article.
     */
    private fun correctedAlternatives(
        word: String,
        stem: String,
        misspelled: Term,
        factor: Float,
        maxTypos: Int,
        slipsOnly: Boolean,
        distance: PrefixDistance,
        seenStems: Set<String>,
        claimed: MutableMap<String, Int>,
        owner: Int,
    ): Alternatives {
        if (thesaurus.isEmpty) return Alternatives.NONE
        var closest = maxTypos + 1
        val takenFor = LinkedHashSet<String>()
        for (id in misspelled.ids) {
            val d = wholeDistance(word, stem, words[id], maxTypos, slipsOnly, distance)
            if (d > maxTypos || d > closest) continue
            if (d < closest) {
                closest = d
                takenFor.clear()
            }
            takenFor += SearchText.stem(words[id])
        }
        if (closest > maxTypos) return Alternatives.NONE
        val weight = factor * (if (closest <= 1) TYPO else TYPO_FAR) * SYNONYM
        val synonyms = LinkedHashMap<String, Synonym>()
        for (key in takenFor) for (synonym in thesaurus.synonyms(key)) synonyms.putIfAbsent(synonym.stem, synonym)
        val used = ArrayList<Alternative>()
        for (synonym in synonyms.values) {
            if (synonym.stem == stem || synonym.stem in seenStems || synonym.stem in claimed) continue
            val term = alternativeTerm(synonym.word)
            if (term.solid && mixable(term)) used += Alternative(term, weight, synonym.stem, synonym)
        }
        for (alternative in used) claimed.putIfAbsent(alternative.stem, owner)
        return if (used.isEmpty()) Alternatives.NONE else Alternatives(used, known = true)
    }

    /**
     * The spelling distance between a query word ([word] with its [stem]) and all of the word [other] of the articles,
     * not only its start; the ending [SearchText.stem] cuts off does not count on either side ("Leinenfürigkeiten" is
     * "Leinenführigkeit"). At most [max], or [max] + 1 for "further away".
     */
    private fun wholeDistance(word: String, stem: String, other: String, max: Int, slipsOnly: Boolean, distance: PrefixDistance): Int {
        val otherStem = SearchText.stem(other)
        var best = max + 1
        for (a in arrayOf(word, stem)) {
            for (b in arrayOf(other, otherStem)) best = minOf(best, distance.compute(a, b, max, slipsOnly, whole = true))
        }
        return best
    }

    /**
     * "silvesterangst" → ["silvester", "angst"]: the longest word of the articles at the front, else the longest start of
     * one at a plausible boundary ("jagdtrieb" → "jagd", from "Jagdverhalten"), then the rest without a linking "s".
     */
    private fun split(word: String): List<String>? {
        val cuts = (word.length - MIN_PART) downTo MIN_PART
        val cut = cuts.firstOrNull { isWord(word.substring(0, it)) || thesaurusFinds(word.substring(0, it)) }
            ?: cuts.firstOrNull { guessedBoundary(word, it) && startsWord(word.substring(0, it)) }
            ?: return null
        val head = word.substring(0, cut)
        val rest = word.substring(cut)
        // "Pfötchen", "Leinenführigkeit": an ending such as "-chen" or "-igkeit" is no word of its own, the front is enough.
        if (rest in SUFFIXES) return listOf(head)
        val withoutLink = rest.drop(1)
        val tail = if (rest.startsWith('s') && withoutLink.length >= MIN_PART && !knownPart(rest) && knownPart(withoutLink)) {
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

    /** A part of a compound the search can stand on: one that [standsAlone], or that the thesaurus has words for. */
    private fun knownPart(word: String): Boolean = standsAlone(word) || thesaurusFinds(word)

    private fun startsWord(prefix: String): Boolean {
        var found = false
        forEachWithPrefix(prefix) { id -> if (!stopword[id]) found = true }
        return found
    }

    /**
     * What [q] (with its stem [qs]) matches in the vocabulary, see [ArticleSearchIndex]; with [starts] also the words it
     * starts ([wordStart]).
     */
    private fun match(
        q: String,
        qs: String,
        factor: Float,
        maxTypos: Int,
        distance: PrefixDistance,
        slipsOnly: Boolean = false,
        starts: Boolean = true,
    ): Term {
        val quality = LinkedHashMap<Int, Float>()
        val partAt = HashMap<Int, Int>()
        val loose = HashSet<Int>()
        // Filler words in the text never count: "we" should find "Welpe", not "wenn".
        wordIds[q]?.let { if (!stopword[it]) quality[it] = EXACT }
        stemIds[qs]?.forEach { if (!stopword[it]) quality[it] = EXACT }
        SearchText.zuInfinitive(q)?.let { other -> wordIds[other]?.let { if (!stopword[it]) quality[it] = EXACT } }
        if (starts) forEachWithPrefix(wordStart(q, qs)) { id -> if (!stopword[id]) quality.putIfAbsent(id, PREFIX) }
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

    /**
     * One query word (or part of a split compound) with everything it matches, its alternatives included. Never changed
     * once made: terms of alternatives are shared between searches.
     */
    private class Term(
        val ids: IntArray,
        /** Per matched word: where the query word starts inside it, or [WHOLE]. */
        val partAt: IntArray,
        /** Per article: quality × field weight of the best match, 0 if none. */
        val best: FloatArray,
        /** Per article: matched by more than letters inside another word (see [isCompoundHead]). */
        private val found: BooleanArray,
        articleCount: Int,
        /** Meaningful wherever it is found: a query word with its alternatives counts at least as much as it would alone. */
        atLeastMeaningful: Boolean = false,
    ) {
        /** Found somewhere by more than letters inside other words; if not, those letters are all there is and count. */
        val solid: Boolean = found.any { it }

        /** Articles with the word. */
        val df: Int = if (solid) found.count { it } else best.count { it > 0f }
        val idf: Double = ln(1.0 + (articleCount - df + 0.5) / (df + 0.5))
        /** Not found in nearly every article (such words weigh almost nothing and do not count as found). */
        val meaningful: Boolean = df > 0 && (atLeastMeaningful || df <= MEANINGFUL_SHARE * articleCount)

        fun foundIn(article: Int): Boolean = if (solid) found[article] else best[article] > 0f
    }

    /**
     * A term found for a query word through another word with [stem], which counts [factor] times as much; [synonym] if it
     * comes from the thesaurus.
     */
    private class Alternative(val term: Term, val factor: Float, val stem: String, val synonym: Synonym? = null)

    /**
     * The [used] alternatives of a query word. [known]: some other word was found for it in the articles, even if not used
     * (because another query word stands for it, or it is in nearly every article): then it is no misspelled word.
     */
    private class Alternatives(val used: List<Alternative>, val known: Boolean) {
        companion object {
            val NONE = Alternatives(emptyList(), known = false)
        }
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

        /** At most [max], or [max] + 1 for "further away"; with [whole] the distance to all of [b], not to a prefix of it. */
        fun compute(a: String, b: String, max: Int, slipsOnly: Boolean = false, whole: Boolean = false): Int {
            val n = a.length
            val m = minOf(b.length, n + max)
            val far = max + 1
            if (m < n - max || (whole && m < b.length)) return far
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
            if (whole) return minOf(previous[m], far)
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

        fun finish(articles: List<IndexedArticle>, thesaurus: Thesaurus): ArticleSearchIndex {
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
                thesaurus,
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

        /**
         * A word of the [Thesaurus] counts half as much as the query word itself (like a part of a compound, less than a
         * spelling error): in the same field the word itself wins, a synonym in the title (5) still beats the word itself
         * in the text (2.5), but not in the teaser (6).
         */
        private const val SYNONYM = 0.5f

        /** Another form of the same word (a strong verb, a separable verb) counts as the word itself. */
        private const val SAME_WORD = 1f

        /** A separable verb and its particle may stand this far apart among the query words ("lässt [den Ball nicht] los"). */
        private const val MAX_SEPARABLE_GAP = 2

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
         * synonym groups of the topic, what a query word also finds. It changes nothing about the index itself, so it
         * cannot make building fail: its words are matched against the vocabulary when a search first needs them, and a
         * search it breaks goes on without it ([search]).
         */
        fun build(articles: List<SearchableArticle>, thesaurus: Thesaurus = Thesaurus.EMPTY): ArticleSearchIndex {
            val vocabulary = Vocabulary()
            val indexed = articles.mapIndexed { a, article -> index(a, article, vocabulary) }
            return vocabulary.finish(indexed, thesaurus)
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
