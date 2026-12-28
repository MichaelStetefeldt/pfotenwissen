package io.github.michaelstetefeldt.pfotenwissen.ui

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeSet
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackOffer
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.core.content.PairItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.ScenarioItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.SequenceItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.TrueFalseItem
import io.github.michaelstetefeldt.pfotenwissen.core.learn.WeeklyGoal
import io.github.michaelstetefeldt.pfotenwissen.core.search.ArticleSearchIndex
import io.github.michaelstetefeldt.pfotenwissen.core.search.SearchableArticle
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.SourceEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Article
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleChapter
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleListItem
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRef
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CategoryStat
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Comment
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizQuestion
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.KnowledgeHit

/** Realistic sample content for screenshot tests (kept factually correct, as it may end up in the README). */
object SampleData {
    const val TODAY = 20_446L // a Wednesday (epoch day 0 was a Thursday)
    val weekStart = WeeklyGoal.weekStart(TODAY)

    val topic = TopicEntity("hundeerziehung", "Hundeerziehung", "Grundwissen für den Alltag mit Hund", "🐕")

    val week = WeeklyGoal.Week(weekStart, listOf(weekStart, weekStart + 2), goal = 4)

    val categories = listOf(
        CategoryStat("lernen", "So lernen Hunde", total = 30, answered = 18, safe = 9),
        CategoryStat("belohnung", "Belohnung, Timing & Marker", total = 30, answered = 10, safe = 4),
        CategoryStat("leine", "Leine & Spaziergang", total = 30, answered = 4, safe = 1),
        CategoryStat("koerpersprache", "Körpersprache & Kommunikation", total = 30, answered = 0, safe = 0),
    )

    val markerQuestion = QuizQuestion(
        id = "hund-belohnung-mc-001",
        categoryId = "belohnung",
        categoryTitle = "Belohnung, Timing & Marker",
        text = "Wann sollte ein Markersignal (z. B. Clicker) kommen?",
        options = listOf(
            "Ein paar Sekunden später, wenn der Hund ruhig ist",
            "Genau in dem Moment, in dem der Hund das gewünschte Verhalten zeigt",
            "Kurz bevor der Hund das Verhalten zeigt, als Ankündigung",
            "Erst, wenn das Leckerli schon im Maul ist",
        ),
        correct = setOf(1),
        explanation = "Der Marker hält den Moment fest, für den es gleich eine Belohnung gibt. Kommt er zu spät, " +
            "bestätigst du womöglich etwas anderes – etwa das Aufstehen nach dem Sitz.",
        nuance = "Perfektes Timing ist Übungssache. Wichtig ist vor allem, dass auf den Marker immer eine Belohnung folgt.",
        source = null,
        difficulty = 1,
        tags = listOf("marker", "timing"),
        article = ArticleRef("hund-belohnung-ar-002", "Warum der Marker im richtigen Moment kommt"),
    )

    val article = Article(
        id = "hund-belohnung-ar-002",
        topicId = "hundeerziehung",
        categoryTitle = "Belohnung, Timing & Marker",
        title = "Warum der Marker im richtigen Moment kommt",
        teaser = "Ein Markersignal sagt deinem Hund: genau das war es. Dafür muss es pünktlich sein.",
        body = ArticleBody(
            summary = listOf(
                "Ein Marker kündigt die Belohnung an und hält den richtigen Moment fest.",
                "Kommt er zu spät, belohnst du womöglich etwas anderes.",
                "Auf jeden Marker folgt eine Belohnung – sonst verliert er seine Bedeutung.",
            ),
            sections = listOf(
                ArticleSection(
                    "Was ein Marker ist",
                    "Ein Marker ist ein kurzes Signal, etwa ein Klick oder ein Wort wie „Yes“. Dein Hund lernt: Nach diesem Signal kommt etwas Gutes. " +
                        "So kannst du ein Verhalten genau in dem Moment bestätigen, in dem es passiert – auch wenn das Leckerli erst eine Sekunde später kommt.",
                ),
                ArticleSection(
                    "So übst du das Timing",
                    "Gutes Timing ist Übungssache. Übe zuerst ohne Hund.",
                    points = listOf("Lass einen Ball fallen und klick, wenn er den Boden berührt.", "Markiere dann einfache Bewegungen deines Hundes."),
                ),
            ),
            tip = "Lade den Marker zuerst auf: Signal, dann sofort ein Leckerli – etwa zehnmal hintereinander, ohne dass dein Hund etwas tun muss.",
            deeper = listOf(
                ArticleSection(
                    "Clicker oder Wort?",
                    "Studien finden bisher keinen klaren Vorteil des Clickers gegenüber einem Markerwort. Entscheidend sind Timing und eine verlässliche Belohnung.",
                ),
            ),
            sources = listOf("Chiandetti et al. (2016): Can clicker training facilitate conditioning in dogs? – Applied Animal Behaviour Science"),
        ),
        minutes = 2,
    )

    val chapters = listOf(
        ArticleChapter(
            "belohnung", "Belohnung, Timing & Marker",
            listOf(
                ArticleListItem("hund-belohnung-ar-001", "Was für deinen Hund wirklich eine Belohnung ist", "Futter, Spiel, Schnüffeln: Was zählt, entscheidet dein Hund.", 2, read = true),
                ArticleListItem("hund-belohnung-ar-002", "Warum der Marker im richtigen Moment kommt", "Ein Markersignal sagt deinem Hund: genau das war es.", 2, read = false),
            ),
        ),
        ArticleChapter(
            "leine", "Leine & Spaziergang",
            listOf(ArticleListItem("hund-leine-ar-001", "Warum Hunde an der Leine ziehen", "Ziehen ist selten Sturheit – meist hat es sich gelohnt.", 2, read = false)),
        ),
    )

    private class SearchSample(val item: ArticleListItem, val chapter: String, val text: String)

    /** Real articles, shortened: title, teaser and one sentence each. */
    private val searchSamples = listOf(
        SearchSample(
            ArticleListItem(
                "hund-leine-ar-001", "Warum Hunde an der Leine ziehen",
                "Warum Ziehen so verbreitet und so hartnäckig ist – und was das für dein Training bedeutet.", 2, read = true,
            ),
            "Leine & Spaziergang",
            "Strafft sich die Leine und es geht trotzdem weiter, lernt dein Hund: Ziehen bringt mich ans Ziel.",
        ),
        SearchSample(
            ArticleListItem(
                "hund-leine-ar-002", "Lockere Leine üben – ohne Ruck und Druck",
                "Welche Methoden beim Leinentraining helfen – und warum Ruck, Würge- und Stachelhalsband keine Abkürzung sind.", 2, read = false,
            ),
            "Leine & Spaziergang",
            "Gleichzeitig lohnt sich das Ziehen weiter, weil der Hund trotzdem vorankommt.",
        ),
        SearchSample(
            ArticleListItem(
                "hund-leine-ar-004", "Lange Leinen: Was Schleppleine und Rollleine unterscheidet",
                "Wie du die Schleppleine sicher nutzt und warum die Rollleine das Training an lockerer Leine erschwert.", 2, read = false,
            ),
            "Leine & Spaziergang",
            "Eine Rollleine steht ständig unter leichtem Zug – dein Hund lernt dabei eher, dass Ziehen normal ist und sich lohnt.",
        ),
        SearchSample(
            ArticleListItem(
                "hund-welpen-ar-003", "Spielen will gelernt sein: Beißhemmung und Welpengruppe",
                "Warum Welpen zwicken, wie sie lernen, ihr Maul sanft einzusetzen, und woran du faires Spiel erkennst.", 2, read = false,
            ),
            "Welpen & Junghunde",
            "Beißen im Spiel ist bei Welpen normal, denn sie erkunden die Welt mit dem Maul.",
        ),
        SearchSample(
            ArticleListItem(
                "hund-stress-ar-005", "Geräuschangst und Silvester: früh vorbereiten lohnt sich",
                "Mit Vorlauf, guter Sicherung und tierärztlicher Hilfe kommt dein Hund besser durch laute Nächte.", 2, read = false,
            ),
            "Stress, Angst & Wohlbefinden",
            "Geräuschangst lässt sich meist nur in kleinen Schritten abbauen, und das braucht Wochen bis Monate.",
        ),
        SearchSample(
            ArticleListItem(
                "hund-problemverhalten-ar-004", "Leinenreaktivität: Frust und Angst an der Leine",
                "Warum manche Hunde an der Leine bellen und vorspringen – und wie Abstand, die richtige Reihenfolge und das Schau-Spiel helfen.", 2,
                read = false,
            ),
            "Problemverhalten verstehen",
            "Eher Frust: Im Freilauf ist er freundlich, an der Leine zieht er nach vorn und fiept.",
        ),
    )

    /** What the real search finds in [searchSamples]. */
    fun searchHits(query: String): List<KnowledgeHit> {
        val index = ArticleSearchIndex.build(
            searchSamples.map { s ->
                SearchableArticle(s.item.id, s.item.title, s.item.teaser, ArticleBody(sections = listOf(ArticleSection("Abschnitt", s.text))))
            },
        )
        return index.search(query).hits.map { hit ->
            val sample = searchSamples.single { it.item.id == hit.articleId }
            KnowledgeHit(sample.item, sample.chapter, hit.titleMatches, hit.snippet, hit.snippetMatches, hit.inDeeper)
        }
    }

    val comments = listOf(
        Comment(
            1, CommentTarget.QUESTION, "hund-leine-mc-002", "Warum fällt vielen Hunden das Gehen an lockerer Leine anfangs schwer?",
            answerIndex = 1, answerText = "Menschen gehen für sie langsam und geradeaus",
            text = "Bei meinem Hund ist es eher die Aufregung am Anfang des Spaziergangs.", createdAt = 1_766_570_400_000, updatedAt = 1_766_570_400_000, sentAt = null,
        ),
        Comment(
            2, CommentTarget.APP, null, "Pfotenwissen allgemein", null, null,
            "Ein dunkles Design für abends wäre toll.", 1_766_484_000_000, 1_766_484_000_000, sentAt = 1_766_570_000_000,
        ),
    )

    val stressQuestion = QuizQuestion(
        id = "hund-stress-mc-004",
        categoryId = "stress",
        categoryTitle = "Stress, Angst & Wohlbefinden",
        text = "Welche Beobachtungen können – im Zusammenhang betrachtet – auf Stress hindeuten?",
        options = listOf(
            "Häufiges Gähnen, obwohl der Hund nicht müde ist",
            "Lockerer Körper und weicher Blick",
            "Hecheln ohne Hitze oder Anstrengung",
            "Entspanntes Dösen in Seitenlage",
        ),
        correct = setOf(0, 2),
        explanation = "Gähnen und Hecheln ohne erkennbaren Anlass können Stresszeichen sein. Einzelne Signale sagen wenig – " +
            "entscheidend sind Situation und Gesamtbild.",
        nuance = null,
        source = null,
        difficulty = 2,
        tags = listOf("stress", "koerpersprache"),
    )

    /** With the 13 exercises of 0.12 (ten signals, three for everyday life): the library names them. */
    val pack = PackEntity(
        id = "hundeerziehung-grundwissen",
        topicId = "hundeerziehung",
        title = "Hundeerziehung – Grundwissen",
        description = "Lernen, Belohnung, Signale, Leine, Welpen, Körpersprache, Stress, Alltag, Problemverhalten und Trainingsansätze. " +
            "Dazu Übungen zum Mitmachen (ab App-Version 0.12).",
        version = 1,
        origin = PackOrigin.BUNDLED,
        sourceUrl = null,
        installedAt = 0,
        questionCount = 240,
        gameItemCount = 280,
        exerciseCount = 13,
    )

    val offer = PackOffer(
        entry = IndexEntry(
            id = "hundeerziehung-mythen",
            topic = "hundeerziehung",
            title = "Mythen & Faktencheck",
            description = "Verbreitete Annahmen über Hunde und was Studien dazu zeigen.",
            version = 1,
            file = "packs/hundeerziehung-mythen.json",
            size = 61_000,
            questions = 32,
            gameItems = 40,
        ),
        sourceUrl = "https://raw.githubusercontent.com/MichaelStetefeldt/pfotenwissen/main/content/index.json",
        packUrl = "https://raw.githubusercontent.com/MichaelStetefeldt/pfotenwissen/main/content/packs/hundeerziehung-mythen.json",
        status = PackStatus.NEW,
        installedVersion = null,
    )

    val source = SourceEntity(
        url = "https://raw.githubusercontent.com/MichaelStetefeldt/pfotenwissen/main/content/index.json",
        name = "Pfotenwissen (offiziell)",
        enabled = true,
        builtIn = true,
        lastChecked = null,
        lastError = null,
    )

    val trueFalse = listOf(
        TrueFalseItem("tf1", "lernen", "Negative Verstärkung bedeutet, dass der Hund bestraft wird.", false, "„Negativ“ heißt: Etwas Unangenehmes endet – das Verhalten wird dadurch häufiger."),
        TrueFalseItem("tf2", "lernen", "Belohnungen wirken am stärksten, wenn sie unmittelbar auf das Verhalten folgen.", true, "Je enger der zeitliche Zusammenhang, desto leichter verknüpft der Hund."),
        TrueFalseItem("tf3", "leine", "Ein Hund, der an der Leine zieht, will die Führung übernehmen.", false, "Ziehen lohnt sich meist schlicht: Es geht schneller voran. Mit Dominanz hat das nichts zu tun."),
    )

    val pairs = listOf(
        PairItem("pa1", "lernen", "Shaping", "Verhalten in kleinen Schritten aufbauen"),
        PairItem("pa2", "lernen", "Generalisierung", "Ein Signal klappt auch an neuen Orten"),
        PairItem("pa3", "belohnung", "Marker", "Signal, das den richtigen Moment festhält"),
        PairItem("pa4", "lernen", "Extinktion", "Verhalten verschwindet, weil es sich nicht mehr lohnt"),
        PairItem("pa5", "stress", "Beschwichtigung", "Signale, die Konflikte entschärfen sollen"),
        PairItem("pa6", "lernen", "Gegenkonditionierung", "Auslöser wird mit etwas Angenehmem verknüpft"),
    )

    val sortSet = CategorizeSet(
        id = "ka1",
        category = "koerpersprache",
        title = "Eher entspannt oder eher angespannt?",
        categories = listOf("Eher entspannt", "Eher angespannt"),
        items = listOf(
            CategorizeEntry("Weicher, blinzelnder Blick", 0, "Ein weicher Blick passt zu Entspannung."),
            CategorizeEntry("Eingeklemmte Rute", 1, "Eine tief eingeklemmte Rute zeigt meist Unsicherheit."),
            CategorizeEntry("Locker offenes Maul", 0),
            CategorizeEntry("Starrer, fixierender Blick", 1, "Fixieren kann Anspannung oder Drohung bedeuten."),
            CategorizeEntry("Erstarren mitten in der Bewegung", 1),
            CategorizeEntry("Wedeln mit dem ganzen Hinterteil", 0),
        ),
        explanation = "Einzelne Signale sind nur Hinweise – achte immer auf den ganzen Hund und die Situation.",
    )

    val sequence = SequenceItem(
        id = "re1",
        category = "lernen",
        title = "Ein neues Verhalten mit Shaping aufbauen",
        instruction = "Bring die Schritte in eine sinnvolle Reihenfolge.",
        steps = listOf("Marker aufbauen", "Erste kleine Annäherung belohnen", "Kriterium schrittweise erhöhen", "Signal einführen"),
        explanation = "Erst wenn das Verhalten zuverlässig gezeigt wird, lohnt sich ein Signal.",
    )

    val scenario = ScenarioItem(
        id = "si1",
        category = "koerpersprache",
        title = "Besuch im Flur",
        situation = "Ein Gast beugt sich zur Begrüßung über deinen Hund. Der Hund dreht den Kopf weg, leckt sich über die Nase und weicht einen Schritt zurück.",
        question = "Was zeigt dir dein Hund vermutlich?",
        options = listOf(
            "Er fühlt sich unwohl und möchte Abstand",
            "Er freut sich und will spielen",
            "Er ist stur und ignoriert den Gast",
            "Er hat Hunger",
        ),
        correct = 0,
        explanation = "Kopf abwenden, Nase lecken und Zurückweichen zusammen sprechen für Unbehagen. Gib deinem Hund Raum und bitte Gäste, ihn von selbst kommen zu lassen.",
    )
}
