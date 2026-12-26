package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.TextUnit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.CONTENT_FORMAT
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** M15: the status line of the search names, in small letters, the words of the thesaurus it searched as well. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AlsoSearchedStatusTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var container: AppContainer
    private var small: TextUnit = TextUnit.Unspecified

    private val pack = ContentPack(
        format = CONTENT_FORMAT,
        id = "test",
        version = 1,
        title = "Testpaket",
        topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        categories = listOf(PackCategory("koerpersprache", "Körpersprache")),
        questions = List(4) { i -> PackQuestion("test-q-$i", "koerpersprache", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.") },
        articles = listOf(
            PackArticle(
                "test-rute", "koerpersprache", "Was die Rute verrät", teaser = "Hoch, tief oder in Bewegung.",
                sections = listOf(ArticleSection("Hoch und tief", "Eine tief getragene Rute zeigt oft Unsicherheit.")),
            ),
            PackArticle(
                "test-ohren", "koerpersprache", "Was die Ohren zeigen", teaser = "Nach vorn oder angelegt.",
                sections = listOf(ArticleSection("Nach vorn", "Nach vorn gerichtete Ohren zeigen Aufmerksamkeit.")),
            ),
        ),
        synonyms = listOf(SynonymGroup(listOf("Rute", "Schwanz"))),
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        assertTrue(PackValidator.validate(pack).isValid, PackValidator.validate(pack).errors.toString())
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
        compose.setContent {
            PfotenwissenTheme {
                small = MaterialTheme.typography.bodySmall.fontSize
                CompositionLocalProvider(LocalAppContainer provides container) { KnowledgeRoute(onOpen = { _, _ -> }, onSettings = {}) }
            }
        }
        waitFor("0 von 2 Artikeln gelesen")
    }

    @After
    fun tearDown() = container.database.close()

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun status(): AnnotatedString =
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNode().config[SemanticsProperties.Text].single()

    @Test
    fun aWordOfTheThesaurusThatFoundSomethingIsNamedInSmallLetters() {
        compose.onNode(hasSetTextAction()).performTextInput("Schwanz")
        waitFor("1 Treffer · auch gesucht: Rute")
        val line = status()
        val span = line.spanStyles.single()
        assertEquals(" · auch gesucht: Rute", line.text.substring(span.start, span.end))
        assertEquals(small, span.item.fontSize)
    }

    @Test
    fun aSearchWithoutTheThesaurusSaysOnlyTheHits() {
        compose.onNode(hasSetTextAction()).performTextInput("Ohren")
        waitFor("1 Treffer")
        assertEquals("1 Treffer", status().text)
        assertTrue(status().spanStyles.isEmpty())

        // The word of the group that the articles have: nothing else was searched with effect.
        compose.onNodeWithContentDescription("Suche löschen").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Rute")
        waitFor("1 Treffer")
        assertEquals("1 Treffer", status().text)
    }

    @Test
    fun aLongListIsCutAfterThreeWords() {
        assertEquals("Rute", alsoSearchedWords(listOf("Rute")))
        assertEquals("Rute, Wedeln, Fell", alsoSearchedWords(listOf("Rute", "Wedeln", "Fell")))
        assertEquals("Rute, Wedeln, Fell …", alsoSearchedWords(listOf("Rute", "Wedeln", "Fell", "Pfote")))
    }
}
