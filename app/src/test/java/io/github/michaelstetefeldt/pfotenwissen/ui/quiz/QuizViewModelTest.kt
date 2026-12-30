package io.github.michaelstetefeldt.pfotenwissen.ui.quiz

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The quiz round as the learner sees it, including Android ending the app in the background. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class QuizViewModelTest {

    private lateinit var container: AppContainer
    private var uptime = 10_000L
    private val rounds = mutableListOf<QuizViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val pack = ContentPack(
            id = "test",
            version = 1,
            title = "Testpaket",
            topic = PackTopic("hundeerziehung", "Hundeerziehung"),
            categories = listOf(PackCategory("grund", "Grundlagen")),
            questions = List(12) { i ->
                PackQuestion(
                    id = "test-q-$i",
                    category = "grund",
                    question = "Frage $i?",
                    answers = listOf("A$i", "B$i", "C$i", "D$i"),
                    correct = listOf(i % 4),
                    explanation = "Weil.",
                )
            },
        )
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

    /** An answer may still be on its way into the database. Closed too early, it would fail, and the next test with it. */
    @After
    fun tearDown() {
        runBlocking { rounds.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        container.database.close()
        Dispatchers.resetMain()
    }

    private fun quiz(saved: SavedStateHandle, seed: Long) =
        QuizViewModel(container, QuizMode.LEARN, categoryId = null, saved = saved, seedSource = { seed }, uptimeMs = { uptime }).also { rounds += it }

    private fun QuizViewModel.ready(): QuizUiState = runBlocking { withTimeout(10_000) { state.first { !it.loading } } }

    /** What Android keeps: the saved values, copied as they would be into and out of a Bundle. */
    private fun SavedStateHandle.afterProcessDeath() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    /**
     * Runs [test] with Main as one thread of its own, as on a phone. The ViewModel saves each state from a collector on
     * Main. With the unconfined Main of the other tests, that collector runs on whichever thread set the state: after
     * dealing, a background thread, which could still be saving while the test thread copied the saved values. Then
     * the copy lacked the last answers, or it was empty and a new round was dealt.
     */
    private fun onOwnMainThread(test: () -> Unit) {
        val main = Executors.newSingleThreadExecutor { Thread(it, "main") }.asCoroutineDispatcher()
        Dispatchers.setMain(main)
        try {
            test()
        } finally {
            main.close()
        }
    }

    /** [block] on Main once Main has done what it was given before, like a tap on a phone. */
    private fun <T> onMain(block: () -> T): T = runBlocking(Dispatchers.Main) { block() }

    @Test
    fun theRunningRoundContinuesAfterAndroidEndedTheApp() = onOwnMainThread {
        val saved = SavedStateHandle()
        val first = quiz(saved, seed = 1)
        val dealt = first.ready()
        assertTrue(dealt.questions.size >= 2)

        val before = onMain {
            uptime += 1_000 // past the short pause that swallows double taps
            first.select(dealt.current!!.correct.first())
            first.next()
            uptime += 1_000
            first.dontKnow()
            first.state.value
        }
        assertEquals(1, before.index)
        assertEquals(listOf(true, false), before.results)

        // Android ends the app now. On its one main thread the ViewModel has saved the last state before this runs.
        val kept = onMain { saved.afterProcessDeath() }
        // A different seed: a new round would be dealt differently - the restored one must not be.
        val second = quiz(kept, seed = 99)
        val after = second.ready()
        assertEquals(before.questions.map { it.id }, after.questions.map { it.id })
        assertEquals(before.questions.map { it.options }, after.questions.map { it.options })
        assertEquals(before.questions.map { it.correct }, after.questions.map { it.correct })
        assertEquals(before.index, after.index)
        assertEquals(before.results, after.results)
        assertEquals(before.answered, after.answered)
        assertEquals(before.title, after.title)
    }

    @Test
    fun withNothingSavedANewRoundIsDealt() {
        val one = quiz(SavedStateHandle(), seed = 1).ready()
        val other = quiz(SavedStateHandle(), seed = 99).ready()
        assertNotEquals(one.questions.map { it.id to it.options }, other.questions.map { it.id to it.options })
        assertEquals(0, other.index)
    }

    @Test
    fun aCommentRemembersTheAnswerItselfNotItsPositionOnScreen() {
        val vm = quiz(SavedStateHandle(), seed = 1)
        val q = vm.ready().current!!
        vm.addComment("Ich halte diese Antwort auch für richtig.", shownAnswer = 2)
        runBlocking { withTimeout(10_000) { vm.state.first { it.commentSavedFor == q.id } } }
        val saved = runBlocking { container.comments.observeAll().first() }.single()
        assertEquals(q.id, saved.targetId)
        assertEquals(q.text, saved.context)
        assertEquals(q.answerOrder[2], saved.answerIndex, "original index, because the order is shuffled every round")
        assertEquals(q.options[2], saved.answerText)
    }

    @Test
    fun aDoubleTapDoesNotAnswerTheNextQuestionUnread() {
        val vm = quiz(SavedStateHandle(), seed = 1)
        val dealt = vm.ready()
        uptime += 1_000
        vm.dontKnow()
        vm.next()
        vm.dontKnow() // second tap of a double tap, same moment
        assertEquals(1, vm.state.value.index)
        assertEquals(null, vm.state.value.answered, "the new question is still open")
        assertEquals(1, vm.state.value.results.size)
        assertTrue(dealt.questions.size >= 2)
    }
}
