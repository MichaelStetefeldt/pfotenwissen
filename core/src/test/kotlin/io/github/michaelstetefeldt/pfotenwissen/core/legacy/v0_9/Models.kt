package io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_9

import kotlinx.serialization.Serializable

/** Highest content format this app version understands. */
const val CONTENT_FORMAT = 1

/** `content/index.json`: lists every pack a content source offers. */
@Serializable
data class ContentIndex(
    val format: Int = CONTENT_FORMAT,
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
    /** Content format the pack file needs. */
    val format: Int = CONTENT_FORMAT,
    /** Shipped inside the APK (offline from the first start). */
    val bundled: Boolean = false,
)

/** One downloadable content pack: questions plus mini-game content for one topic. */
@Serializable
data class ContentPack(
    val format: Int = CONTENT_FORMAT,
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
