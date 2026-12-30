package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import io.github.michaelstetefeldt.pfotenwissen.games.relax.patience.Tone.FUR
import io.github.michaelstetefeldt.pfotenwissen.games.relax.patience.Tone.GOLD
import io.github.michaelstetefeldt.pfotenwissen.games.relax.patience.Tone.INK
import io.github.michaelstetefeldt.pfotenwissen.games.relax.patience.Tone.LIGHT

/** What the shapes of a picture are painted with. The colours depend on the suit and the theme. */
internal enum class Tone { INK, FUR, LIGHT, GOLD }

/** One shape of a picture: filled with [tone], if there is one, and outlined with ink, if [line] is more than 0. */
internal class Shape(data: String, val tone: Tone?, val line: Float = 0f) {
    val path: Path = path(data)
}

/** The pictures on the cards, each in a square of [SIZE] by [SIZE]. They are read once, when the first card is drawn. */
internal object CardArt {
    const val SIZE = 100f

    private val suits: List<Path> = listOf(
        // Clubs: three circles and a stem.
        path(
            "M29 26 A21 21 0 1 1 71 26 A21 21 0 1 1 29 26 Z " +
                "M5 58 A21 21 0 1 1 47 58 A21 21 0 1 1 5 58 Z " +
                "M53 58 A21 21 0 1 1 95 58 A21 21 0 1 1 53 58 Z " +
                "M38 40 L62 40 L60 68 L54 68 C55 80 58 90 67 96 L33 96 C42 90 45 80 46 68 L40 68 Z",
        ),
        path(
            "M50 6 C56 22 94 40 94 64 C94 78 83 84 74 84 C65 84 58 80 54 72 C55 82 58 90 67 96 L33 96 C42 90 45 82 46 72 " +
                "C42 80 35 84 26 84 C17 84 6 78 6 64 C6 40 44 22 50 6 Z",
        ),
        path("M50 92 C20 68 6 52 6 33 C6 18 17 9 29 9 C38 9 46 14 50 23 C54 14 62 9 71 9 C83 9 94 18 94 33 C94 52 80 68 50 92 Z"),
        path("M50 4 C58 20 72 38 86 50 C72 62 58 80 50 96 C42 80 28 62 14 50 C28 38 42 20 50 4 Z"),
    )

    fun suit(suit: Suit): Path = suits[suit.ordinal]

    /** A pad and four toes, for the back of the cards. */
    val paw: Path = path(
        "M50 52 C66 52 80 67 80 80 C80 90 72 94 64 92 C58 90 54 89 50 89 C46 89 42 90 36 92 C28 94 20 90 20 80 C20 67 34 52 50 52 Z " +
            "M12.8 49.8 A9 12.5 -25 1 1 29.2 42.2 A9 12.5 -25 1 1 12.8 49.8 Z " +
            "M29.6 28.3 A9.5 13.5 -8 1 1 48.4 25.7 A9.5 13.5 -8 1 1 29.6 28.3 Z " +
            "M51.6 25.7 A9.5 13.5 8 1 1 70.4 28.3 A9.5 13.5 8 1 1 51.6 25.7 Z " +
            "M70.8 42.2 A9 12.5 25 1 1 87.2 49.8 A9 12.5 25 1 1 70.8 42.2 Z",
    )

    /** An arrow that turns round, for the empty stock: a line and its tip. */
    val turnLine: Path = path("M76 28 A34 34 0 1 0 84 54")
    val turnTip: Path = path("M88 12 L84 40 L58 30 Z")

    /** The court cards are dogs: the jack a puppy with cap and feather, the queen a spaniel, the king a bearded schnauzer. */
    private val jack = listOf(
        Shape("M28 44 C16 40 8 46 8 60 C14 68 24 64 32 56 Z M72 44 C84 40 92 46 92 60 C86 68 76 64 68 56 Z", INK),
        Shape("M24 60 C24 44 34 38 50 38 C66 38 76 44 76 60 C76 80 66 94 50 94 C34 94 24 80 24 60 Z", FUR, 3.5f),
        Shape("M56 44 C70 42 76 54 72 66 C64 68 54 62 54 54 C54 50 54 46 56 44 Z", INK),
        Shape("M35 80 A15 12 0 1 1 65 80 A15 12 0 1 1 35 80 Z", LIGHT),
        Shape("M42.5 73 A7.5 5.5 0 1 1 57.5 73 A7.5 5.5 0 1 1 42.5 73 Z M34.8 60 A4.2 4.2 0 1 1 43.2 60 A4.2 4.2 0 1 1 34.8 60 Z", INK),
        Shape("M57.8 58 A4.2 4.2 0 1 1 66.2 58 A4.2 4.2 0 1 1 57.8 58 Z", LIGHT),
        Shape("M50 78 L50 82 M42 83 C46 87 54 87 58 83", null, 3f),
        Shape("M22 40 C22 24 40 16 58 18 C74 20 82 28 80 40 C62 32 42 32 22 40 Z", GOLD, 3.5f),
        Shape("M66 22 C70 10 82 4 94 4 C94 16 86 26 74 28 Z", LIGHT, 3f),
    )

    private val queen = listOf(
        Shape("M27 58 C27 42 36 34 50 34 C64 34 73 42 73 58 C73 76 66 90 50 90 C34 90 27 76 27 58 Z", FUR, 3.5f),
        Shape(
            "M36 34 C16 30 8 48 8 66 C8 82 14 94 24 92 C34 88 32 74 30 62 C30 50 34 44 40 38 Z " +
                "M64 34 C84 30 92 48 92 66 C92 82 86 94 76 92 C66 88 68 74 70 62 C70 50 66 44 60 38 Z",
            INK,
        ),
        Shape("M36 76 A14 11 0 1 1 64 76 A14 11 0 1 1 36 76 Z", LIGHT),
        Shape(
            "M43 69 A7 5 0 1 1 57 69 A7 5 0 1 1 43 69 Z " +
                "M37 57 A4 4 0 1 1 45 57 A4 4 0 1 1 37 57 Z M55 57 A4 4 0 1 1 63 57 A4 4 0 1 1 55 57 Z",
            INK,
        ),
        Shape("M50 74 L50 78 M43 80 C46 84 54 84 57 80", null, 3f),
        Shape(
            "M30 32 C34 18 40 24 42 16 C44 20 47 14 50 6 C53 14 56 20 58 16 C60 24 66 18 70 32 C58 26 42 26 30 32 Z",
            GOLD,
            3.5f,
        ),
    )

    private val king = listOf(
        Shape("M27 42 C13 38 6 52 11 72 C20 76 29 66 31 52 Z M73 42 C87 38 94 52 89 72 C80 76 71 66 69 52 Z", INK),
        Shape("M24 56 C24 40 34 34 50 34 C66 34 76 40 76 56 C76 72 68 84 50 84 C32 84 24 72 24 56 Z", FUR, 3.5f),
        Shape("M50 60 C62 58 74 64 72 77 C70 88 60 94.5 50 94.5 C40 94.5 30 88 28 77 C26 64 38 58 50 60 Z", LIGHT, 3.5f),
        Shape(
            "M42 64 A8 6 0 1 1 58 64 A8 6 0 1 1 42 64 Z " +
                "M35 53 A4 4 0 1 1 43 53 A4 4 0 1 1 35 53 Z M57 53 A4 4 0 1 1 65 53 A4 4 0 1 1 57 53 Z",
            INK,
        ),
        Shape("M30 46 L44 44 M70 46 L56 44 M50 70 L50 77 M42 82 C45 85 55 85 58 82", null, 3.5f),
        Shape("M29 36 L24 10 L38 21 L50 5 L62 21 L76 10 L71 36 Z", GOLD, 3.5f),
    )

    /** The picture of a court card; null for all others, which show their suit. */
    fun court(rank: Int): List<Shape>? = when (rank) {
        Card.JACK -> jack
        Card.QUEEN -> queen
        Card.KING -> king
        else -> null
    }
}

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()
