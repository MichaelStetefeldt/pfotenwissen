package io.github.michaelstetefeldt.pfotenwissen.data.repo

/**
 * Experience with dogs, given voluntarily for feedback. It helps to weigh a comment and steers nothing else
 * in the app. [key] is what the settings store, so a label can change without losing the choice.
 */
enum class FeedbackLevel(val key: String, val label: String, val explanation: String) {
    NONE("none", "Keine Angabe", ""),
    BEGINNER("beginner", "Einsteigerin oder Einsteiger", "Noch wenig Erfahrung mit Hunden"),
    EXPERIENCED("experienced", "Erfahren", "Schon länger mit Hund"),
    PRO("pro", "Profi", "Sehr viel Erfahrung, etwa im Hundesport"),
    TRAINER("trainer", "Trainerin, Trainer oder Fachperson", "Etwa Hundetraining, Tiermedizin, Verhaltensberatung"),
    ;

    companion object {
        /** Unknown values (e.g. from a newer app version in a restored backup) count as no answer. */
        fun fromKey(key: String?): FeedbackLevel = entries.firstOrNull { it.key == key } ?: NONE
    }
}

/**
 * Who writes the comments - only what the user chose to give, and only for feedback: it goes into comments the
 * user hands over (see [CommentExport]) and nowhere else.
 */
data class FeedbackProfile(val name: String = "", val level: FeedbackLevel = FeedbackLevel.NONE) {
    val isEmpty: Boolean get() = name.isBlank() && level == FeedbackLevel.NONE

    /** "Keine Angaben", "Tatjana", "Profi" or "Tatjana · Profi". */
    val summary: String
        get() = listOfNotNull(name.takeIf { it.isNotBlank() }, level.takeIf { it != FeedbackLevel.NONE }?.label)
            .joinToString(" · ")
            .ifEmpty { "Keine Angaben" }

    companion object {
        val None = FeedbackProfile()

        const val MAX_NAME = 40

        /** Line breaks and control characters. */
        private val BREAKS = Regex("[\\p{Cc}\\u2028\\u2029]+")

        /**
         * Invisible characters that turn the reading direction around (also the Arabic letter mark) or make a name
         * look empty (zero-width space, word joiner, byte order mark), and halves of an emoji (a surrogate without
         * its partner). Zero-width joiners stay: emoji and some scripts need them.
         */
        private val INVISIBLE = Regex("[\\u061C\\u200B\\u200E\\u200F\\u202A-\\u202E\\u2060\\u2066-\\u2069\\uFEFF\\uD800-\\uDFFF]")
        private val SPACES = Regex("\\s+")

        /**
         * One clean line of at most [MAX_NAME] characters: line breaks and control characters become a space,
         * invisible characters go, spaces are collapsed and trimmed. A name with nothing visible left is no name.
         * Never ends in half an emoji.
         */
        fun cleanName(raw: String): String {
            val line = raw.replace(BREAKS, " ").replace(INVISIBLE, "").replace(SPACES, " ").trim()
            if (line.all { it.isWhitespace() || it.category == CharCategory.FORMAT }) return ""
            return fitName(line).trim()
        }

        /** At most [MAX_NAME] characters without cutting an emoji in half - also while the name is typed. */
        fun fitName(text: String): String {
            if (text.length <= MAX_NAME) return text
            val cut = text.take(MAX_NAME)
            return if (cut.last().isHighSurrogate()) cut.dropLast(1) else cut
        }
    }
}
