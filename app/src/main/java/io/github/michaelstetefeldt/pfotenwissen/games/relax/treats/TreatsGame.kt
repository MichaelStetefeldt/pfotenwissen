package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.runtime.Composable
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.GameOrigin
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxRecord
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession

/** Slide equal numbers together until 2048 lies there. */
object TreatsGame : RelaxGame {
    override val id = "leckerli2048"
    override val title = "Leckerli 2048"
    override val emoji = "🍖"
    override val tagline = "Schieb gleiche Zahlen zusammen, bis die 2048 daliegt."
    override val howTo = "Wisch in eine Richtung oder tipp auf die Pfeile: Alle Leckerlis rutschen dorthin, und zwei gleiche " +
        "verschmelzen zu einem, das doppelt so viel zählt. Nach jedem Zug kommt ein neues dazu. Bei 2048 hast du es geschafft und " +
        "darfst weiterspielen. Die letzten ${TreatsState.UNDO_STEPS} Züge kannst du zurücknehmen, auch wenn nichts mehr rutscht."
    override val origin = GameOrigin(
        work = "compose-multiplatform-2048",
        author = "Alex Lockwood",
        url = "https://github.com/alexjlockwood/compose-multiplatform-2048",
    )

    override fun recordLine(record: RelaxRecord): String? = if (record.best > 0) "Bestwert: ${record.best} Punkte" else null

    @Composable
    override fun Play(session: RelaxSession, settings: GameSettings) = TreatsScreen(session, settings)

    override fun endOf(left: RelaxSession) = left.saved?.let { TreatsState.decode(it, left.seed) }?.outcome()
}
