package io.github.michaelstetefeldt.pfotenwissen.ui

import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRef
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Exercise
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ExerciseGroup
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ExerciseListItem

/**
 * Sample exercises for the screenshots of "Üben" (kept factually correct, as they may end up in the README, like
 * [SampleData]). Written for the pictures, not taken from the packs; the ids follow the packs' pattern.
 */
object SamplePractice {
    val platz = Exercise(
        id = "hund-signale-ue-005",
        topicId = "hundeerziehung",
        categoryId = "signale",
        categoryTitle = "Signale & Grundgehorsam",
        title = "Platz",
        goal = "Dein Hund legt sich auf „Platz“ hin, wo er gerade ist, und bleibt liegen, bis das nächste Signal kommt.",
        body = ExerciseBody(
            distinction = "„Platz“ heißt: hinlegen, wo er gerade ist. „Decke“ heißt: zum Liegeplatz gehen. „Sitz“ heißt: hinsetzen.",
            steps = listOf(
                ExerciseStep(
                    "s1", "Aus dem Sitzen locken",
                    "Halt ein Futterstück an seine Nase und führ die Hand langsam zwischen den Vorderpfoten zum Boden. " +
                        "Liegt er, markierst du und legst das Futter zwischen seine Pfoten.",
                    criterion = "Klappt 8 von 10 Mal",
                ),
                ExerciseStep(
                    "s2", "Handzeichen",
                    "Mach dieselbe Bewegung mit leerer, flacher Hand. Die Belohnung kommt aus der anderen Hand.",
                    criterion = "Klappt 8 von 10 Mal ohne Futter in der Zeichenhand",
                ),
                ExerciseStep(
                    "s3", "Wort dazu",
                    "Sag erst „Platz“ und zeig dann die Hand. Mit der Zeit legt er sich schon beim Wort hin.",
                    criterion = "Er legt sich in 8 von 10 Fällen schon beim Wort hin",
                ),
                ExerciseStep(
                    "s4", "Schwerer machen",
                    "Steigere Dauer, Abstand oder Ablenkung, immer nur eins davon. Klappt es nicht mehr, geh einen Schritt zurück.",
                ),
            ),
            rules = listOf(
                "Drückst du ihn hinunter, verbindet er das Hinlegen mit Druck und legt sich ungern hin.",
                "Steht er auf, war die Hand meist zu schnell oder zu weit vorn.",
            ),
            alternatives = listOf(
                "Einfangen: Du markierst und belohnst, wenn er sich von selbst hinlegt. Das ist sehr ruhig, braucht am Anfang aber Geduld.",
                "Unter dem Bein durch: Du lockst ihn unter deinem angewinkelten Bein hindurch. Das hilft Hunden, die beim Locken " +
                    "aufstehen, passt für große Hunde aber kaum.",
            ),
            expectation = "Im Haus klappt es oft nach zwei bis drei Wochen. Liegenbleiben trotz Ablenkung dauert eher Monate.",
            safety = listOf("Üb auf weichem, rutschfestem Boden und nur wenige Wiederholungen am Stück. Das schont junge Gelenke."),
            basis = "vor allem Praxiswissen",
        ),
        articles = listOf(
            ArticleRef("hund-signale-ar-003", "Sitz, Platz und Bleib: Schritt für Schritt und ohne Druck"),
            ArticleRef("hund-belohnung-ar-002", "Wie ein Markersignal zur Belohnung wird"),
        ),
    )

    /** The first step is ticked, so the second one is "Jetzt dran". */
    val platzDone = setOf("s1")

    val groups = listOf(
        ExerciseGroup(
            "signale", "Signale & Grundgehorsam",
            listOf(
                ExerciseListItem("hund-signale-ue-001", "Markerwort", "Dein Hund lernt: Nach „Prima“ kommt sofort etwas Gutes.", stepsDone = 3, stepsTotal = 3),
                ExerciseListItem(
                    "hund-signale-ue-004", "Sitz", "Dein Hund setzt sich auf „Sitz“ hin und bleibt sitzen, bis du ihn freigibst.",
                    stepsDone = 2, stepsTotal = 4,
                ),
                ExerciseListItem(platz.id, platz.title, platz.goal, stepsDone = platzDone.size, stepsTotal = platz.steps.size),
                ExerciseListItem(
                    "hund-signale-ue-008", "Rückruf", "Dein Hund kommt auf sein Rückrufsignal zuverlässig zu dir, auch wenn es gerade spannend ist.",
                    stepsDone = 0, stepsTotal = 6,
                ),
            ),
        ),
        ExerciseGroup(
            "alltag", "Alltag & Zusammenleben",
            listOf(
                ExerciseListItem(
                    "hund-alltag-ue-001", "Alleinbleiben", "Dein Hund bleibt entspannt allein, erst kurz und dann Schritt für Schritt länger.",
                    stepsDone = 0, stepsTotal = 6,
                ),
                ExerciseListItem("hund-alltag-ue-003", "Autofahren", "Dein Hund steigt ruhig ins Auto und fährt entspannt mit.", stepsDone = 0, stepsTotal = 5),
            ),
        ),
    )
}
