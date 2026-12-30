package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.runtime.Composable
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.GameOrigin
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxRecord
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxVariant

/** A dachshund collects treats and grows longer with every one. */
object DachshundGame : RelaxGame {
    override val id = "dackel"
    override val title = "Langer Dackel"
    override val emoji = "🐕"
    override val tagline = "Sammle Leckerlis und werde immer länger."
    override val howTo = "Lenk den Dackel zu den Leckerlis: Wisch in eine Richtung oder tipp auf die Pfeile. Mit jedem Leckerli wird er " +
        "ein Feld länger. Läuft er am Rand hinaus, kommt er auf der anderen Seite wieder herein." +
        "\n\n" +
        "Ist er sich selbst im Weg, bleibt er einfach stehen, bis du ihn woandershin lenkst. Schluss ist erst, wenn er ganz " +
        "eingerollt ist und in keine Richtung mehr kann, wenn der Garten voll ist oder wenn du „Feierabend“ tippst." +
        "\n\n" +
        "Bei „Schritt für Schritt“ geht er nur, wenn du ihm eine Richtung gibst. Bei „Gemütlich“ läuft er von selbst weiter, " +
        "und du kannst jederzeit Pause machen."
    override val origin = GameOrigin(
        work = "CompoSnake",
        author = "Arkadii Ivanov",
        url = "https://github.com/arkivanov/CompoSnake",
    )
    override val variants = listOf(
        RelaxVariant("schritt", "Schritt für Schritt"),
        RelaxVariant("gemuetlich", "Gemütlich"),
    )

    override fun recordLine(record: RelaxRecord): String? = if (record.best > 0) "Längster Dackel: ${record.best} Felder" else null

    @Composable
    override fun Play(session: RelaxSession, settings: GameSettings) =
        DachshundScreen(session, byHimself = session.variant?.id == "gemuetlich", settings)

    override fun endOf(left: RelaxSession) = left.saved?.let { Garden.decode(it, left.seed) }?.outcome()
}
