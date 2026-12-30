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
    override val howTo = "Leg die Karten nach Farben auf die vier Ablagen, vom Ass bis zum König. In den sieben Spalten liegen sie " +
        "absteigend, Rot und Schwarz im Wechsel; in eine leere Spalte darf nur ein König. Tipp eine Karte an, dann geht sie " +
        "an einen passenden Platz, oder zieh sie selbst. Der Stapel gibt neue Karten, so oft du magst. Jeden Zug kannst du " +
        "zurücknehmen."
    override val origin = GameOrigin(
        work = "Klondike Solitaire for Android",
        author = "qdiaps",
        url = "https://github.com/qdiaps/solitaire-android",
    )
    override val variants = listOf(
        RelaxVariant("1", "Leichter: 1 Karte aufdecken"),
        RelaxVariant("3", "Schwerer: 3 Karten aufdecken"),
    )

    override fun recordLine(record: RelaxRecord): String? = if (record.solved > 0) "Aufgegangen: ${record.solved}" else null

    @Composable
    override fun Play(session: RelaxSession, settings: GameSettings) = Unit
}
