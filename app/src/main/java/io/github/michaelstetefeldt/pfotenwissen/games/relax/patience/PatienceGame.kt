package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.runtime.Composable
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.GameOrigin
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxRecord
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxVariant

/** The classic card patience with seven columns (Klondike). Only deals that can be solved are dealt. */
object PatienceGame : RelaxGame {
    override val id = "patience"
    override val title = "Patience"
    override val emoji = "🃏"
    override val tagline = "Der Kartenklassiker. Jedes Blatt kann aufgehen."
    override val howTo = "Leg Kreuz, Pik, Herz und Karo auf ihre vier Ablagen, jeweils vom Ass bis zum König. In den sieben " +
        "Spalten liegen die Karten absteigend, Rot und Schwarz im Wechsel; in eine leere Spalte darf nur ein König." +
        "\n\n" +
        "Tipp eine Karte an, dann geht sie mit allen Karten darauf an einen passenden Platz, oder zieh sie selbst. Der Stapel " +
        "gibt neue Karten, so oft du magst; davon ist immer nur die oberste frei." +
        "\n\n" +
        "Wenn du nicht weiterweißt, hilft „Tipp“, und jeden Zug kannst du zurücknehmen."
    override val origin = GameOrigin(
        work = "Klondike Solitaire for Android",
        author = "qdiaps",
        url = "https://github.com/qdiaps/solitaire-android",
    )
    override val variants = listOf(
        RelaxVariant("1", "1 Karte aufdecken (leichter)"),
        RelaxVariant("3", "3 Karten aufdecken (schwerer)"),
    )

    override fun recordLine(record: RelaxRecord): String? = if (record.solved > 0) "Aufgegangen: ${record.solved}" else null

    @Composable
    override fun Play(session: RelaxSession, settings: GameSettings) = PatienceScreen(session, settings)

    override fun endOf(left: RelaxSession) = PatienceState(left).takeIf { it.board.isWon }?.outcome()
}
