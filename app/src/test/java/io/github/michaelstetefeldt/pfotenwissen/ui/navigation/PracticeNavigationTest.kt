package io.github.michaelstetefeldt.pfotenwissen.ui.navigation

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PRACTICE_INTRO
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures.ARTICLE_TITLE
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The way through "Üben" in the whole app: the tab opens the list, the list an exercise. The exercise page has no tab bar,
 * like an article (K9): "back" leads to the list, and an article opened from the exercise leads back to it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PracticeNavigationTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var app: AppContainer

    @Before
    fun setUp() {
        app = PracticeFixtures.app(ApplicationProvider.getApplicationContext<Context>())
        compose.setContent {
            PfotenwissenTheme {
                CompositionLocalProvider(LocalAppContainer provides app) { AppNavigation() }
            }
        }
        waitFor("Lernen")
    }

    @After
    fun tearDown() = app.database.close()

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tabBarShown() = compose.onAllNodes(hasText("Fortschritt")).fetchSemanticsNodes().isNotEmpty()

    /** A tab, not the title of the page it opens. */
    private fun tab(label: String) = compose.onNode(hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))

    private fun systemBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun openExercise() {
        tab("Üben").performClick()
        waitFor(PRACTICE_INTRO)
        compose.onNodeWithText("Sitz").performClick()
        waitFor("Ziel")
    }

    @Test
    fun practiceOpensTheListOfExercises() {
        tab("Üben").performClick()
        waitFor(PRACTICE_INTRO)
        tab("Üben").assertIsSelected()
        compose.onNodeWithText("Signale & Grundgehorsam").assertExists()
        compose.onNodeWithText("Autofahren").assertExists()
    }

    @Test
    fun backFromTheExerciseLeadsToTheList() {
        openExercise()
        assertEquals(false, tabBarShown(), "no tab bar on the exercise page")
        compose.onNodeWithContentDescription("Zurück").performClick()
        waitFor(PRACTICE_INTRO)
        assertEquals(true, tabBarShown())
        tab("Üben").assertIsSelected()

        // The same with the system's "back".
        compose.onNodeWithText("Sitz").performClick()
        waitFor("Ziel")
        systemBack()
        waitFor(PRACTICE_INTRO)
    }

    @Test
    fun anArticleOpenedFromTheExerciseLeadsBackToTheExercise() {
        openExercise()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(ARTICLE_TITLE))
        compose.onNodeWithText(ARTICLE_TITLE).performClick()
        waitFor("Erst die Geste, dann das Wort.")
        assertEquals(false, tabBarShown(), "no tab bar on the article either")

        // Back on the exercise, where it was left: at its list of articles.
        compose.onNodeWithContentDescription("Zurück").performClick()
        waitFor("Passende Artikel")
        assertEquals(0, compose.onAllNodes(hasText("Erst die Geste, dann das Wort.")).fetchSemanticsNodes().size)

        // Again, with the system's "back"; then "back" once more leads to the list.
        compose.onNodeWithText(ARTICLE_TITLE).performClick()
        waitFor("Erst die Geste, dann das Wort.")
        systemBack()
        waitFor("Passende Artikel")
        systemBack()
        waitFor(PRACTICE_INTRO)
    }
}
