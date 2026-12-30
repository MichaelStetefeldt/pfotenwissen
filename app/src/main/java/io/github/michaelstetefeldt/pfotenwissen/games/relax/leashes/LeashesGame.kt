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
    override val tagline = "Entwirr die Leinen, bis sich keine mehr kreuzen."
    override val howTo = "Jede Leine verbindet zwei Hunde, und alles ist verheddert. Zieh die Hunde auseinander, bis sich keine " +
        "Leinen mehr kreuzen. Oder tipp einen Hund an und dann auf seinen neuen Platz. Gestrichelte Leinen kreuzen sich " +
        "noch. Wenn du nicht weiterweißt, hilft „Tipp“: Ein blasser Kopf zeigt, wo ein Hund besser sitzt. Züge kannst du zurücknehmen."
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
    override fun Play(session: RelaxSession, settings: GameSettings) = LeashesScreen(session, settings)

    override fun endOf(left: RelaxSession) = startPlay(left).takeUnless { it.open }?.let { outcome(it.state) }
}
