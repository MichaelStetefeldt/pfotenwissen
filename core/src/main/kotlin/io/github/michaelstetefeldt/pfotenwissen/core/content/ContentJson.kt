package io.github.michaelstetefeldt.pfotenwissen.core.content

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/** JSON reading and writing for content files and stored mini-game payloads. */
object ContentJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        isLenient = false
    }

    fun parseIndex(text: String): ContentIndex = json.decodeFromString(ContentIndex.serializer(), text)

    fun parsePack(text: String): ContentPack = json.decodeFromString(ContentPack.serializer(), text)

    fun encodePack(pack: ContentPack): String = json.encodeToString(ContentPack.serializer(), pack)

    fun encodeIndex(index: ContentIndex): String = json.encodeToString(ContentIndex.serializer(), index)

    private val stringList = ListSerializer(String.serializer())
    private val intList = ListSerializer(Int.serializer())
    private val linkList = ListSerializer(SourceLink.serializer())

    fun encodeArticleBody(body: ArticleBody): String = json.encodeToString(ArticleBody.serializer(), body)
    fun decodeArticleBody(text: String): ArticleBody = json.decodeFromString(ArticleBody.serializer(), text)

    fun encodeExerciseBody(body: ExerciseBody): String = json.encodeToString(ExerciseBody.serializer(), body)
    fun decodeExerciseBody(text: String): ExerciseBody = json.decodeFromString(ExerciseBody.serializer(), text)

    /** The links of one source, as a question stores them. */
    fun encodeSourceLinks(links: List<SourceLink>): String = json.encodeToString(linkList, links)
    fun decodeSourceLinks(text: String): List<SourceLink> = if (text.isBlank()) emptyList() else json.decodeFromString(linkList, text)

    fun encodeStrings(values: List<String>): String = json.encodeToString(stringList, values)
    fun decodeStrings(text: String): List<String> = if (text.isBlank()) emptyList() else json.decodeFromString(stringList, text)
    fun encodeInts(values: List<Int>): String = json.encodeToString(intList, values)
    fun decodeInts(text: String): List<Int> = if (text.isBlank()) emptyList() else json.decodeFromString(intList, text)
}

/** Kinds of mini-game content and how each is stored as a JSON payload. */
enum class GameContentKind(val key: String) {
    TRUE_FALSE("truefalse"),
    PAIRS("pairs"),
    CATEGORIZE("categorize"),
    SEQUENCE("sequences"),
    SCENARIO("scenarios");

    companion object {
        fun fromKey(key: String): GameContentKind? = entries.firstOrNull { it.key == key }
    }
}

object GameItemCodec {
    private fun <T> encode(serializer: KSerializer<T>, value: T): String = ContentJson.json.encodeToString(serializer, value)
    private fun <T> decode(serializer: KSerializer<T>, text: String): T = ContentJson.json.decodeFromString(serializer, text)

    fun encode(item: TrueFalseItem) = encode(TrueFalseItem.serializer(), item)
    fun encode(item: PairItem) = encode(PairItem.serializer(), item)
    fun encode(item: CategorizeSet) = encode(CategorizeSet.serializer(), item)
    fun encode(item: SequenceItem) = encode(SequenceItem.serializer(), item)
    fun encode(item: ScenarioItem) = encode(ScenarioItem.serializer(), item)

    fun decodeTrueFalse(text: String): TrueFalseItem = decode(TrueFalseItem.serializer(), text)
    fun decodePair(text: String): PairItem = decode(PairItem.serializer(), text)
    fun decodeCategorize(text: String): CategorizeSet = decode(CategorizeSet.serializer(), text)
    fun decodeSequence(text: String): SequenceItem = decode(SequenceItem.serializer(), text)
    fun decodeScenario(text: String): ScenarioItem = decode(ScenarioItem.serializer(), text)
}

fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
