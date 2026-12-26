package io.github.michaelstetefeldt.pfotenwissen.core.search

import java.text.Normalizer

/** One word of a text: where it stands in the original text ([start] until [end]) and its normalized form. */
data class Token(val start: Int, val end: Int, val word: String)

/**
 * The text rules of the article search. Index and query use exactly the same rules, so a word that is typed
 * differently from the text still meets it halfway:
 * - lower case; ä and ae → a, ö and oe → o, ü and ue → u, ß → ss (who types without umlauts still finds them),
 * - words are split at everything that is not a letter or a digit (hyphens too),
 * - a light German stem: one common ending is cut off, at least [MIN_STEM] letters remain.
 */
object SearchText {
    /** Shorter query words (single letters) are ignored. */
    const val MIN_WORD = 2

    /** A stem keeps at least this many letters. */
    const val MIN_STEM = 4

    /** Longest ending first, so "Kindern" loses "ern" and not just "n". */
    private val ENDINGS = arrayOf("ern", "em", "en", "er", "es", "st", "e", "n", "s", "t")

    /** Function words: they say nothing about the topic, so they never count as query words. */
    private val FUNCTION_WORDS: Set<String> = words(
        """
        der die das den dem des ein eine einen einem einer eines
        und oder aber doch denn weil dass ob als also
        ich mich mir mein meine meinen meinem meiner meines du dich dir dein deine deinen deinem deiner
        er ihn ihm sein seine seinen seinem seiner sie ihr ihre ihren ihrem ihrer es wir uns unser unsere euch euer man sich
        ist sind bin bist seid war waren wird werden wurde hat habe hast haben hatte
        kann kannst können könnte soll sollte sollen muss musst müssen darf will möchte mag
        macht mache machen mach tun tut tue gibt hilft
        wie was wer wo warum wieso weshalb wann wenn dann so welche welcher welches welchen
        an am auf bei beim bis durch für gegen in im ins mit nach ohne um unter über von vom vor zu zum zur
        nicht kein keine keinen auch noch nur schon sehr mal ja bitte etwas immer wieder oft manchmal jetzt gerade
        wirklich ganz viel viele eigentlich irgendwie hallo okay äh ähm hm hmm
        """,
    )

    /**
     * More filler words, mostly from spoken questions ("brauch ich so nen Klicker", "der bellt ständig"). Signals such as
     * „Aus“, „Hier“ or „Los“ are no filler words here. Unlike [FUNCTION_WORDS] these do not block stems ("Seite" is not
     * "seit"). The da- and wo-words say no more than "an" or "wo".
     *
     * For „woran“ that is a trade-off. Several articles say „woran du … erkennst“ or „woran du merkst“ (stress, guarding,
     * fair play …). As a query
     * word, „woran“ would find them for „Woran merke ich …“ too, but it would put them first whatever else a question asks
     * about („Woran erkenne ich, dass mein Hund sich wohlfühlt?“). As a filler word, „Woran merke ich, dass mein Hund
     * gestresst ist?“ finds the stress article later, because „merken“ and „sehen“ do not meet its „erkennen“. Two such
     * questions are among the measured queries of the tests, unless the [Thesaurus] of the topic brings these verbs
     * together.
     */
    private val FILLERS: Set<String> = words(
        """
        ne nen nem ner unserem unseren unserer unseres eure euren eurem eurer
        dies diese dieser dieses diesen diesem jede jeder jedes jeden jedem alle alles allem allen aller
        andere anderen anderer anderes anderem anders beide beiden einige einigen einiger einiges solche solcher solches solchen
        manche mancher manches manchen selbst selber jemand niemand nichts nix nie niemals mehr
        hab hätte hätten wäre wären würde würden worden gewesen sei habt hatten werde wirst konnte konnten musste mussten
        sollst wollte wollten willst wollen darfst dürfen durfte möchten
        da dort dabei dafür dagegen daher damit danach daran darauf daraus darin darüber darum davon davor dazu dahin
        woran worauf woraus wofür wogegen wovor womit wozu worüber worum wodurch wobei woher wohin worin wonach wovon worunter
        ab außer seit trotz wegen während zwischen hinter neben pro per ans aufs ums unters übers vors unterm überm vorm
        sobald obwohl seitdem bevor nachdem falls sodass sondern sowie indem zwar trotzdem sonst
        einfach echt total gar überhaupt endlich ziemlich sogar bloß ständig dauernd eher kaum vielleicht natürlich
        irgendwas irgendwann irgendwo na naja tja ach oh hey ok eh gell quasi sozusagen nämlich bisschen
        the and or of to for with vs versus
        """,
    )

    /**
     * Filler words of spoken questions that can also be what someone looks for ("Halt", "eben", "genau"): left out
     * next to other query words ("der bellt halt eben ständig" is about barking), searched for when they stand alone
     * (and "wohl" next to "fühlen", see [meansWellBeing]).
     */
    private val SOFT_FILLERS: Set<String> = words("halt eben genau voll wohl paar")

    /**
     * "Fühlt er sich wohl?" asks about "sich wohlfühlen", which German writes apart as often as not: next to a form of
     * "fühlen", "wohl" is the point of the question and no filler word ("probably").
     */
    private fun meansWellBeing(word: String, words: List<String>): Boolean =
        word == "wohl" && words.any { it.startsWith("fuhl") || it.startsWith("gefuhlt") }

    private val STOPWORDS: Set<String> = FUNCTION_WORDS + FILLERS

    /** Endings are not cut off where a different, unrelated word would remain ("Nacht" is not "nach", "Licht" not "-lich"). */
    private val BLOCKED_STEMS: Set<String> = FUNCTION_WORDS + "lich"

    private fun words(list: String): Set<String> = list.trim().split(Regex("\\s+")).map(::normalizeWord).toSet()

    /** The words of [text] with their positions, normalized. */
    fun tokens(text: String): List<Token> {
        val out = ArrayList<Token>()
        val word = StringBuilder()
        var i = 0
        val n = text.length
        while (i < n) {
            while (i < n && !isWordChar(text[i])) i++
            if (i >= n) break
            val start = i
            while (i < n && isWordChar(text[i])) i++
            word.setLength(0)
            normalizeChars(text, start, i) { c, _ -> word.append(c) }
            if (word.isNotEmpty()) out += Token(start, i, word.toString())
        }
        return out
    }

    /** [text] in normalized form: the normalized words, separated by single spaces. */
    fun normalize(text: String): String = tokens(text).joinToString(" ") { it.word }

    /** The stem of a normalized word: "welpen" → "welp", "zieht" → "zieh", "kindern" → "kind". */
    fun stem(word: String): String {
        val n = word.length
        for (ending in ENDINGS) {
            if (!word.endsWith(ending)) continue
            val keep = n - ending.length
            // In "Stress" or "beißt" the double s belongs to the stem: "beisst" becomes "beiss", not "beis".
            if ((ending == "s" || ending == "st") && keep > 0 && word[keep - 1] == 's') continue
            if (keep < MIN_STEM) {
                // "Angst", "Durst": too short for "-st", so the t is no ending either.
                if (ending == "st") return word
                continue
            }
            val stem = word.substring(0, keep)
            return if (stem in BLOCKED_STEMS) word else stem
        }
        return word
    }

    fun isStopword(word: String): Boolean = word in STOPWORDS

    /**
     * The other infinitive of a separable verb, with or without "zu" in the middle: "beibringen" ↔ "beizubringen",
     * "hergeben" ↔ "herzugeben". Null if [word] does not look like one. Works on normalized words.
     */
    internal fun zuInfinitive(word: String): String? {
        if (!word.endsWith("n")) return null
        val particle = PARTICLES.firstOrNull { word.startsWith(it) } ?: return null
        val rest = word.substring(particle.length)
        return when {
            rest.startsWith("zu") && rest.length - 2 >= MIN_VERB -> particle + rest.substring(2)
            rest.length >= MIN_VERB -> particle + "zu" + rest
            else -> null
        }
    }

    /** The words of a query that are searched for: normalized, without filler words and single letters, each stem once. */
    fun queryWords(query: String): List<String> = queryTerms(query).map { it.word }

    /** True if [query] contains at least one word to search for. */
    fun hasSearchableWords(query: String): Boolean = queryTerms(query).isNotEmpty()

    /**
     * What the search reads of [query]: at most [MAX_QUERY_CHARS] characters, and of a longer one only whole words. A
     * dictated question cut in the middle of "gegen" would otherwise be searched for "gege", which starts other words.
     */
    fun cutQuery(query: String): String {
        if (query.length <= MAX_QUERY_CHARS) return query
        var end = MAX_QUERY_CHARS
        if (isWordChar(query[end])) while (end > 0 && isWordChar(query[end - 1])) end--
        // A single word longer than that is cut all the same.
        return if (end == 0) query.take(MAX_QUERY_CHARS) else query.substring(0, end).trimEnd()
    }

    internal fun queryTerms(query: String): List<QueryTerm> {
        val text = cutQuery(query)
        val candidates = tokens(text).withIndex().filter { (_, token) -> token.word.length >= MIN_WORD && token.word !in STOPWORDS }
        val words = candidates.map { it.value.word }
        val skipSoft = words.any { it !in SOFT_FILLERS }
        val searched = candidates.filter { (_, token) -> !skipSoft || token.word !in SOFT_FILLERS || meansWellBeing(token.word, words) }
        val stems = searched.map { stem(it.value.word) }
        val middle = leftOut(stems)
        val seen = HashSet<String>()
        val out = ArrayList<QueryTerm>()
        var last: IndexedValue<Token>? = null
        for ((k, candidate) in searched.withIndex()) {
            if (k in middle || !seen.add(stems[k])) continue
            // Across a left-out middle no word follows the one before: at least one left-out word stands between them.
            val follows = last != null && candidate.index == last.index + 1 && onlySpaceOrHyphen(text, last.value.end, candidate.value.start)
            out += QueryTerm(candidate.value.word, stems[k], follows, position = k)
            last = candidate
        }
        return out
    }

    /**
     * Separable verbs, whose particle German puts at the end of the clause: "Er springt jeden Besuch an", "Er gibt den Ball
     * nicht her". For each particle that ends a clause, the words in front of it in the same clause, without filler words
     * but with the verbs among them ("gibt", "macht"): one of them is perhaps the verb ("anspringt", "hergibt"), and the
     * search keeps only what its articles know. A clause ends at a punctuation mark, before a conjunction such as "und" or
     * "wenn" and with the query, so "an der Tür" in the middle of a sentence has no particle, and "Er springt. Der Besuch
     * kommt an." joins nothing to "springt".
     */
    internal fun separableVerbs(query: String): List<SeparableVerb> {
        val text = cutQuery(query)
        val tokens = tokens(text)
        val out = ArrayList<SeparableVerb>()
        var start = 0
        for ((i, token) in tokens.withIndex()) {
            if (token.word in CONJUNCTIONS) {
                start = i + 1
                continue
            }
            val next = tokens.getOrNull(i + 1)
            val broken = next != null && clauseBreak(text, token.end, next.start)
            val endsClause = next == null || broken || next.word in CONJUNCTIONS
            if (endsClause && token.word in PARTICLE_WORDS && i > start) {
                val words = tokens.subList(start, i).map { it.word }
                    .filter { it.length >= MIN_WORD && (it !in STOPWORDS || it in FUNCTION_VERBS) }.distinct()
                if (words.isNotEmpty()) out += SeparableVerb(token.word, words)
            }
            if (broken) start = i + 1
        }
        return out
    }

    /** True if [word] (normalized) is a particle of separable verbs ("an", "los", "zurück"). */
    internal fun isParticle(word: String): Boolean = word in PARTICLE_WORDS

    /**
     * The other forms of a strong verb whose present tense turns the e of the infinitive into i or ie: "fressen" and
     * "frisst", "geben" and "gibt", "sehen" and "sieht". The light [stem] cannot see that they are one verb. Also with a
     * prefix in front ("unterbricht" and "unterbrechen", "hergibt" and "hergeben"). Empty for every other word.
     *
     * A fixed list of verbs ([STRONG_VERBS]), not a rule for vowels: that would turn "riecht" into "recht", "liegt" into
     * "legt" and "sitzt" into "setzt". Works on normalized words; each form returned has a stem of its own, none the stem of
     * [word].
     */
    internal fun wordForms(word: String): List<String> {
        VERB_BY_STEM[stem(word)]?.let { return otherForms(STRONG_VERBS[it], "", word) }
        for (prefix in PREFIXES) {
            if (word.length - prefix.length < MIN_FORM || !word.startsWith(prefix)) continue
            val verb = VERB_BY_STEM[stem(word.substring(prefix.length))] ?: continue
            if (verb in NO_PREFIX) continue
            return otherForms(STRONG_VERBS[verb], prefix, word)
        }
        return emptyList()
    }

    private fun otherForms(forms: List<String>, prefix: String, word: String): List<String> {
        val stems = hashSetOf(stem(word))
        return forms.map { prefix + it }.filter { stems.add(stem(it)) }
    }

    /** Between two words of a query: a mark that ends a clause or part of it. Hyphens and quotes do not. */
    private fun clauseBreak(text: String, from: Int, to: Int): Boolean = (from until to).any { text[it] in CLAUSE_MARKS }

    private const val CLAUSE_MARKS = ".,;:!?…–—()[]\n"

    /**
     * Which of [stems] (the words of a query in their order, a stem perhaps more than once) are left out when there are
     * more than [MAX_QUERY_WORDS] different ones: a stretch in the middle, so that the first [HEAD_WORDS] different words
     * and the last ones remain. A word that comes again at the end is kept there. Empty if all of them fit.
     */
    private fun leftOut(stems: List<String>): IntRange {
        if (stems.toHashSet().size <= MAX_QUERY_WORDS) return IntRange.EMPTY
        // Both loops end inside the list: there are more different words than head and tail together hold.
        val head = HashSet<String>()
        var from = 0
        while (head.size < HEAD_WORDS || stems[from] in head) head += stems[from++]
        val tail = HashSet<String>()
        var to = stems.lastIndex
        while (true) {
            val stem = stems[to]
            if (stem !in head && stem !in tail) {
                if (tail.size == MAX_QUERY_WORDS - HEAD_WORDS) break
                tail += stem
            }
            to--
        }
        return from..to
    }

    /** "Maul Korb" or "Maul-Korb" may be one word written apart; "Futter, verteidigen" is not. */
    private fun onlySpaceOrHyphen(text: String, from: Int, to: Int): Boolean = (from until to).all { text[it].isWhitespace() || text[it] in HYPHENS }

    private const val HYPHENS = "-\u2010\u2011"

    /**
     * For each character of the normalized word at [start] until [end] of [text]: its index in [text].
     * Used to highlight part of a word in the original text, where "ß" became two letters or "ue" one.
     */
    internal fun normalizedOffsets(text: String, start: Int, end: Int): IntArray {
        val offsets = ArrayList<Int>(end - start + 2)
        normalizeChars(text, start, end) { _, index -> offsets += index }
        return offsets.toIntArray()
    }

    private fun normalizeWord(word: String): String = buildString { normalizeChars(word, 0, word.length) { c, _ -> append(c) } }

    /** Inside a word: letters and digits, plus combining marks (a decomposed "ä") and the invisible soft hyphen. */
    private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == SOFT_HYPHEN || c.category == CharCategory.NON_SPACING_MARK

    private inline fun normalizeChars(text: String, start: Int, end: Int, emit: (Char, Int) -> Unit) {
        var i = start
        while (i < end) {
            when (val c = text[i].lowercaseChar()) {
                'ä' -> emit('a', i)
                'ö' -> emit('o', i)
                'ü' -> emit('u', i)
                'ß' -> {
                    emit('s', i)
                    emit('s', i)
                }
                'a', 'o', 'u' -> {
                    emit(c, i)
                    // "ae", "oe", "ue": the usual way to write an umlaut without the key - but not after a vowel,
                    // where "au", "eu" and "äu" are diphthongs ("Kauen", "Feuer", "neue"). In a decomposed "äu" the
                    // combining mark stands between the vowel and the "u".
                    var before = i - 1
                    while (before >= start && text[before].category == CharCategory.NON_SPACING_MARK) before--
                    val afterVowel = before >= start && text[before].lowercaseChar() in VOWELS
                    if (!afterVowel && i + 1 < end && text[i + 1].lowercaseChar() == 'e') i++
                }
                SOFT_HYPHEN -> Unit
                else -> when {
                    c < '\u0080' -> emit(c, i)
                    c.category == CharCategory.NON_SPACING_MARK -> Unit
                    else -> for (base in withoutAccents(c)) emit(base, i)
                }
            }
            i++
        }
    }

    /** "é" → "e"; letters without a decomposition stay as they are. */
    private fun withoutAccents(c: Char): String {
        val decomposed = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)
        if (decomposed.length == 1) return decomposed
        return buildString { for (d in decomposed) if (d.category != CharCategory.NON_SPACING_MARK) append(d.lowercaseChar()) }
    }

    private const val SOFT_HYPHEN = '\u00AD'
    private const val VOWELS = "aeiouäöü"

    /** Particles of separable verbs ("bei" in "beibringen"), longest first. */
    private val PARTICLES: List<String> = listOf(
        "zusammen", "hinterher", "entgegen", "zurück", "weiter", "heraus", "herein", "hinein", "herum", "vorbei",
        "nach", "fest", "frei", "auf", "aus", "bei", "ein", "her", "hin", "los", "mit", "vor", "weg", "ab", "an", "um", "zu",
    ).map(::normalizeWord).sortedByDescending { it.length }

    /** The verb after the particle has at least this many letters ("an|fangen", not "an|en"). */
    private const val MIN_VERB = 4

    private val PARTICLE_WORDS: Set<String> = PARTICLES.toSet()

    /** The verbs among the [FUNCTION_WORDS] that make separable verbs ("gibt … her", "macht … mit"). */
    private val FUNCTION_VERBS: Set<String> = words("gibt macht mache mach tut tue hilft")

    /**
     * Words that start a new clause, so a particle in front of them ends one ("Er springt Besuch an, wenn …", also when
     * speech input leaves out the comma). Not "aber", "denn" or "doch", which are often no conjunctions in spoken German.
     */
    private val CONJUNCTIONS: Set<String> = words("und oder sondern weil wenn dass ob obwohl sobald bevor nachdem falls sodass")

    /**
     * Strong verbs whose present tense has i or ie for the e of the infinitive, each with those forms: 3rd person first,
     * the most common one in the articles, then 2nd person and imperative. Not "helfen", whose "hilft" is a function word
     * here and whose "hilf" would find "Hilfe", nor "werden". Verbs with a or o ("läuft", "schläft", "stößt") need no list:
     * the umlaut is normalized away.
     */
    private val STRONG_VERBS: List<List<String>> = listOf(
        "fressen frisst friss", "essen isst iss", "vergessen vergisst vergiss", "messen misst miss",
        "geben gibt gibst gib", "sehen sieht siehst sieh", "geschehen geschieht", "lesen liest lies",
        "nehmen nimmt nimmst nimm", "sprechen spricht sprichst sprich", "brechen bricht brichst brich",
        "stechen sticht stichst stich", "treffen trifft triffst triff", "treten tritt trittst",
        "werfen wirft wirfst wirf", "sterben stirbt stirbst stirb", "verderben verdirbt verdirbst verdirb",
        "stehlen stiehlt stiehlst stiehl", "befehlen befiehlt befiehlst befiehl", "empfehlen empfiehlt empfiehlst empfiehl",
        "erschrecken erschrickt erschrickst erschrick", "gelten gilt giltst",
    ).map { verb -> verb.split(' ').map(::normalizeWord) }

    /** Each form of [STRONG_VERBS] by its stem: the index of its verb. */
    private val VERB_BY_STEM: Map<String, Int> = HashMap<String, Int>().apply {
        STRONG_VERBS.forEachIndexed { verb, forms -> forms.forEach { putIfAbsent(stem(it), verb) } }
    }

    /** Verbs of [STRONG_VERBS] that take no prefix here: "vermisst" is "vermissen", not "vermessen". */
    private val NO_PREFIX: Set<Int> = setOf(STRONG_VERBS.indexOfFirst { it.first() == "messen" })

    /**
     * Prefixes in front of a strong verb ("unter|bricht", "her|gibt"), longest first. Not "ge-", which makes participles:
     * they keep the e ("gefressen").
     */
    private val PREFIXES: List<String> =
        (PARTICLES + listOf("be", "ent", "er", "ver", "zer", "miss", "über", "unter", "wider", "hinter", "durch", "wieder", "voll"))
            .map(::normalizeWord).distinct().sortedByDescending { it.length }

    /** The shortest form of a verb after a prefix ("gib", "iss"). */
    private const val MIN_FORM = 3

    /**
     * At most this many different words of a query are searched for. Spoken questions can be long, and the actual problem
     * often comes last ("… und wenn ein anderer Hund kommt, bellt er und zieht an der Leine"). Measured on questions of 230
     * to 300 characters: spoken ones had up to 25 different words to search for, lists ("beißt in Hände, Füße, Schuhe …")
     * up to 36, and all of them count. A list of very short words can have more ("Welpe, 11 Wo., Rüde, Labbi. Beißt Hände,
     * Füße, Ärmel …" has 43 in 296 characters): then the middle is left out, the first [HEAD_WORDS] and the last remain.
     *
     * Together with the words that neighbours written apart make ("Maul Korb" → "maulkorb", at most one for every two of
     * them), these words fit into the terms the search can mark in bold ([ArticleSearchIndex.MAX_MARKED_TERMS]).
     */
    internal const val MAX_QUERY_WORDS = 40

    /**
     * Of more than [MAX_QUERY_WORDS] words, this many from the start remain (who asks about which dog, sometimes already
     * the problem); the others are the last ones.
     */
    internal const val HEAD_WORDS = 10

    /**
     * Only this many characters of a query are read ([cutQuery]). The search field of the app takes as many, typed,
     * pasted or spoken, and what goes beyond them is lost. Within them a list can still have more words than are searched
     * for, see [MAX_QUERY_WORDS].
     */
    const val MAX_QUERY_CHARS = 300
}

/**
 * A query word, normalized, with its stem; [follows] if it comes right after the previous query word ("Maul Korb").
 * [position]: its place among the words of the query without filler words, also those not searched for (a repeated stem,
 * a left-out middle): two words are neighbours if their positions differ by one, whatever filler words stand between.
 */
internal data class QueryTerm(val word: String, val stem: String, val follows: Boolean = false, val position: Int = 0)

/** A particle at the end of a clause ("an") and the words in front of it in the clause, one of which may be its verb. */
internal data class SeparableVerb(val particle: String, val words: List<String>)
