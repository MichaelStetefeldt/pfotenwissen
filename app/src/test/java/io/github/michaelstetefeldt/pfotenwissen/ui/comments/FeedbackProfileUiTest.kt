package io.github.michaelstetefeldt.pfotenwissen.ui.comments

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.BuildConfig
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackLevel
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackProfile
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.SampleData
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ArticleRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.Answered
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.SettingsRoute
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import java.net.URLDecoder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Name and experience for feedback: asked once before the first comment, changed in the settings, handed over.
 * Robolectric's default screen on purpose: on a wider one, its dialog windows with a text field keep switching
 * between that width and the default one, and Compose never gets idle.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FeedbackProfileUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var container: AppContainer
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val pack = ContentPack(
        id = "test",
        version = 1,
        title = "Testpaket",
        topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        categories = listOf(PackCategory("leine", "Leine & Spaziergang")),
        questions = List(4) { i -> PackQuestion("test-q-$i", "leine", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.") },
        articles = listOf(
            PackArticle(
                id = "test-leine", category = "leine", title = "Warum Hunde an der Leine ziehen", teaser = "Ziehen lohnt sich.",
                summary = listOf("Eins.", "Zwei.", "Drei."),
                sections = listOf(ArticleSection("Worum es geht", "Strafft sich die Leine, lernt dein Hund: Ziehen bringt mich ans Ziel.")),
                tip = "Bleib geduldig.",
            ),
        ),
    )

    @Before
    fun setUp() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        container = AppContainer(
            context,
            database = AppDatabase.inMemory(context),
            fetcher = object : ContentFetcher {
                override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
            },
            bundled = object : BundledAssets {
                override fun packFiles() = listOf("test.json")
                override fun read(name: String) = ContentJson.encodePack(pack).encodeToByteArray()
            },
        )
        runBlocking { container.content.ensureReady() }
    }

    @After
    fun tearDown() = container.database.close()

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        PfotenwissenTheme { CompositionLocalProvider(LocalAppContainer provides container) { content() } }
    }

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun assertGone(text: String) = assertEquals(0, compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size, "„$text“ is still shown")

    @Test
    fun theFirstCommentAsksOnceAndThenNeverAgain() {
        show { CommentsRoute(onBack = {}) }
        waitFor(WRITE_APP)
        compose.onNodeWithText(WRITE_APP).performClick()
        compose.onNodeWithText(ASK).assertIsDisplayed()
        compose.onNodeWithText(ONLY_FOR_FEEDBACK).assertIsDisplayed()
        compose.onNodeWithText("Keine Angabe").assertIsSelected()
        assertGone(APP_WINDOW)

        compose.onNodeWithText(SKIP).performClick()
        compose.onNodeWithText(APP_WINDOW).assertIsDisplayed()
        assertTrue(container.settings.current.feedbackProfileAsked)
        assertEquals(FeedbackProfile.None, container.settings.current.feedbackProfile)
        compose.onNode(hasSetTextAction()).performTextInput("Schöne App!")
        compose.onNodeWithText("Speichern").performClick()
        waitFor("1 Kommentar noch nicht übertragen")
        assertEquals(listOf("Schöne App!"), runBlocking { container.comments.observeAll().first() }.map { it.text })

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(WRITE_APP))
        compose.onNodeWithText(WRITE_APP).performClick()
        compose.onNodeWithText(APP_WINDOW).assertIsDisplayed()
        assertGone(ASK)
    }

    @Test
    fun backFromTheQuestionLeavesWithoutCommentAndAsksAgain() {
        show { CommentsRoute(onBack = {}) }
        waitFor(WRITE_APP)
        compose.onNodeWithText(WRITE_APP).performClick()
        compose.onNodeWithText(ASK).assertIsDisplayed()
        Espresso.pressBack()
        compose.waitForIdle()
        assertGone(ASK)
        assertGone(APP_WINDOW)
        assertFalse(container.settings.current.feedbackProfileAsked, "not answered")

        compose.onNodeWithText(WRITE_APP).performClick()
        compose.onNodeWithText(ASK).assertIsDisplayed()
    }

    @Test
    fun anArticleCommentAsksFirstAndKeepsTheAnswer() {
        show { ArticleRoute(articleId = "test-leine", onBack = {}, onComments = {}) }
        waitFor("Warum Hunde an der Leine ziehen")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(WRITE_ARTICLE))
        compose.onNodeWithText(WRITE_ARTICLE).performClick()
        compose.onNodeWithText(ASK).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("  Alex  ")
        compose.onNodeWithText("Erfahren").performScrollTo().performClick()
        compose.onNodeWithText("Weiter").performClick()

        compose.onNodeWithText("Kommentar zum Artikel").assertIsDisplayed()
        assertEquals(FeedbackProfile("Alex", FeedbackLevel.EXPERIENCED), container.settings.current.feedbackProfile)
        assertTrue(container.settings.current.feedbackProfileAsked)
    }

    @Test
    fun aQuestionCommentAsksFirstToo() {
        val answers = mutableListOf<FeedbackProfile>()
        compose.setContent {
            var asked by remember { mutableStateOf(false) }
            PfotenwissenTheme {
                QuizScreen(
                    state = QuizUiState(
                        loading = false,
                        questions = listOf(SampleData.markerQuestion),
                        selected = setOf(1),
                        answered = Answered(correct = true, gaveUp = false),
                        results = listOf(true),
                    ),
                    onSelect = {}, onCheck = {}, onDontKnow = {}, onNext = {}, onAgain = {}, onClose = {}, onPlayGame = {}, onFocus = {},
                    feedbackPrompt = FeedbackPrompt(asked) {
                        answers += it
                        asked = true
                    },
                )
            }
        }
        compose.onNodeWithText(WRITE_QUESTION).performScrollTo().performClick()
        compose.onNodeWithText(ASK).assertIsDisplayed()
        compose.onNodeWithText(SKIP).performClick()
        compose.onNodeWithText("Kommentar zur Frage").assertIsDisplayed()
        assertEquals(listOf(FeedbackProfile.None), answers)

        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithText(WRITE_QUESTION).performScrollTo().performClick()
        compose.onNodeWithText("Kommentar zur Frage").assertIsDisplayed()
        assertGone(ASK)
        assertEquals(1, answers.size, "asked only once")
    }

    @Test
    fun theSettingsShowTheDetailsAndChangeThem() {
        show { SettingsRoute(onBack = {}, onComments = {}, onLicenses = {}) }
        compose.onNodeWithText(SETTINGS_ROW).performScrollTo()
        compose.onNodeWithText("Keine Angaben").assertIsDisplayed()
        compose.onNodeWithText(SETTINGS_ROW).performClick()

        compose.onNodeWithText("Name und Erfahrung").assertIsDisplayed()
        compose.onNodeWithText(ONLY_FOR_FEEDBACK).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("Alex")
        compose.onNodeWithText("Profi").performScrollTo().performClick()
        compose.onNodeWithText("Speichern").performClick()

        waitFor("Alex · Profi")
        assertEquals(FeedbackProfile("Alex", FeedbackLevel.PRO), container.settings.current.feedbackProfile)
        assertTrue(container.settings.current.feedbackProfileAsked, "set in the settings: no question before the first comment")

        compose.onNodeWithText(SETTINGS_ROW).performClick()
        compose.onNodeWithText("Abbrechen").performClick()
        assertEquals(FeedbackProfile("Alex", FeedbackLevel.PRO), container.settings.current.feedbackProfile, "cancel changes nothing")
    }

    @Test
    fun aNameTypedUpToTheLimitDoesNotEndInHalfAnEmoji() {
        show { SettingsRoute(onBack = {}, onComments = {}, onLicenses = {}) }
        compose.onNodeWithText(SETTINGS_ROW).performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("x".repeat(39) + "🐕")
        compose.onNode(hasSetTextAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("x".repeat(39))))
        compose.onNodeWithText("Speichern").performClick()
        compose.waitForIdle()
        assertEquals("x".repeat(39), container.settings.current.feedbackName, "the dog did not fit, not even half of it")
    }

    @Test
    fun theNameBoxOnlyComesWithANameAndStartsUnticked() {
        val comment = SampleData.comments.first { !it.sent }
        val gitHub = mutableListOf<Boolean>()
        var profile by mutableStateOf(FeedbackProfile(level = FeedbackLevel.PRO))
        compose.setContent {
            PfotenwissenTheme {
                CommentsScreen(
                    state = CommentsUiState(loading = false, comments = listOf(comment), profile = profile),
                    onBack = {}, onEdit = { _, _ -> }, onDelete = {}, onAddAppComment = {},
                    onGitHub = { gitHub += it }, onShare = {},
                    feedbackPrompt = FeedbackPrompt.Answered,
                )
            }
        }
        assertGone(NAME_BOX)
        compose.onNodeWithText("Oben im Text steht außerdem deine Erfahrung.", substring = true).assertExists()
        compose.onNodeWithText(GITHUB).performClick()

        profile = FeedbackProfile("Alex", FeedbackLevel.PRO)
        compose.onNodeWithText(NAME_BOX).assertIsDisplayed().assertIsOff()
        compose.onNodeWithText("Beim Teilen stehen dein Name und deine Erfahrung immer oben im Text", substring = true).assertExists()
        compose.onNodeWithText("der Name nur mit Häkchen", substring = true).assertExists()
        compose.onNodeWithText("erscheint unter deinem GitHub-Konto", substring = true).assertExists()
        compose.onNodeWithText(GITHUB).performClick()
        compose.onNodeWithText(NAME_BOX).performClick().assertIsOn()
        compose.onNodeWithText(GITHUB).performClick()
        assertEquals(listOf(false, false, true), gitHub)
    }

    @Test
    fun theHandOverCarriesNameAndExperience() {
        container.settings.setFeedbackProfile(FeedbackProfile("Alex", FeedbackLevel.PRO))
        runBlocking { container.comments.add(CommentSubject(CommentTarget.ARTICLE, "test-leine", "Warum Hunde an der Leine ziehen"), "Gut erklärt.", answerIndex = null) }
        withShareTarget()
        val opened = mutableListOf<String>()
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        show { CompositionLocalProvider(LocalUriHandler provides browser) { CommentsRoute(onBack = {}) } }
        waitFor(GITHUB)

        compose.onNodeWithText(GITHUB).performClick()
        compose.waitUntil(timeoutMillis = 10_000) { opened.size == 1 }
        val public = URLDecoder.decode(opened[0].substringAfter("&body="), "UTF-8")
        assertEquals(listOf("Rückmeldung aus **Pfotenwissen ${BuildConfig.VERSION_NAME}**", "Erfahrung: Profi", "Inhalte: test v1"), public.lines().take(3))
        assertFalse("Alex" in public, "no name without the tick")
        compose.onNodeWithText("Noch nicht").performClick()

        compose.onNodeWithText(NAME_BOX).performClick()
        compose.onNodeWithText(GITHUB).performClick()
        compose.waitUntil(timeoutMillis = 10_000) { opened.size == 2 }
        val ticked = URLDecoder.decode(opened[1].substringAfter("&body="), "UTF-8")
        assertEquals(listOf("Von: Alex", "Erfahrung: Profi"), ticked.lines().drop(1).take(2))
        compose.onNodeWithText("Noch nicht").performClick()

        compose.onNodeWithText("Teilen …").performClick()
        waitFor("Abgeschickt?")
        val chooser = assertNotNull(shadowOf(compose.activity).nextStartedActivity)
        val send = assertNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        val text = assertNotNull(send.getStringExtra(Intent.EXTRA_TEXT))
        assertEquals(
            listOf("Rückmeldung aus Pfotenwissen ${BuildConfig.VERSION_NAME}", "Von: Alex", "Erfahrung: Profi", "Inhalte: test v1"),
            text.lines().take(4),
            "shared privately: the name is always at the top",
        )
    }

    /** An app that takes shared text, as every phone has one. */
    private fun withShareTarget() {
        val target = ComponentName("com.example.share", "com.example.share.ShareActivity")
        shadowOf(context.packageManager).apply {
            addActivityIfNotPresent(target)
            addIntentFilterForActivity(
                target,
                IntentFilter(Intent.ACTION_SEND).apply {
                    addCategory(Intent.CATEGORY_DEFAULT)
                    addDataType("text/plain")
                },
            )
        }
    }

    private companion object {
        const val ASK = "Kurz zu dir"
        const val SKIP = "Ohne Angaben weiter"
        const val ONLY_FOR_FEEDBACK = "Gilt nur für Rückmeldungen: Name und Erfahrung stehen nur in Kommentaren, die du überträgst."
        const val WRITE_APP = "Rückmeldung zur App schreiben"
        const val APP_WINDOW = "Rückmeldung zur App"
        const val WRITE_ARTICLE = "Kommentar oder andere Meinung zu diesem Artikel"
        const val WRITE_QUESTION = "Kommentar oder andere Meinung"
        const val SETTINGS_ROW = "Name und Erfahrung für Rückmeldungen"
        /** Says which name and where: only the issue, "Teilen" always names the sender. */
        const val NAME_BOX = "Meinen Namen „Alex“ im Issue nennen (bei GitHub öffentlich sichtbar)"
        const val GITHUB = "Als GitHub-Issue"
    }
}
