package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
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
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.components.RecognizeSpeech
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The search on the "Wissen" page, from typing (or speaking) to the hit that opens an article. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class KnowledgeSearchTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var container: AppContainer
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun article(id: String, category: String, title: String, teaser: String, text: String, deeper: String = "") = PackArticle(
        id = id, category = category, title = title, teaser = teaser,
        summary = listOf("Eins.", "Zwei.", "Drei."),
        sections = listOf(ArticleSection("Worum es geht", text)),
        tip = "Bleib geduldig.",
        deeper = if (deeper.isEmpty()) emptyList() else listOf(ArticleSection("Studien", deeper)),
    )

    private val pack = ContentPack(
        id = "test",
        version = 1,
        title = "Testpaket",
        topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        categories = listOf(PackCategory("leine", "Leine & Spaziergang"), PackCategory("welpen", "Welpen & Junghunde")),
        questions = List(4) { i -> PackQuestion("test-q-$i", "leine", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.") },
        articles = listOf(
            article(
                "test-leine-ziehen", "leine", "Warum Hunde an der Leine ziehen", "Ziehen lohnt sich für deinen Hund.",
                "Strafft sich die Leine und es geht trotzdem weiter, lernt dein Hund: Ziehen bringt mich ans Ziel.",
            ),
            article(
                "test-schleppleine", "leine", "Schleppleine und Rollleine", "Lange Leinen geben Freiheit.",
                "Die Schleppleine sichert deinen Hund, solange der Rückruf noch nicht klappt.",
                deeper = DEEPER_TEXT,
            ),
            article(
                "test-beisshemmung", "welpen", "Beißhemmung und Welpengruppe", "Warum Welpen zwicken.",
                "Beißen im Spiel ist bei Welpen normal. Unterbrich das Spiel kurz, wenn Zähne auf Haut landen.",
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

    private val opened = mutableListOf<String>()

    /** Articles opened with „Mehr Tiefe“ unfolded. */
    private val openedDeeper = mutableListOf<String>()

    private fun recordOpen(id: String, deeper: Boolean) {
        opened += id
        if (deeper) openedDeeper += id
    }

    /** [registry] stands in for the activity when speech input is started. */
    private fun showKnowledge(registry: ActivityResultRegistry? = null, restoration: StateRestorationTester? = null) {
        val owner = registry?.let { r ->
            object : ActivityResultRegistryOwner {
                override val activityResultRegistry: ActivityResultRegistry = r
            }
        }
        val content: @Composable () -> Unit = {
            PfotenwissenTheme {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    if (owner == null) {
                        KnowledgeRoute(onOpen = ::recordOpen, onSettings = {})
                    } else {
                        CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                            KnowledgeRoute(onOpen = ::recordOpen, onSettings = {})
                        }
                    }
                }
            }
        }
        if (restoration != null) restoration.setContent(content) else compose.setContent(content)
        waitFor(CHAPTERS)
    }

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun searchField(): SemanticsNodeInteraction = compose.onNode(hasSetTextAction())

    private fun type(text: String) = searchField().performTextInput(text)

    private fun assertQuery(text: String) = searchField().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text)))

    private fun assertGone(text: String) = assertEquals(0, compose.onAllNodes(hasText(text)).fetchSemanticsNodes().size, "„$text“ is still shown")

    /** Registers an app that takes speech input, as most phones have one. */
    private fun withSpeechRecognition() {
        val recognizer = ComponentName("com.example.speech", "com.example.speech.RecognizeActivity")
        shadowOf(context.packageManager).apply {
            addActivityIfNotPresent(recognizer)
            addIntentFilterForActivity(
                recognizer,
                IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { addCategory(Intent.CATEGORY_DEFAULT) },
            )
        }
    }

    @Test
    fun typingShowsHitsInsteadOfTheChapters() {
        showKnowledge()
        compose.onNodeWithText("Artikel durchsuchen").assertIsDisplayed()
        type("Leine")
        waitFor("2 Treffer")
        assertGone(CHAPTERS)
        assertGone(INTRO)
        compose.onNodeWithText("Warum Hunde an der Leine ziehen").assertIsDisplayed()
        compose.onNodeWithText("Schleppleine und Rollleine").assertIsDisplayed()
        assertGone("Beißhemmung und Welpengruppe")

        compose.onNodeWithText("Schleppleine und Rollleine").performClick()
        assertEquals(listOf("test-schleppleine"), opened)
        assertTrue(openedDeeper.isEmpty(), "the hit is not in „Mehr Tiefe“")
    }

    @Test
    fun aHitInMehrTiefeSaysSoAndOpensItUnfolded() {
        showKnowledge()
        type("McDevitt")
        waitFor("1 Treffer")
        compose.onNodeWithText("Etwa 1 Min. Lesezeit · Fundstelle in „Mehr Tiefe“").assertIsDisplayed()
        compose.onNodeWithText("Schleppleine und Rollleine").performClick()
        assertEquals(listOf("test-schleppleine"), openedDeeper)
    }

    @Test
    fun clearingTheSearchShowsTheChaptersAgain() {
        showKnowledge()
        type("Welpe")
        waitFor("1 Treffer")
        compose.onNodeWithContentDescription("Suche löschen").performClick()
        waitFor(CHAPTERS)
        assertGone("1 Treffer")
        assertQuery("")
    }

    @Test
    fun noHitsShowsAHintAndAButtonThatClearsTheSearch() {
        showKnowledge()
        type("Zebra")
        waitFor("Nichts gefunden")
        compose.onNodeWithText("Versuch ein anderes oder kürzeres Wort.").assertIsDisplayed()
        compose.onNodeWithText("Suche löschen").performClick()
        waitFor(CHAPTERS)
        assertGone("Nichts gefunden")
    }

    @Test
    fun theArticleOfSuchAHitOpensWithMehrTiefeUnfolded() {
        compose.setContent {
            PfotenwissenTheme {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    ArticleRoute(articleId = "test-schleppleine", onBack = {}, onComments = {}, openDeeper = true)
                }
            }
        }
        waitFor("Schleppleine und Rollleine")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Mehr Tiefe zuklappen"))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(DEEPER_TEXT))
        compose.onNodeWithText(DEEPER_TEXT).assertIsDisplayed()
    }

    @Test
    fun aSingleLetterKeepsTheChaptersAndAsksForAWord() {
        showKnowledge()
        type("L")
        waitFor(NEEDS_WORD)
        compose.onNodeWithText(INTRO).assertIsDisplayed()
        type("e")
        waitFor("Treffer", substring = true)
    }

    /** One line below the field says what is going on - always there, so TalkBack hears it change and it stays in view. */
    @Test
    fun theStatusLineIsOneLiveRegionThatStaysInView() {
        showKnowledge()
        fun status(): Pair<Int, String> {
            val node = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNode()
            return node.id to node.config[SemanticsProperties.Text].joinToString { it.text }
        }
        val (id, read) = status()
        assertEquals(CHAPTERS, read)

        // Far down in the chapters, the hint still shows - and in the same place as the count before.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Beißhemmung und Welpengruppe"))
        assertGone(INTRO)
        type("L")
        waitFor(NEEDS_WORD)
        compose.onNodeWithText(NEEDS_WORD).assertIsDisplayed()
        assertEquals(id to NEEDS_WORD, status())

        type("eine")
        waitFor("2 Treffer")
        assertEquals(id to "2 Treffer", status())
        compose.onNodeWithContentDescription("Suche löschen").performClick()
        waitFor(CHAPTERS)
        assertEquals(id to CHAPTERS, status())
        type("Zebra")
        waitFor("Nichts gefunden")
        assertEquals(id to "Keine Treffer", status())
        assertEquals(1, compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNodes().size)
    }

    @Test
    fun pastedTextLongerThanTheLimitIsCutNotDropped() {
        showKnowledge()
        val pasted = "Leine" + " ".repeat(KnowledgeViewModel.MAX_QUERY_LENGTH)
        type(pasted)
        waitFor("2 Treffer")
        assertQuery(pasted.take(KnowledgeViewModel.MAX_QUERY_LENGTH))
    }

    @Test
    fun backClearsTheSearchBeforeLeavingThePage() {
        showKnowledge()
        type("Leine")
        waitFor("2 Treffer")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor(CHAPTERS)
        assertGone("2 Treffer")
        assertQuery("")
        assertFalse(compose.activity.isFinishing, "the first back only ends the search")
    }

    @Test
    fun theSearchSurvivesTheWayBackFromAnArticle() {
        val restoration = StateRestorationTester(compose)
        showKnowledge(restoration = restoration)
        type("Leine")
        waitFor("2 Treffer")
        // What the navigation does when an article opens on top and is closed again.
        restoration.emulateSavedInstanceStateRestore()
        waitFor("2 Treffer")
        assertQuery("Leine")
    }

    @Test
    fun withoutArticlesThereIsNothingToSearch() {
        compose.setContent {
            PfotenwissenTheme {
                KnowledgeScreen(
                    KnowledgeUiState(loading = false, query = "Leine", search = KnowledgeSearch.Results(emptyList())),
                    onOpen = { _, _ -> }, onSettings = {}, onQueryChange = {},
                )
            }
        }
        compose.onNodeWithText("Noch keine Artikel").assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size, "no search field")
        assertGone("Nichts gefunden")
    }

    @Test
    fun withoutSpeechRecognitionThereIsNoMicrophone() {
        showKnowledge()
        assertEquals(0, compose.onAllNodes(hasContentDescription("Spracheingabe")).fetchSemanticsNodes().size)
    }

    @Test
    fun whatWasSpokenBecomesTheQuery() {
        withSpeechRecognition()
        val launched = mutableListOf<Intent>()
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                launched += contract.createIntent(context, input)
                val spoken = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf("Mein Welpe beißt"))
                dispatchResult(requestCode, Activity.RESULT_OK, spoken)
            }
        }
        showKnowledge(registry)
        compose.onNodeWithContentDescription("Spracheingabe").performClick()
        waitFor("1 Treffer")
        assertQuery("Mein Welpe beißt")
        compose.onNodeWithText("Beißhemmung und Welpengruppe").assertIsDisplayed()

        val intent = launched.single()
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals(RecognizerIntent.LANGUAGE_MODEL_FREE_FORM, intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL))
        assertEquals("de-DE", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertEquals("Wonach suchst du?", intent.getStringExtra(RecognizerIntent.EXTRA_PROMPT))
        assertEquals(1, intent.getIntExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 0))
        assertEquals(true, intent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false))
    }

    /** The field takes as much as the search reads: a long spoken question keeps its end, where the problem often is. */
    @Test
    fun aLongSpokenQuestionKeepsItsEnd() {
        withSpeechRecognition()
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                val spoken = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(LONG_QUESTION))
                dispatchResult(requestCode, Activity.RESULT_OK, spoken)
            }
        }
        showKnowledge(registry)
        compose.onNodeWithContentDescription("Spracheingabe").performClick()
        waitFor("2 Treffer")
        assertQuery(LONG_QUESTION)
    }

    /** Of a spoken question beyond the limit the rest is lost, but it ends with a whole word, not with the "gege" of "gegen". */
    @Test
    fun aSpokenQuestionBeyondTheLimitEndsWithAWholeWord() {
        val spoken = "$LONG_QUESTION, seit zwei Wochen pöbelt er auch jeden Rüden an, was mache ich gegen dieses Leinenpöbeln"
        val limit = KnowledgeViewModel.MAX_QUERY_LENGTH
        assertTrue(spoken.length > limit && spoken[limit - 1].isLetter() && spoken[limit].isLetter(), "the limit falls inside a word")
        withSpeechRecognition()
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                dispatchResult(requestCode, Activity.RESULT_OK, Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(spoken)))
            }
        }
        showKnowledge(registry)
        compose.onNodeWithContentDescription("Spracheingabe").performClick()
        waitFor("2 Treffer")
        assertQuery(spoken.substringBefore(" gegen dieses"))
    }

    @Test
    fun cancelledSpeechInputChangesNothing() {
        assertNull(RecognizeSpeech.parseResult(Activity.RESULT_CANCELED, null))
        assertNull(RecognizeSpeech.parseResult(Activity.RESULT_OK, Intent()))
        val blank = Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf("  "))
        assertNull(RecognizeSpeech.parseResult(Activity.RESULT_OK, blank))
    }

    @Test
    fun ifSpeechInputCannotStartTheMicrophoneGoesAwayWithAShortNote() = speechInputFails(ActivityNotFoundException("gone"))

    /** A speech app whose screen others may only start with a permission. */
    @Test
    fun aSpeechAppThatRefusesToStartDoesNotCrashTheApp() = speechInputFails(SecurityException("Permission Denial: starting Intent"))

    private fun speechInputFails(failure: RuntimeException) {
        withSpeechRecognition()
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                throw failure
            }
        }
        showKnowledge(registry)
        compose.onNodeWithContentDescription("Spracheingabe").performClick()
        waitFor("Spracheingabe klappt auf diesem Gerät gerade nicht.")
        assertEquals(0, compose.onAllNodes(hasContentDescription("Spracheingabe")).fetchSemanticsNodes().size, "no second try")
    }

    @Test
    fun aQuickDoubleTapStartsSpeechInputOnce() {
        withSpeechRecognition()
        val pending = mutableListOf<Int>()
        lateinit var answer: (Int, String) -> Unit
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                pending += requestCode // the speech dialog is open now
            }
        }.also { r ->
            answer = { code, text ->
                r.dispatchResult(code, Activity.RESULT_OK, Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(text)))
            }
        }
        showKnowledge(registry)
        compose.onNodeWithContentDescription("Spracheingabe").performClick()
        compose.onNodeWithContentDescription("Spracheingabe").performClick()
        assertEquals(1, pending.size, "the second tap came while speech input was starting")

        compose.runOnUiThread { answer(pending.single(), "Welpe") }
        waitFor("1 Treffer")
        compose.onNodeWithContentDescription("Spracheingabe").performClick()
        assertEquals(2, pending.size, "after the answer, the microphone works again")
    }

    private fun waitFor(text: String, substring: Boolean) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty()
    }

    private companion object {
        const val CHAPTERS = "0 von 3 Artikeln gelesen"
        const val NEEDS_WORD = "Schreib ein Wort, nach dem du suchst, etwa „Leine“ oder „Angst“."
        const val DEEPER_TEXT = "Leslie McDevitt beschreibt dazu ein Spiel mit Blickkontakt."

        /** 232 characters, and what it is about comes at the end. */
        const val LONG_QUESTION = "Hallo, ich habe eine Frage zu meinem Hund, er ist drei Jahre alt und ein Mischling aus dem Tierheim, " +
            "wir haben ihn seit einem halben Jahr, und wenn wir spazieren gehen und ein anderer Hund kommt, dann bellt er und zieht an der Leine"
        const val INTRO = "Hintergrundwissen zum Nachlesen – jeweils kurz gefasst, „Mehr Tiefe“ klappst du bei Interesse auf. " +
            "Ganz freiwillig: Lernen und Spielen klappt auch ohne."
    }
}
