package io.github.michaelstetefeldt.pfotenwissen.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.michaelstetefeldt.pfotenwissen.ui.focus.FocusRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GameHostRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GamesRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.home.HomeRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.library.LibraryRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.progress.ProgressRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.SettingsRoute

object Routes {
    const val HOME = "home"
    const val GAMES = "games"
    const val PROGRESS = "progress"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val FOCUS = "focus"
    const val QUIZ = "quiz/{mode}?category={category}"
    const val GAME = "game/{gameId}"

    fun quiz(mode: String, category: String? = null): String =
        if (category == null) "quiz/$mode" else "quiz/$mode?category=${Uri.encode(category)}"

    fun game(id: String): String = "game/${Uri.encode(id)}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.HOME, "Lernen", Icons.Rounded.School),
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
        bottomBar = {
            if (showTabs) {
                NavigationBar {
                    TABS.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { nav.navigateToTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.HOME) {
                HomeRoute(
                    onStartQuiz = { mode, category -> nav.navigate(Routes.quiz(mode, category)) },
                    onFocus = { nav.navigate(Routes.FOCUS) },
                    onSettings = { nav.navigate(Routes.SETTINGS) },
                    onLibrary = { nav.navigateToTab(Routes.LIBRARY) },
                )
            }
            composable(Routes.GAMES) {
                GamesRoute(onPlay = { nav.navigate(Routes.game(it)) }, onSettings = { nav.navigate(Routes.SETTINGS) })
            }
            composable(Routes.PROGRESS) { ProgressRoute(onSettings = { nav.navigate(Routes.SETTINGS) }) }
            composable(Routes.LIBRARY) { LibraryRoute(onSettings = { nav.navigate(Routes.SETTINGS) }) }
            composable(Routes.SETTINGS) { SettingsRoute(onBack = { nav.popBackStack() }) }
            composable(Routes.FOCUS) { FocusRoute(onBack = { nav.popBackStack() }) }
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
                    onClose = { nav.popBackStack() },
                    // The game replaces the finished round, so "back" from the game leads home.
                    onPlayGame = { id ->
                        nav.navigate(Routes.game(id)) { popUpTo(Routes.HOME) }
                    },
                    onFocus = { nav.navigate(Routes.FOCUS) { popUpTo(Routes.HOME) } },
                )
            }
            composable(Routes.GAME, arguments = listOf(navArgument("gameId") { type = NavType.StringType })) { entry ->
                GameHostRoute(gameId = entry.arguments?.getString("gameId").orEmpty(), onClose = { nav.popBackStack() })
            }
        }
    }
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
