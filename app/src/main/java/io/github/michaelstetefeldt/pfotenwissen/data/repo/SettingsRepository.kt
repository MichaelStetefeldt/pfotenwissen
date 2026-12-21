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
) {
    fun focusFor(topicId: String?): Focus = topicId?.let { focusByTopic[it] } ?: Focus()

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
            remove(K_BUNDLED_OLD)
        }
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
    }
}
