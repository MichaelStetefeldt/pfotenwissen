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
    override val tagline = "Sammel Leckerlis und werd immer länger."
    override val howTo = "Lenk den Dackel mit Wischen oder mit den Pfeilen zu den Leckerlis. Mit jedem wird er ein Stück länger. " +
        "Läuft er am Rand hinaus, kommt er auf der anderen Seite wieder herein. Ist er sich selbst im Weg, bleibt er stehen. " +
        "Schluss ist erst, wenn er keinen Ausweg mehr hat. Bei „Schritt für Schritt“ läuft er nur, wenn du tippst."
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
    override fun Play(session: RelaxSession, settings: GameSettings) = Unit
}
