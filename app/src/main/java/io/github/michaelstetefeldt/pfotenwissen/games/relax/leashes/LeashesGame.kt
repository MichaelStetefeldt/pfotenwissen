package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import androidx.compose.runtime.Composable
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.GameOrigin
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxRecord
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxVariant

/** Drag the dogs apart until no two leashes cross. */
object LeashesGame : RelaxGame {
    override val id = "leinensalat"
    override val title = "Leinensalat"
    override val emoji = "🐩"
    override val tagline = "Entwirr die Leinen, bis sich keine mehr kreuzt."
    override val howTo = "Die Hunde haben ihre Leinen verknotet. Zieh sie auseinander, bis sich keine Leine mehr mit einer " +
        "anderen kreuzt. Oder tipp einen Hund an und dann auf seinen neuen Platz. Leinen, die sich noch kreuzen, sind " +
        "gestrichelt. Verlieren kannst du nicht."
    override val origin = GameOrigin(
        work = "Untangle",
        author = "Simon Tatham",
        url = "https://www.chiark.greenend.org.uk/~sgtatham/puzzles/",
    )
    override val variants = listOf(
        RelaxVariant("6", "6 Hunde"),
        RelaxVariant("10", "10 Hunde"),
        RelaxVariant("15", "15 Hunde"),
    )

    override fun recordLine(record: RelaxRecord): String? = if (record.solved > 0) "Entwirrt: ${record.solved}" else null

    @Composable
    override fun Play(session: RelaxSession, settings: GameSettings) = Unit
}
