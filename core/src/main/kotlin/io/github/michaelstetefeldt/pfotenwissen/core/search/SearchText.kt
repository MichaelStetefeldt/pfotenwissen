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
     * "seit").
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

    internal fun queryTerms(query: String): List<QueryTerm> {
        val text = query.take(MAX_QUERY_CHARS)
        val candidates = tokens(text).withIndex().filter { (_, token) -> token.word.length >= MIN_WORD && token.word !in STOPWORDS }
        val words = candidates.map { it.value.word }
        val skipSoft = words.any { it !in SOFT_FILLERS }
        val seen = HashSet<String>()
        val out = ArrayList<QueryTerm>()
        var last: IndexedValue<Token>? = null
        for (candidate in candidates) {
            val word = candidate.value.word
            if (skipSoft && word in SOFT_FILLERS && !meansWellBeing(word, words)) continue
            val stem = stem(word)
            if (!seen.add(stem)) continue
            val follows = last != null && candidate.index == last.index + 1 && onlySpaceOrHyphen(text, last.value.end, candidate.value.start)
            out += QueryTerm(word, stem, follows)
            last = candidate
            if (out.size == MAX_QUERY_WORDS) break
        }
        return out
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

    /**
     * Spoken questions can be long, and the actual problem often comes last ("… und wenn ein anderer Hund kommt, bellt
     * er und zieht an der Leine"); only beyond this many words is the rest left out.
     */
    internal const val MAX_QUERY_WORDS = 20

    /** Only this many characters of a query are read; the search field of the app takes as many, so nothing is lost there. */
    const val MAX_QUERY_CHARS = 300
}

/** A query word, normalized, with its stem; [follows] if it comes right after the previous query word ("Maul Korb"). */
internal data class QueryTerm(val word: String, val stem: String, val follows: Boolean = false)
