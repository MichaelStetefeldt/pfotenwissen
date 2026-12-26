package io.github.michaelstetefeldt.pfotenwissen.core.content

import kotlinx.serialization.Serializable

/**
 * Highest pack format this app version understands; it does not import packs above it (see [ContentPack]). Still 1 in
 * 0.12: exercises, synonym groups and source links are optional fields of format 1.
 */
const val CONTENT_FORMAT = 1

/**
 * Format of a pack or index entry without "format", as every app up to 0.11 read it. Fixed on purpose: the same file
 * means the same in every app version, whatever [CONTENT_FORMAT] that version understands.
 */
const val DEFAULT_FORMAT = 1

/** Layout of `content/index.json`, independent of the pack format: it only changes with the structure of the list. */
const val INDEX_FORMAT = 1

/** `content/index.json`: lists every pack a content source offers. */
@Serializable
data class ContentIndex(
    val format: Int = INDEX_FORMAT,
    val name: String = "",
    val updated: String? = null,
    val packs: List<IndexEntry> = emptyList(),
)

@Serializable
data class IndexEntry(
    val id: String,
    val topic: String,
    val title: String,
    val description: String = "",
    val version: Int,
    /** Path of the pack file, relative to the index file (or an absolute https URL). */
    val file: String,
    val sha256: String? = null,
    val size: Long? = null,
    val questions: Int = 0,
    val gameItems: Int = 0,
    /**
     * Lengths of the pack's lists. An installed copy of the same version with fewer of them was imported by an app that
     * dropped them ([articles]: the first beta; [exercises], [synonyms], [sourceLinks]: apps before 0.12), so it is
     * fetched again (see [ContentCounts] and [UpdatePlanner.statusFor]).
     */
    val articles: Int = 0,
    val exercises: Int = 0,
    val synonyms: Int = 0,
    val sourceLinks: Int = 0,
    /** Content format the pack file needs. */
    val format: Int = DEFAULT_FORMAT,
    /** Shipped inside the APK (offline from the first start). */
    val bundled: Boolean = false,
)

/**
 * One downloadable content pack for one topic: questions, mini-game content and background articles; since 0.12 also
 * exercises, synonym groups for the search and links for the sources.
 *
 * Rules that keep packs readable for every app version:
 * - A field never changes its type or meaning. New content comes as a new, optional field in format 1: older apps skip
 *   fields they do not know and still get every content update. The index entry counts the new lists
 *   ([IndexEntry.exercises] …), so an app that can show them fetches the same version again where an older app left
 *   them out.
 * - A new [format] only for changes an older app would read wrongly. An app does not import a pack above its
 *   [CONTENT_FORMAT]; it shows "braucht eine neuere App-Version" and keeps what it has.
 * - A pack without "format" is format 1 ([DEFAULT_FORMAT]). The index keeps [INDEX_FORMAT] as long as the structure
 *   of the list stays the same.
 */
@Serializable
data class ContentPack(
    val format: Int = DEFAULT_FORMAT,
    val id: String,
    val version: Int,
    val title: String,
    val description: String = "",
    val language: String = "de",
    val topic: PackTopic,
    /** Tag id -> display label. */
    val tags: Map<String, String> = emptyMap(),
    val categories: List<PackCategory> = emptyList(),
    val questions: List<PackQuestion> = emptyList(),
    val games: PackGames = PackGames(),
    val articles: List<PackArticle> = emptyList(),
    /** Since 0.12: practical exercises ("Üben"), in the chapters of [categories]. */
    val exercises: List<PackExercise> = emptyList(),
    /** Since 0.12: words the article search of the topic treats as one. */
    val synonyms: List<SynonymGroup> = emptyList(),
    /** Since 0.12: links for the sources of this pack's questions, articles and exercises, by the exact source text. */
    val sourceLinks: List<SourceLinkEntry> = emptyList(),
)

@Serializable
data class PackTopic(
    val id: String,
    val title: String,
    val description: String = "",
    val icon: String = "📚",
)

@Serializable
data class PackCategory(
    val id: String,
    val title: String,
    val description: String = "",
)

@Serializable
data class PackQuestion(
    val id: String,
    val category: String,
    val question: String,
    val answers: List<String>,
    /** Indices into [answers]; more than one means "select all that apply". */
    val correct: List<Int>,
    val explanation: String = "",
    val nuance: String? = null,
    val source: String? = null,
    val difficulty: Int = 1,
    val tags: List<String> = emptyList(),
)

@Serializable
data class PackGames(
    val truefalse: List<TrueFalseItem> = emptyList(),
    val pairs: List<PairItem> = emptyList(),
    val categorize: List<CategorizeSet> = emptyList(),
    val sequences: List<SequenceItem> = emptyList(),
    val scenarios: List<ScenarioItem> = emptyList(),
) {
    val size: Int get() = truefalse.size + pairs.size + categorize.size + sequences.size + scenarios.size
}

@Serializable
data class TrueFalseItem(
    val id: String,
    val category: String,
    val statement: String,
    val isTrue: Boolean,
    val explanation: String = "",
    val tags: List<String> = emptyList(),
)

@Serializable
data class PairItem(
    val id: String,
    val category: String,
    val term: String,
    val definition: String,
    val tags: List<String> = emptyList(),
)

@Serializable
data class CategorizeSet(
    val id: String,
    val category: String,
    val title: String,
    val categories: List<String>,
    val items: List<CategorizeEntry>,
    val explanation: String = "",
    val tags: List<String> = emptyList(),
)

@Serializable
data class CategorizeEntry(
    val text: String,
    val category: Int,
    val why: String? = null,
)

@Serializable
data class SequenceItem(
    val id: String,
    val category: String,
    val title: String,
    val instruction: String = "",
    /** Steps in the correct order; the game shuffles them. */
    val steps: List<String>,
    val explanation: String = "",
    val tags: List<String> = emptyList(),
)

@Serializable
data class ScenarioItem(
    val id: String,
    val category: String,
    val title: String,
    val situation: String,
    val question: String,
    val options: List<String>,
    val correct: Int,
    val explanation: String = "",
    val tags: List<String> = emptyList(),
)

/**
 * A short background article ("Wissen"). The app shows the short part (summary, sections, tip) and folds
 * "Mehr Tiefe" ([deeper]) away; questions listed in [questions] link to it ("Mehr dazu").
 */
@Serializable
data class PackArticle(
    val id: String,
    val category: String,
    val title: String,
    val teaser: String = "",
    /** "Das Wichtigste in Kürze", usually three sentences. */
    val summary: List<String> = emptyList(),
    val sections: List<ArticleSection> = emptyList(),
    /** "Praxistipp". */
    val tip: String = "",
    /** "Mehr Tiefe": research, background, limits of what is known. */
    val deeper: List<ArticleSection> = emptyList(),
    val sources: List<String> = emptyList(),
    /** Ids of questions in the same pack that this article explains. */
    val questions: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
) {
    /** The readable part. Of [sourceLinks] (the pack's, by exact source text) it keeps the links of its own [sources]. */
    fun body(sourceLinks: Map<String, List<SourceLink>> = emptyMap()): ArticleBody =
        ArticleBody(summary, sections, tip, deeper, sources, ownLinks(sources, sourceLinks))
}

@Serializable
data class ArticleSection(
    val heading: String,
    val text: String,
    val points: List<String> = emptyList(),
)

/** The readable part of an article, stored as one JSON value. */
@Serializable
data class ArticleBody(
    val summary: List<String> = emptyList(),
    val sections: List<ArticleSection> = emptyList(),
    val tip: String = "",
    val deeper: List<ArticleSection> = emptyList(),
    val sources: List<String> = emptyList(),
    /** Links per entry of [sources] (exact text), from the article's own pack; a source without links stays plain text. */
    val sourceLinks: Map<String, List<SourceLink>> = emptyMap(),
) {
    /** Words of the short part (summary, sections, tip) - for "about N minutes". */
    val shortWords: Int
        get() = (summary + sections.flatMap { listOf(it.text) + it.points } + tip).sumOf { text -> text.split(Regex("\\s+")).count { it.isNotBlank() } }
}

/**
 * A practical exercise ("Üben"): a plan with steps to tick off. Ticks are stored by [id] and [ExerciseStep.id] alone,
 * so both stay the same for good; a step whose meaning changes gets a new id.
 */
@Serializable
data class PackExercise(
    val id: String,
    /** Chapter of the pack, also the group in the list. */
    val category: String,
    val title: String,
    /** "Ziel", one sentence; also the line in the list. */
    val goal: String = "",
    /** "Abgrenzung": what the exercise is not ("Platz" is not "Decke"). */
    val distinction: String = "",
    val steps: List<ExerciseStep> = emptyList(),
    /** "Regeln", each a consequence with its reason rather than an order. */
    val rules: List<String> = emptyList(),
    /** "Andere Wege": other ways to the same goal, each with its pros and cons. */
    val alternatives: List<String> = emptyList(),
    /** "Realistische Erwartung". */
    val expectation: String = "",
    /** Safety notes. */
    val safety: List<String> = emptyList(),
    /** "Grundlage: …", in the words of the SPEC ("mehrere kontrollierte Studien", "vor allem Praxiswissen"). */
    val basis: String = "",
    /** Ids of articles in the same pack ("Passende Artikel"). */
    val articles: List<String> = emptyList(),
    val sources: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
) {
    /** What is stored as one JSON value. Of [sourceLinks] (the pack's, by exact source text) it keeps those of its own [sources]. */
    fun body(sourceLinks: Map<String, List<SourceLink>> = emptyMap()): ExerciseBody =
        ExerciseBody(distinction, steps, rules, alternatives, expectation, safety, basis, sources, ownLinks(sources, sourceLinks))
}

/** One step of an exercise. Its [id] never changes and is never given to another step: ticks hang on it. */
@Serializable
data class ExerciseStep(
    val id: String,
    val title: String,
    val text: String,
    /** "Weiter, wenn …": when the step is done; empty only for the last step. */
    val criterion: String = "",
)

/** The readable part of an exercise besides title and goal, stored as one JSON value like [ArticleBody]. */
@Serializable
data class ExerciseBody(
    val distinction: String = "",
    val steps: List<ExerciseStep> = emptyList(),
    val rules: List<String> = emptyList(),
    val alternatives: List<String> = emptyList(),
    val expectation: String = "",
    val safety: List<String> = emptyList(),
    val basis: String = "",
    val sources: List<String> = emptyList(),
    /** Links per entry of [sources] (exact text), from the exercise's own pack. */
    val sourceLinks: Map<String, List<SourceLink>> = emptyMap(),
)

/**
 * Words the article search treats as one ("Rute", "Schwanz"). Without [to] each term also finds the others; with [to]
 * the [terms] only lead to [to] (an umbrella term, or the term under which the app treats a topic), not back. Only words
 * that mean the same go together: training terms that carry a judgement are never made equal.
 */
@Serializable
data class SynonymGroup(
    val terms: List<String>,
    val to: List<String> = emptyList(),
)

/** The links of one source text of the pack. [source] is the exact text as a question, article or exercise has it. */
@Serializable
data class SourceLinkEntry(
    val source: String,
    val links: List<SourceLink>,
)

/** One link of a source (only https, see [isSafeHttpsLink]); [label] tells several apart ("Wells 2001"). */
@Serializable
data class SourceLink(
    val url: String,
    val label: String = "",
)

/** The entries of [links] that belong to [sources]. */
private fun ownLinks(sources: List<String>, links: Map<String, List<SourceLink>>): Map<String, List<SourceLink>> =
    if (links.isEmpty()) emptyMap() else links.filterKeys { it in sources }
