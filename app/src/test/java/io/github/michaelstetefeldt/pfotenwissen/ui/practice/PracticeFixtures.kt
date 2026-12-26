package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import android.content.Context
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.CONTENT_FORMAT
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackExercise
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLinkEntry
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import kotlin.test.assertTrue

/** A bundled pack with exercises in two chapters, and the app with it installed (offline), for the tests of "Üben". */
internal object PracticeFixtures {
    const val SIT = "test-signale-ue-001"
    const val DOWN = "test-signale-ue-002"
    const val CAR = "test-alltag-ue-001"
    const val ARTICLE = "test-signale-ar-001"
    const val ARTICLE_TITLE = "Wie dein Hund ein Signal lernt"

    /** The source of "Sitz", with a link in the pack (made up, like its DOI). */
    const val SOURCE = "Muster (2019): Sitz im Alltag – Beispielzeitschrift"
    const val SOURCE_LINK = "https://doi.org/10.1000/muster-2019"

    /** Linked from "Sitz" and "Platz", but not in the pack: the page leaves it out. */
    const val MISSING_ARTICLE = "test-signale-ar-099"

    val sitSteps = listOf(
        ExerciseStep("s1", "Locken", "Führ ein Futterstück langsam über seinen Kopf nach hinten.", criterion = "Klappt 8 von 10 Mal"),
        ExerciseStep("s2", "Handzeichen", "Mach dieselbe Bewegung mit leerer Hand.", criterion = "Klappt 8 von 10 Mal ohne Futter"),
        ExerciseStep("s3", "Wort dazu", "Sag erst „Sitz“ und zeig dann die Hand."),
    )

    val sit = PackExercise(
        SIT, "signale", "Sitz",
        goal = "Dein Hund setzt sich auf „Sitz“ hin.",
        steps = sitSteps,
        rules = listOf("Drückst du ihn hinunter, lernt er Druck statt Sitz."),
        expectation = "Im Haus oft nach ein bis zwei Wochen.",
        safety = listOf("Kurze Einheiten schonen junge Gelenke."),
        articles = listOf(ARTICLE, MISSING_ARTICLE),
        sources = listOf(SOURCE),
        tags = listOf("signale"),
    )

    fun pack(withExercises: Boolean = true) = ContentPack(
        format = CONTENT_FORMAT,
        id = "test",
        version = 1,
        title = "Testpaket",
        topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        categories = listOf(
            PackCategory("leine", "Leine & Spaziergang"),
            PackCategory("signale", "Signale & Grundgehorsam"),
            PackCategory("alltag", "Alltag & Zusammenleben"),
        ),
        questions = List(4) { i -> PackQuestion("test-leine-mc-$i", "leine", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.") },
        articles = listOf(
            PackArticle(
                ARTICLE, "signale", ARTICLE_TITLE, teaser = "Wort, Geste und Zeitpunkt.",
                sections = listOf(ArticleSection("Worum es geht", "Erst die Geste, dann das Wort.")),
            ),
        ),
        exercises = if (!withExercises) {
            emptyList()
        } else {
            listOf(
                sit,
                PackExercise(
                    DOWN, "signale", "Platz", goal = "Dein Hund legt sich auf „Platz“ hin.",
                    steps = listOf(ExerciseStep("s1", "Locken", "Führ das Futter zum Boden.", "Klappt 8 von 10 Mal"), ExerciseStep("s2", "Wort dazu", "Sag erst das Wort.")),
                    // Only an article the pack does not have.
                    articles = listOf(MISSING_ARTICLE),
                ),
                PackExercise(
                    CAR, "alltag", "Autofahren", goal = "Dein Hund fährt entspannt mit.",
                    steps = listOf(ExerciseStep("s1", "Einsteigen", "Leg Futter in den Kofferraum.", "Er steigt 5 Tage lang ruhig ein"), ExerciseStep("s2", "Kurze Fahrt", "Fahr einmal um den Block.")),
                ),
            )
        },
        sourceLinks = if (withExercises) listOf(SourceLinkEntry(SOURCE, listOf(SourceLink(SOURCE_LINK)))) else emptyList(),
    )

    /** The app at its first start with [bundled] in the APK; null: an app without any pack. */
    fun app(context: Context, bundled: ContentPack? = pack()): AppContainer {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        if (bundled != null) {
            // A bundled pack that fails the check would be skipped without a word.
            val report = PackValidator.validate(bundled)
            assertTrue(report.isValid, report.errors.toString())
        }
        val app = AppContainer(
            context,
            database = AppDatabase.inMemory(context),
            fetcher = object : ContentFetcher {
                override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
            },
            bundled = object : BundledAssets {
                override fun packFiles() = if (bundled == null) emptyList() else listOf("test.json")
                override fun read(name: String) = ContentJson.encodePack(requireNotNull(bundled)).encodeToByteArray()
            },
        )
        runBlocking { app.content.ensureReady() }
        return app
    }
}
