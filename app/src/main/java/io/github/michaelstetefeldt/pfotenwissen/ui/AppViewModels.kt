package io.github.michaelstetefeldt.pfotenwissen.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer fehlt") }

/** ViewModel with access to the app container; [key] separates instances with different arguments. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = LocalAppContainer.current
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}

/**
 * Like [appViewModel], plus a [SavedStateHandle]: what the ViewModel puts there survives Android
 * ending the app in the background (the ViewModel itself does not).
 */
@Composable
inline fun <reified VM : ViewModel> appViewModelWithState(
    key: String? = null,
    crossinline create: (AppContainer, SavedStateHandle) -> VM,
): VM {
    val container = LocalAppContainer.current
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container, createSavedStateHandle()) } })
}

/** The topic the learner works on: the selected one, or the first installed topic. */
fun AppContainer.currentTopic(): Flow<TopicEntity?> =
    combine(content.topics, settings.settings.map { it.selectedTopic }.distinctUntilChanged()) { topics, selected ->
        topics.firstOrNull { it.id == selected } ?: topics.firstOrNull()
    }.distinctUntilChanged()

/** "Alles gemischt" or e.g. "Leine & Spaziergang, Rückruf +2 · Einsteiger". */
fun describeFocus(focus: Focus, categoryTitles: Map<String, String>, tagLabels: Map<String, String>): String {
    if (focus.isEmpty) return "Alles gemischt"
    val names = focus.categories.map { categoryTitles[it] ?: it } + focus.tags.map { tagLabels[it] ?: it }
    val themes = when {
        names.isEmpty() -> "Alle Themen"
        names.size <= 2 -> names.joinToString(", ")
        else -> names.take(2).joinToString(", ") + " +${names.size - 2}"
    }
    val levels = focus.difficulties.sorted().map { difficultyLabel(it) }
    return if (levels.isEmpty()) themes else "$themes · ${levels.joinToString(", ")}"
}

fun difficultyLabel(level: Int): String = when (level) {
    1 -> "Einsteiger"
    2 -> "Fortgeschritten"
    3 -> "Profi"
    else -> "Stufe $level"
}
