package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import androidx.compose.runtime.Composable
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.GameOrigin
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxRecord
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxVariant

/** Search the meadow without stepping into a dog pile - the numbers tell how many lie around. */
object PilesGame : RelaxGame {
    override val id = "haeufchen"
    override val title = "Vorsicht, Häufchen!"
    override val emoji = "💩"
    override val tagline = "Such die Wiese ab, ohne hineinzutreten."
    override val howTo = "Auf der Wiese sind Häufchen versteckt. Tipp ein Feld an, um nachzusehen: Eine Zahl sagt, wie viele " +
        "rundherum liegen, auch schräg. Bleibt das Feld leer, liegt ringsum keins, und die Nachbarfelder öffnen sich gleich mit." +
        "\n\n" +
        "Wo du ein Häufchen vermutest, leg einen Beutel hin: Halt das Feld gedrückt oder schalt auf „Beutel“ um. Liegen genau so " +
        "viele Beutel um eine Zahl, tipp sie an: Der Rest rundherum öffnet sich." +
        "\n\n" +
        "Geschafft hast du es, wenn alle sauberen Felder offen sind. Trittst du doch einmal hinein, geht es einfach weiter: Das " +
        "Häufchen zählt dann wie ein Beutel."
    override val origin = GameOrigin(
        work = "Minesweeper Multiplatform",
        author = "Alex Barceló",
        url = "https://github.com/Xacalet/Minesweeper",
    )
    override val variants = listOf(
        RelaxVariant("vorgarten", "Vorgarten (klein)"),
        RelaxVariant("hundewiese", "Hundewiese (mittel)"),
        RelaxVariant("stadtpark", "Stadtpark (groß)"),
    )

    override fun recordLine(record: RelaxRecord): String? = if (record.solved > 0) "Abgesucht: ${record.solved}" else null

    @Composable
    override fun Play(session: RelaxSession, settings: GameSettings) = PilesScreen(session, settings)

    override fun endOf(left: RelaxSession) = PilesState(left).takeIf { it.meadow.done }?.outcome()
}
