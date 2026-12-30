package io.github.michaelstetefeldt.pfotenwissen.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.CommentsRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.focus.FocusRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GameHostRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GamesRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.home.HomeRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ArticleRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.KnowledgeRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.library.LibraryRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.ExerciseRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.progress.ProgressRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.LicensesRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.SettingsRoute

object Routes {
    const val HOME = "home"
    const val KNOWLEDGE = "knowledge"
    const val PRACTICE = "practice"
    const val GAMES = "games"
    const val PROGRESS = "progress"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val LICENSES = "licenses"
    const val FOCUS = "focus"
    const val QUIZ = "quiz/{mode}?category={category}"
    const val GAME = "game/{gameId}"
    const val RELAX = "relax/{gameId}"
    const val ARTICLE = "article/{articleId}?deeper={deeper}"
    const val EXERCISE = "exercise/{exerciseId}"
    const val COMMENTS = "comments"

    fun quiz(mode: String, category: String? = null): String =
        if (category == null) "quiz/$mode" else "quiz/$mode?category=${Uri.encode(category)}"

    fun game(id: String): String = "game/${Uri.encode(id)}"

    /** A game "Zum Abschalten". */
    fun relax(id: String): String = "relax/${Uri.encode(id)}"

    /** [deeper]: open with „Mehr Tiefe“ unfolded (a search hit stands there). */
    fun article(id: String, deeper: Boolean = false): String = "article/${Uri.encode(id)}" + if (deeper) "?deeper=true" else ""

    fun exercise(id: String): String = "exercise/${Uri.encode(id)}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.HOME, "Lernen", Icons.Rounded.School),
    Tab(Routes.KNOWLEDGE, "Wissen", Icons.AutoMirrored.Rounded.MenuBook),
    Tab(Routes.PRACTICE, "Üben", Icons.Rounded.Pets),
    Tab(Routes.GAMES, "Spiele", Icons.Rounded.SportsEsports),
    Tab(Routes.PROGRESS, "Fortschritt", Icons.Rounded.Insights),
    Tab(Routes.LIBRARY, "Bibliothek", Icons.AutoMirrored.Rounded.LibraryBooks),
)

@Composable
fun AppNavigation(nav: NavHostController = rememberNavController()) {
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showTabs = TABS.any { it.route == route }

    Scaffold(
        // Each screen handles the status bar itself (top bars); here only the tab bar is accounted for.
        contentWindowInsets = WindowInsets(0),
        bottomBar = { if (showTabs) AppTabBar(currentRoute = route, onSelect = nav::navigateToTab) },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            // Every navigation callback goes through ifResumed: a fast second tap lands while the screen is
            // already animating out (it stays visible and clickable for a moment) and must do nothing.
            composable(Routes.HOME) { entry ->
                HomeRoute(
                    onStartQuiz = { mode, category -> entry.ifResumed { nav.navigate(Routes.quiz(mode, category)) } },
                    onFocus = { entry.ifResumed { nav.navigate(Routes.FOCUS) } },
                    onSettings = { entry.ifResumed { nav.navigate(Routes.SETTINGS) } },
                    onLibrary = { entry.ifResumed { nav.navigateToTab(Routes.LIBRARY) } },
                    onComments = { entry.ifResumed { nav.navigate(Routes.COMMENTS) } },
                )
            }
            composable(Routes.KNOWLEDGE) { entry ->
                KnowledgeRoute(
                    onOpen = { id, deeper -> entry.ifResumed { nav.navigate(Routes.article(id, deeper)) } },
                    onSettings = { entry.ifResumed { nav.navigate(Routes.SETTINGS) } },
                )
            }
            composable(
                Routes.ARTICLE,
                arguments = listOf(
                    navArgument("articleId") { type = NavType.StringType },
                    navArgument("deeper") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                ),
            ) { entry ->
                ArticleRoute(
                    articleId = entry.arguments?.getString("articleId").orEmpty(),
                    onBack = { entry.ifResumed { nav.back() } },
                    onComments = { entry.ifResumed { nav.navigate(Routes.COMMENTS) } },
                    openDeeper = entry.arguments?.getBoolean("deeper") ?: false,
                )
            }
            composable(Routes.PRACTICE) { entry ->
                PracticeRoute(
                    onOpen = { id -> entry.ifResumed { nav.navigate(Routes.exercise(id)) } },
                    onLibrary = { entry.ifResumed { nav.navigateToTab(Routes.LIBRARY) } },
                    onSettings = { entry.ifResumed { nav.navigate(Routes.SETTINGS) } },
                )
            }
            // Like an article, the exercise page has no tab bar: "back" leads to the list, and an article opened from it
            // leads back to the exercise.
            composable(Routes.EXERCISE, arguments = listOf(navArgument("exerciseId") { type = NavType.StringType })) { entry ->
                ExerciseRoute(
                    exerciseId = entry.arguments?.getString("exerciseId").orEmpty(),
                    onBack = { entry.ifResumed { nav.back() } },
                    onOpenArticle = { id -> entry.ifResumed { nav.navigate(Routes.article(id)) } },
                    onComments = { entry.ifResumed { nav.navigate(Routes.COMMENTS) } },
                )
            }
            composable(Routes.COMMENTS) { entry -> CommentsRoute(onBack = { entry.ifResumed { nav.back() } }) }
            composable(Routes.GAMES) { entry ->
                GamesRoute(
                    onPlay = { id -> entry.ifResumed { nav.navigate(Routes.game(id)) } },
                    onRelax = { id -> entry.ifResumed { nav.navigate(Routes.relax(id)) } },
                    onSettings = { entry.ifResumed { nav.navigate(Routes.SETTINGS) } },
                )
            }
            composable(Routes.PROGRESS) { entry -> ProgressRoute(onSettings = { entry.ifResumed { nav.navigate(Routes.SETTINGS) } }) }
            composable(Routes.LIBRARY) { entry -> LibraryRoute(onSettings = { entry.ifResumed { nav.navigate(Routes.SETTINGS) } }) }
            composable(Routes.SETTINGS) { entry ->
                SettingsRoute(
                    onBack = { entry.ifResumed { nav.back() } },
                    onComments = { entry.ifResumed { nav.navigate(Routes.COMMENTS) } },
                    onLicenses = { entry.ifResumed { nav.navigate(Routes.LICENSES) } },
                )
            }
            composable(Routes.LICENSES) { entry -> LicensesRoute(onBack = { entry.ifResumed { nav.back() } }) }
            composable(Routes.FOCUS) { entry -> FocusRoute(onBack = { entry.ifResumed { nav.back() } }) }
            composable(
                Routes.QUIZ,
                arguments = listOf(
                    navArgument("mode") { type = NavType.StringType },
                    navArgument("category") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                QuizRoute(
                    mode = entry.arguments?.getString("mode") ?: "learn",
                    categoryId = entry.arguments?.getString("category"),
                    onClose = { entry.ifResumed { nav.back() } },
                    // The game replaces the finished round, so "back" from the game leads home.
                    onPlayGame = { id ->
                        entry.ifResumed { nav.navigate(Routes.game(id)) { popUpTo(Routes.HOME) } }
                    },
                    onFocus = { entry.ifResumed { nav.navigate(Routes.FOCUS) { popUpTo(Routes.HOME) } } },
                    // The round stays underneath: back from the article continues it.
                    onOpenArticle = { id -> entry.ifResumed { nav.navigate(Routes.article(id)) } },
                )
            }
            composable(Routes.GAME, arguments = listOf(navArgument("gameId") { type = NavType.StringType })) { entry ->
                GameHostRoute(
                    gameId = entry.arguments?.getString("gameId").orEmpty(),
                    onClose = { entry.ifResumed { nav.back() } },
                )
            }
            composable(Routes.RELAX, arguments = listOf(navArgument("gameId") { type = NavType.StringType })) { entry ->
                RelaxHostRoute(
                    gameId = entry.arguments?.getString("gameId").orEmpty(),
                    onClose = { entry.ifResumed { nav.back() } },
                )
            }
        }
    }
}

/**
 * The tab bar, without state of its own: [currentRoute] is the screen shown, [onSelect] gets the route of the tab
 * tapped. It shows on the tabs' own screens only; pages opened from them (an article, an exercise) have none.
 */
@Composable
fun AppTabBar(currentRoute: String?, onSelect: (route: String) -> Unit, modifier: Modifier = Modifier) {
    NavigationBar(modifier) {
        TABS.forEach { tab ->
            NavigationBarItem(
                selected = currentRoute == tab.route,
                onClick = { onSelect(tab.route) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { TabLabel(tab.label) },
            )
        }
    }
}

/**
 * Six tabs share the width: one line, shrinking on narrow screens and with large system fonts instead of breaking
 * "Fortschritt" or "Bibliothek" in the middle of the word. The smallest size is 8 sp at the normal font size and stays
 * that size on screen with a larger system font; in sp it would grow with the font, and on a 320 dp phone the long
 * labels would be cut off. The letter spacing shrinks along with the letters.
 */
@Composable
private fun TabLabel(text: String) {
    val style = tabLabelStyle(MaterialTheme.typography.labelMedium)
    val smallest = with(LocalDensity.current) { MIN_TAB_LABEL.toSp() }
    BasicText(
        text,
        style = style.copy(color = LocalContentColor.current),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(
            minFontSize = if (smallest.value < style.fontSize.value) smallest else style.fontSize,
            maxFontSize = style.fontSize,
        ),
    )
}

/** The smallest a tab label gets on screen, whatever the font size setting. */
internal val MIN_TAB_LABEL = 8.dp

/** [base] with its letter spacing in em: it shrinks with the auto-sized text (in sp it would stay as wide). */
internal fun tabLabelStyle(base: TextStyle): TextStyle =
    if (base.letterSpacing.isSp && base.fontSize.isSp) base.copy(letterSpacing = (base.letterSpacing.value / base.fontSize.value).em) else base

/** Only the screen in front may navigate; see the comment in [AppNavigation]. */
private inline fun NavBackStackEntry.ifResumed(action: () -> Unit) {
    if (lifecycle.currentState == Lifecycle.State.RESUMED) action()
}

/** Back, but never past the start screen (that would leave an empty window). */
private fun NavHostController.back() {
    if (previousBackStackEntry != null) popBackStack()
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
