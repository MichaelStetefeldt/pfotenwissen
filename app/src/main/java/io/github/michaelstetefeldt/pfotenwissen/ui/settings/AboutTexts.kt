package io.github.michaelstetefeldt.pfotenwissen.ui.settings

/*
 * The texts of "Über" in the settings, in the order shown (see AboutSection). Fixed on purpose: no content pack can
 * change them or add a credit. README and release notes match them, but without the trainer's name and website address.
 */

/** How the content treats training approaches, and that it replaces no veterinary advice. */
const val ABOUT_APPROACHES = "Pfotenwissen stellt verschiedene Trainingsansätze nebeneinander und kennzeichnet den derzeitigen " +
    "Fachstandard. Eigene Übungen und Praxistipps sind belohnungsbasiert. Die Inhalte ersetzen keinen tierärztlichen Rat und " +
    "keine Verhaltensberatung – bei Schmerzen, Angst oder Aggression bitte Fachleute fragen."

/** "… von einer Fachperson aber noch nicht" stays as long as it is true. */
const val ABOUT_ORIGIN = "Wie die Inhalte entstanden sind: KI-gestützt nach einer festen fachlichen Vorgabe geschrieben und in " +
    "mehreren unabhängigen Durchgängen geprüft – von einer Fachperson aber noch nicht. Fehler entdeckt? " +
    "Schreib einen Kommentar unter die Erklärung, den Artikel oder die Übung und übertrage ihn unter „Meine Kommentare“."

const val ABOUT_LICENSES = "Lizenzen: Programmcode MIT, Inhalte (Fragen, Artikel, Übungen) CC BY-SA 4.0. " +
    "Verwendete Bibliotheken (AndroidX, Kotlin) stehen unter der Apache-Lizenz 2.0, die Vorlagen der Spiele zum " +
    "Abschalten unter der MIT-Lizenz."

/** Opens the full texts (LicensesScreen). */
const val ABOUT_LICENSE_TEXTS = "Lizenztexte anzeigen"

/**
 * Whether "Über" names the trainer: [TRAINER_CREDIT], [TRAINER_NOTE] and the button to her website. False leaves out
 * these three and changes nothing else.
 */
const val SHOW_TRAINER_CREDIT = true

const val TRAINER_NAME = "Hundetraining Maria Wahrstätter"

const val TRAINER_URL = "https://www.hundetraining-maria-wahrstaetter.at/"

/** Before her review of the content. "Fachlich gegengelesen" may only come after it (with a new app version). */
const val TRAINER_CREDIT = "Anregungen: $TRAINER_NAME"

/** Right after [TRAINER_CREDIT]: only there is it clear whose opinion "ihre" means. */
const val TRAINER_NOTE = "Die App stellt mehrere Trainingsansätze nebeneinander; nicht jede Aussage gibt ihre Meinung wieder."

const val TRAINER_WEBSITE = "Website öffnen"

/** What TalkBack says for [TRAINER_WEBSITE], which alone does not say whose website it is. */
const val TRAINER_WEBSITE_DESCRIPTION = "Website von $TRAINER_NAME öffnen"
