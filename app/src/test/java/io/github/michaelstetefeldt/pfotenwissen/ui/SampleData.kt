package io.github.michaelstetefeldt.pfotenwissen.ui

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
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.SourceEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CategoryStat
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizQuestion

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

    val pack = PackEntity(
        id = "hundeerziehung-grundwissen",
        topicId = "hundeerziehung",
        title = "Hundeerziehung – Grundwissen",
        description = "",
        version = 1,
        origin = PackOrigin.BUNDLED,
        sourceUrl = null,
        installedAt = 0,
        questionCount = 240,
        gameItemCount = 280,
    )

    val offer = PackOffer(
        entry = IndexEntry(
            id = "hundeerziehung-mythen",
            topic = "hundeerziehung",
            title = "Mythen & Faktencheck",
            description = "Verbreitete Irrtümer über Hunde – und was die Forschung dazu sagt.",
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
