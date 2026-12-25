package io.github.michaelstetefeldt.pfotenwissen.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.speech.RecognizerIntent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.WeeklyGoal
import io.github.michaelstetefeldt.pfotenwissen.data.db.CategoryEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameScore
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppSettings
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdate
import io.github.michaelstetefeldt.pfotenwissen.data.repo.BoxStats
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentNews
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackLevel
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackProfile
import io.github.michaelstetefeldt.pfotenwissen.data.repo.TagOption
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Totals
import io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState
import io.github.michaelstetefeldt.pfotenwissen.games.GameOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import io.github.michaelstetefeldt.pfotenwissen.games.ReviewEntry
import io.github.michaelstetefeldt.pfotenwissen.games.SortDeck
import io.github.michaelstetefeldt.pfotenwissen.games.baskets.BasketsScreen
import io.github.michaelstetefeldt.pfotenwissen.games.baskets.BasketsState
import io.github.michaelstetefeldt.pfotenwissen.games.blitz.BlitzScreen
import io.github.michaelstetefeldt.pfotenwissen.games.blitz.BlitzState
import io.github.michaelstetefeldt.pfotenwissen.games.blocks.BlocksScreen
import io.github.michaelstetefeldt.pfotenwissen.games.blocks.BlocksState
import io.github.michaelstetefeldt.pfotenwissen.games.conveyor.ConveyorScreen
import io.github.michaelstetefeldt.pfotenwissen.games.conveyor.ConveyorState
import io.github.michaelstetefeldt.pfotenwissen.games.memory.MemoryBoard
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.Ball
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.BallKind
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.SnookerScreen
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.SnookerState
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.Vec
import io.github.michaelstetefeldt.pfotenwissen.games.memory.MemoryScreen
import io.github.michaelstetefeldt.pfotenwissen.games.scenario.ScenarioScreen
import io.github.michaelstetefeldt.pfotenwissen.games.scenario.ScenarioSession
import io.github.michaelstetefeldt.pfotenwissen.games.sequence.SequenceScreen
import io.github.michaelstetefeldt.pfotenwissen.games.sequence.SequenceSession
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.CommentsScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.CommentsUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackProfileDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.focus.FocusScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.focus.FocusUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GameCardState
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GameHostScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GameHostState
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GamesScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GamesUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.home.HomeScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.home.HomeUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ArticleScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ArticleUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.KnowledgeScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.KnowledgeSearch
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.KnowledgeUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ReaderState
import io.github.michaelstetefeldt.pfotenwissen.ui.library.InstalledPack
import io.github.michaelstetefeldt.pfotenwissen.ui.library.LibraryScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.library.LibraryUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.library.TopicGroup
import io.github.michaelstetefeldt.pfotenwissen.ui.progress.ProgressScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.progress.ProgressUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.Answered
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.SettingsScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/**
 * Renders every screen with sample data into PNG files (app/screenshots/).
 * Record with: ./gradlew :app:recordRoborazziDebug  –  compare with: ./gradlew :app:compareRoborazziDebug
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val noop: () -> Unit = {}
    private val play = GameSettings(reduceMotion = false, haptics = false)

    private fun shot(name: String, dark: Boolean = false, withDialog: Boolean = false, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PfotenwissenTheme(darkTheme = dark) {
                Surface(color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        // A dialog has a window of its own: then the whole screen is captured.
        if (withDialog) captureScreenRoboImage("screenshots/$name.png") else compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    private val home = HomeUiState(
        loading = false,
        topics = listOf(SampleData.topic),
        topic = SampleData.topic,
        week = SampleData.week,
        today = SampleData.TODAY,
        dueCount = 3,
        roundSize = 5,
        focusText = "Leine & Spaziergang, Rückruf",
        focusActive = true,
        categories = SampleData.categories,
    )

    @Test
    fun home() = shot("01_lernen") { HomeScreen(home, { _, _ -> }, noop, noop, noop, noop) {} }

    @Test
    fun homeDark() = shot("01_lernen_dunkel", dark = true) { HomeScreen(home, { _, _ -> }, noop, noop, noop, noop) {} }

    @Test
    fun homeWithComments() = shot("26_lernen_kommentare") { HomeScreen(home.copy(unsentComments = 2), { _, _ -> }, noop, noop, noop, noop) {} }

    /** All notes at once, in their fixed order: own comments, a new app version, new content. */
    @Test
    fun homeWithNotes() = shot("27_lernen_hinweise") {
        val notes = home.copy(
            unsentComments = 1,
            appUpdate = AppUpdate("0.12.0", "https://github.com/MichaelStetefeldt/pfotenwissen/releases/tag/v0.12.0"),
            newContent = listOf(ContentNews("hundeerziehung-mythen", 2, "Mythen & Faktencheck", isUpdate = false)),
        )
        HomeScreen(notes, { _, _ -> }, noop, noop, noop, noop) {}
    }

    @Composable
    private fun QuizShot(state: QuizUiState) {
        QuizScreen(state, {}, noop, noop, noop, noop, noop, {}, noop, feedbackPrompt = FeedbackPrompt.Answered)
    }

    @Test
    fun quizMultiSelect() = shot("02_frage_mehrfach") {
        QuizShot(QuizUiState(loading = false, questions = listOf(SampleData.markerQuestion, SampleData.stressQuestion), index = 1, selected = setOf(0), results = listOf(true)))
    }

    @Test
    fun quizExplanation() = shot("03_erklaerung") {
        QuizShot(
            QuizUiState(
                loading = false,
                questions = listOf(SampleData.markerQuestion, SampleData.stressQuestion),
                selected = setOf(0),
                answered = Answered(correct = false, gaveUp = false),
                results = listOf(false),
            ),
        )
    }

    /**
     * The question before the first comment (Robolectric shows only the dialog window). On a narrower phone: on a
     * wider screen than its default one, Robolectric keeps resizing dialog windows that hold a text field.
     */
    @Test
    @Config(qualifiers = "w320dp-h711dp-420dpi")
    fun feedbackProfile() = shot("25_name_und_erfahrung", withDialog = true) {
        QuizShot(
            QuizUiState(
                loading = false,
                questions = listOf(SampleData.markerQuestion, SampleData.stressQuestion),
                selected = setOf(1),
                answered = Answered(correct = true, gaveUp = false),
                results = listOf(true),
            ),
        )
        FeedbackProfileDialog(initial = FeedbackProfile.None, onSave = {}, onDismiss = noop, onSkip = noop)
    }

    @Test
    fun quizSummary() = shot("04_auswertung") {
        QuizShot(
            QuizUiState(
                loading = false,
                questions = listOf(
                    SampleData.markerQuestion,
                    SampleData.stressQuestion,
                    SampleData.markerQuestion.copy(id = "s3", text = "Was bedeutet „positive Verstärkung“?"),
                    SampleData.markerQuestion.copy(id = "s4", text = "Woran merkst du, dass ein Spaziergang deinen Hund gerade überfordert?"),
                    SampleData.markerQuestion.copy(id = "s5", text = "Warum übst du ein neues Signal zuerst in reizarmer Umgebung?"),
                ),
                index = 4,
                answered = Answered(true, false),
                results = listOf(true, true, false, true, true),
                finished = true,
                interlude = MiniGames.byId("blocks"),
            ),
        )
    }

    @Test
    fun focus() = shot("05_fokus") {
        FocusScreen(
            FocusUiState(
                loading = false,
                topicId = "hundeerziehung",
                focus = Focus(tags = setOf("rueckruf"), categories = setOf("leine")),
                categories = SampleData.categories.map { CategoryEntity("hundeerziehung", it.id, it.title, "", 0) },
                tags = listOf(
                    TagOption("belohnung", "Belohnung", 41),
                    TagOption("koerpersprache", "Körpersprache", 33),
                    TagOption("rueckruf", "Rückruf", 18),
                    TagOption("leine", "Leinenführigkeit", 17),
                    TagOption("welpe", "Welpen", 15),
                ),
                matching = 46,
                total = 270,
            ),
            {}, {}, {}, noop, noop,
        )
    }

    @Test
    fun games() = shot("06_spiele") {
        GamesScreen(
            GamesUiState(
                loading = false,
                games = MiniGames.all.map { GameCardState(it, playable = true, best = if (it.id == "memory") GameScore("memory", 88, 100) else null) },
            ),
            {}, noop,
        )
    }

    @Test
    fun gameIntro() = shot("07_spiel_intro") {
        GameHostScreen(MiniGames.byId("blocks"), null, GameHostState.Intro(focusIgnored = false, best = GameScore("blocks", 7, 10)), play, noop, {}, noop)
    }

    @Test
    fun blitz() = shot("08_blitzrunde") {
        val state = BlitzState(SampleData.trueFalse, 60_000).apply {
            answer(false)
            tick(17_000)
        }
        BlitzScreen(state, play) {}
    }

    @Test
    fun memory() = shot("09_memory") {
        val board = MemoryBoard(SampleData.pairs, Random(4)).apply {
            fun idx(p: Int, term: Boolean) = cards.indexOfFirst { it.pairIndex == p && it.isTerm == term }
            tap(idx(0, true))
            tap(idx(0, false))
            tap(idx(2, true))
            tap(idx(3, false))
        }
        MemoryScreen(board, play) {}
    }

    @Test
    fun sequence() = shot("10_reihenfolge") {
        val game = SequenceSession(listOf(SampleData.sequence), Random(5)).apply {
            current.tap(0)
            current.tap(2)
        }
        SequenceScreen(game, play) {}
    }

    @Test
    fun scenario() = shot("11_hund_verstehen") {
        val game = ScenarioSession(listOf(SampleData.scenario), Random(6), rounds = 1).apply { choose(correctDisplay) }
        ScenarioScreen(game, play) {}
    }

    @Test
    fun conveyor() = shot("12_fliessband") {
        val state = ConveyorState(SortDeck(SampleData.sortSet, Random(7))).apply { repeat(50) { tick(50) } }
        ConveyorScreen(state, play) {}
    }

    @Test
    fun blocks() = shot("13_kloetzchen") {
        val state = BlocksState(SortDeck(SampleData.sortSet, Random(8)), Random(9)).apply {
            // Two wrong blocks pile up, the third one is falling.
            repeat(2) {
                val wrong = 1 - deck.current!!.category
                tapColumn(wrong)
                if (landing == null) drop()
                repeat(40) { tick(50) }
            }
            repeat(40) { tick(50) }
        }
        BlocksScreen(state, play) {}
    }

    @Test
    fun baskets() = shot("14_sortierkoerbe") {
        val state = BasketsState(SortDeck(SampleData.sortSet, Random(10))).apply {
            choose(1 - deck.current!!.category)
        }
        BasketsScreen(state, play) {}
    }

    @Test
    fun snooker() = shot("19_snooker") {
        val state = SnookerState(SampleData.trueFalse) {
            listOf(
                Ball(BallKind.CUE, Vec(0.42f, 1.42f)),
                Ball(BallKind.SAYS_TRUE, Vec(0.3f, 0.62f)),
                Ball(BallKind.SAYS_FALSE, Vec(0.72f, 0.95f)),
            )
        }
        SnookerScreen(state, play, {}, previewPull = Vec(0.045f, 0.3f))
    }

    @Test
    fun gameResult() = shot("15_spiel_ergebnis") {
        val outcome = GameOutcome(
            score = 8,
            maxScore = 10,
            durationMs = 60_000,
            headline = "8 von 10 richtig",
            review = listOf(
                ReviewEntry(SampleData.trueFalse[0].statement, "Stimmt nicht.", SampleData.trueFalse[0].explanation, correct = false),
                ReviewEntry(SampleData.trueFalse[1].statement, "Stimmt.", SampleData.trueFalse[1].explanation, correct = true),
            ),
        )
        GameHostScreen(MiniGames.byId("blitz"), null, GameHostState.Result(outcome, newBest = true, saving = false), play, noop, {}, noop)
    }

    @Test
    fun progress() = shot("16_fortschritt") {
        val start = SampleData.weekStart
        val weeks = (7 downTo 0).map { back ->
            val s = start - 7 * back
            val days = if (back == 0) listOf(s, s + 2) else (0 until (2 + back % 4)).map { s + it }
            WeeklyGoal.Week(s, days, 4)
        }
        ProgressScreen(
            ProgressUiState(
                loading = false,
                weeks = weeks,
                today = SampleData.TODAY,
                boxes = BoxStats(intArrayOf(150, 24, 31, 28, 22, 15), 270),
                categories = SampleData.categories,
                totals = Totals(answered = 412, correct = 309, games = 23),
            ),
            noop,
        )
    }

    @Test
    fun library() = shot("17_bibliothek") {
        LibraryScreen(
            state = LibraryUiState(
                loading = false,
                groups = listOf(TopicGroup(SampleData.topic, listOf(InstalledPack(SampleData.pack, removable = false)))),
                selectedTopic = "hundeerziehung",
                update = UpdateState.Done(listOf(SampleData.offer), emptyList(), 0),
                sources = listOf(SampleData.source),
                lastCheck = 1_766_570_400_000,
            ),
            message = null,
            onMessageShown = noop,
            onCheck = noop,
            onInstall = {},
            onUninstall = {},
            onImportFile = noop,
            onSelectTopic = {},
            onAddSource = {},
            onRemoveSource = {},
            onToggleSource = { _, _ -> },
            onSettings = noop,
        )
    }

    @Test
    fun settings() = shot("18_einstellungen") {
        SettingsScreen(AppSettings(), resetDone = false, onChange = {}, onReset = noop, onBack = noop)
    }

    /** Most phones have speech recognition, so the search field shows its microphone. */
    private fun withSpeechRecognition() {
        val recognizer = ComponentName("com.example.speech", "com.example.speech.RecognizeActivity")
        shadowOf(ApplicationProvider.getApplicationContext<Context>().packageManager).apply {
            addActivityIfNotPresent(recognizer)
            addIntentFilterForActivity(recognizer, IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { addCategory(Intent.CATEGORY_DEFAULT) })
        }
    }

    @Test
    fun knowledge() {
        withSpeechRecognition()
        shot("20_wissen") {
            KnowledgeScreen(KnowledgeUiState(loading = false, chapters = SampleData.chapters), onOpen = { _, _ -> }, onSettings = noop, onQueryChange = {})
        }
    }

    @Test
    fun knowledgeSearch() {
        withSpeechRecognition()
        val query = "Leine ziehen"
        shot("24_wissen_suche") {
            KnowledgeScreen(
                KnowledgeUiState(
                    loading = false,
                    chapters = SampleData.chapters,
                    query = query,
                    search = KnowledgeSearch.Results(SampleData.searchHits(query)),
                ),
                onOpen = { _, _ -> },
                onSettings = noop,
                onQueryChange = {},
            )
        }
    }

    @Composable
    private fun ArticleShot(deeperOpen: Boolean, firstItem: Int = 0) {
        ArticleScreen(
            state = ArticleUiState(loading = false, article = SampleData.article, read = false, comments = 1),
            deeperOpen = deeperOpen,
            onToggleDeeper = noop,
            readerState = ReaderState.Idle,
            onRead = noop,
            onStopReading = noop,
            onReachedEnd = noop,
            onAddComment = {},
            onComments = noop,
            onBack = noop,
            feedbackPrompt = FeedbackPrompt.Answered,
            listState = rememberLazyListState(initialFirstVisibleItemIndex = firstItem),
        )
    }

    @Test
    fun article() = shot("21_artikel") { ArticleShot(deeperOpen = false) }

    @Test
    fun articleDeeper() = shot("22_artikel_mehr_tiefe") { ArticleShot(deeperOpen = true, firstItem = 4) }

    @Test
    fun comments() = shot("23_kommentare") {
        CommentsScreen(
            state = CommentsUiState(loading = false, comments = SampleData.comments, profile = FeedbackProfile("Alex", FeedbackLevel.PRO)),
            onBack = noop,
            onEdit = { _, _ -> },
            onDelete = {},
            onAddAppComment = {},
            onGitHub = {},
            onShare = noop,
            feedbackPrompt = FeedbackPrompt.Answered,
        )
    }
}
