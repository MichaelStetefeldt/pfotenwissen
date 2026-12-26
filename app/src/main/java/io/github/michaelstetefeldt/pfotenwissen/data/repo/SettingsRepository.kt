package io.github.michaelstetefeldt.pfotenwissen.data.repo

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class InterludeMode { EVERY_ROUND, EVERY_SECOND_ROUND, NEVER }

data class AppSettings(
    val roundSize: Int = 5,
    val interlude: InterludeMode = InterludeMode.EVERY_ROUND,
    val weeklyGoalDays: Int = 4,
    val haptics: Boolean = false,
    val reduceMotion: Boolean = false,
    val autoUpdateCheck: Boolean = true,
    val selectedTopic: String? = null,
    val focusByTopic: Map<String, Focus> = emptyMap(),
    val lastUpdateCheck: Long = 0,
    val roundsSinceInterlude: Int = 0,
    val lastGameId: String? = null,
    /** [ContentRepository] key of the bundled content that was last imported. */
    val bundledCheckedKey: String = "",
    /** Voluntary, only for feedback (see [FeedbackProfile]); always clean, see [FeedbackProfile.cleanName]. */
    val feedbackName: String = "",
    val feedbackLevel: FeedbackLevel = FeedbackLevel.NONE,
    /** Name and experience were asked for once (before the first comment) or set in the settings: never ask again. */
    val feedbackProfileAsked: Boolean = false,
    /** Newest app release GitHub reported, e.g. "0.11.0" (see [AppUpdateRepository]); empty until one was found. */
    val latestAppVersion: String = "",
    /** Its download page; checked again before it is opened. */
    val latestAppLink: String = "",
    /** "Später" on the start page: exactly this version is not announced again. */
    val dismissedAppVersion: String = "",
    val lastAppVersionCheck: Long = 0,
    /** "Ausblenden" on the start page: pack id -> highest version announced there, not announced again. */
    val dismissedContent: Map<String, Int> = emptyMap(),
    /**
     * "Quellen als Links": sources under articles, questions and exercises open in the browser on a tap. Off by default:
     * then the app never goes online for them.
     */
    val sourceLinks: Boolean = false,
) {
    fun focusFor(topicId: String?): Focus = topicId?.let { focusByTopic[it] } ?: Focus()

    val feedbackProfile: FeedbackProfile get() = FeedbackProfile(feedbackName, feedbackLevel)

    /** Saves an answer to the profile question - also an empty one: either way the app does not ask again. */
    fun withFeedbackProfile(profile: FeedbackProfile): AppSettings = copy(
        feedbackName = FeedbackProfile.cleanName(profile.name),
        feedbackLevel = profile.level,
        feedbackProfileAsked = true,
    )

    /** Remembers packs as announced at these versions; for each pack the highest version counts. */
    fun withDismissedContent(versions: Map<String, Int>): AppSettings =
        copy(dismissedContent = dismissedContent + versions.mapValues { (id, version) -> maxOf(version, dismissedContent[id] ?: version) })

    companion object {
        val ROUND_SIZES = listOf(5, 10, 15, 20)
    }
}

/** Small settings store on SharedPreferences, exposed as a StateFlow. */
class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = state.asStateFlow()

    val current: AppSettings get() = state.value

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(state.value)
        write(next)
        state.value = next
    }

    fun setFocus(topicId: String, focus: Focus) = update { it.copy(focusByTopic = it.focusByTopic + (topicId to focus)) }

    fun setFeedbackProfile(profile: FeedbackProfile) = update { it.withFeedbackProfile(profile) }

    private fun read(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            roundSize = prefs.getInt(K_ROUND, d.roundSize).takeIf { it in AppSettings.ROUND_SIZES } ?: d.roundSize,
            interlude = runCatching { InterludeMode.valueOf(prefs.getString(K_INTERLUDE, null) ?: "") }.getOrDefault(d.interlude),
            weeklyGoalDays = prefs.getInt(K_GOAL, d.weeklyGoalDays).coerceIn(1, 7),
            haptics = prefs.getBoolean(K_HAPTICS, d.haptics),
            reduceMotion = prefs.getBoolean(K_MOTION, d.reduceMotion),
            autoUpdateCheck = prefs.getBoolean(K_AUTO, d.autoUpdateCheck),
            selectedTopic = prefs.getString(K_TOPIC, null),
            focusByTopic = decodeFocus(prefs.getString(K_FOCUS, null)),
            lastUpdateCheck = prefs.getLong(K_LAST_CHECK, 0),
            roundsSinceInterlude = prefs.getInt(K_ROUNDS_SINCE, 0),
            lastGameId = prefs.getString(K_LAST_GAME, null),
            bundledCheckedKey = prefs.getString(K_BUNDLED, null).orEmpty(),
            // Cleaned on reading too: a restored backup may come from another app version.
            feedbackName = FeedbackProfile.cleanName(prefs.getString(K_FEEDBACK_NAME, null).orEmpty()),
            feedbackLevel = FeedbackLevel.fromKey(prefs.getString(K_FEEDBACK_LEVEL, null)),
            feedbackProfileAsked = prefs.getBoolean(K_FEEDBACK_ASKED, d.feedbackProfileAsked),
            latestAppVersion = prefs.getString(K_LATEST_VERSION, null).orEmpty(),
            latestAppLink = prefs.getString(K_LATEST_LINK, null).orEmpty(),
            dismissedAppVersion = prefs.getString(K_DISMISSED_VERSION, null).orEmpty(),
            lastAppVersionCheck = prefs.getLong(K_LAST_APP_CHECK, 0),
            dismissedContent = decodeVersions(prefs.getString(K_DISMISSED_CONTENT, null)),
            // A value of another type (e.g. from a backup of another app version) would throw: then the default.
            sourceLinks = runCatching { prefs.getBoolean(K_SOURCE_LINKS, d.sourceLinks) }.getOrDefault(d.sourceLinks),
        )
    }

    private fun write(s: AppSettings) {
        prefs.edit {
            putInt(K_ROUND, s.roundSize)
            putString(K_INTERLUDE, s.interlude.name)
            putInt(K_GOAL, s.weeklyGoalDays)
            putBoolean(K_HAPTICS, s.haptics)
            putBoolean(K_MOTION, s.reduceMotion)
            putBoolean(K_AUTO, s.autoUpdateCheck)
            putString(K_TOPIC, s.selectedTopic)
            putString(K_FOCUS, encodeFocus(s.focusByTopic))
            putLong(K_LAST_CHECK, s.lastUpdateCheck)
            putInt(K_ROUNDS_SINCE, s.roundsSinceInterlude)
            putString(K_LAST_GAME, s.lastGameId)
            putString(K_BUNDLED, s.bundledCheckedKey)
            putString(K_FEEDBACK_NAME, s.feedbackName)
            putString(K_FEEDBACK_LEVEL, s.feedbackLevel.key)
            putBoolean(K_FEEDBACK_ASKED, s.feedbackProfileAsked)
            putString(K_LATEST_VERSION, s.latestAppVersion)
            putString(K_LATEST_LINK, s.latestAppLink)
            putString(K_DISMISSED_VERSION, s.dismissedAppVersion)
            putLong(K_LAST_APP_CHECK, s.lastAppVersionCheck)
            putString(K_DISMISSED_CONTENT, encodeVersions(s.dismissedContent))
            putBoolean(K_SOURCE_LINKS, s.sourceLinks)
            remove(K_BUNDLED_OLD)
        }
    }

    private fun encodeVersions(map: Map<String, Int>): String {
        val root = JSONObject()
        map.toSortedMap().forEach { (id, version) -> root.put(id, version) }
        return root.toString()
    }

    /** {"pack-id": 2, …}; anything unreadable is left out (e.g. from a restored backup of another app version). */
    private fun decodeVersions(text: String?): Map<String, Int> {
        if (text.isNullOrBlank()) return emptyMap()
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyMap()
        return root.keys().asSequence().mapNotNull { key -> (root.opt(key) as? Int)?.let { key to it } }.toMap()
    }

    private fun encodeFocus(map: Map<String, Focus>): String {
        val root = JSONObject()
        map.forEach { (topic, f) ->
            root.put(
                topic,
                JSONObject()
                    .put("tags", JSONArray(f.tags.sorted()))
                    .put("categories", JSONArray(f.categories.sorted()))
                    .put("difficulties", JSONArray(f.difficulties.sorted())),
            )
        }
        return root.toString()
    }

    private fun decodeFocus(text: String?): Map<String, Focus> {
        if (text.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(text)
            root.keys().asSequence().associateWith { key ->
                val o = root.getJSONObject(key)
                Focus(
                    tags = o.optJSONArray("tags").strings().toSet(),
                    categories = o.optJSONArray("categories").strings().toSet(),
                    difficulties = o.optJSONArray("difficulties").strings().mapNotNull { it.toIntOrNull() }.toSet(),
                )
            }
        }.getOrDefault(emptyMap())
    }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { get(it).toString() }

    private companion object {
        const val K_ROUND = "round_size"
        const val K_INTERLUDE = "interlude"
        const val K_GOAL = "weekly_goal"
        const val K_HAPTICS = "haptics"
        const val K_MOTION = "reduce_motion"
        const val K_AUTO = "auto_update"
        const val K_TOPIC = "topic"
        const val K_FOCUS = "focus"
        const val K_LAST_CHECK = "last_update_check"
        const val K_ROUNDS_SINCE = "rounds_since_interlude"
        const val K_LAST_GAME = "last_game"
        const val K_BUNDLED = "bundled_checked_key"
        const val K_BUNDLED_OLD = "bundled_checked_version"
        const val K_FEEDBACK_NAME = "feedback_name"
        const val K_FEEDBACK_LEVEL = "feedback_level"
        const val K_FEEDBACK_ASKED = "feedback_profile_asked"
        const val K_LATEST_VERSION = "latest_app_version"
        const val K_LATEST_LINK = "latest_app_link"
        const val K_DISMISSED_VERSION = "dismissed_app_version"
        const val K_LAST_APP_CHECK = "last_app_version_check"
        const val K_DISMISSED_CONTENT = "dismissed_content"
        const val K_SOURCE_LINKS = "source_links"
    }
}
