package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import org.junit.Test
import kotlin.test.assertEquals

/** What TalkBack and the notes say. */
class PatienceTextsTest {

    private val board = boardOf(
        "Kreuz 4, Karo 9 | Herz Dame, Pik Bube",
        "Kreuz 2 | Karo König",
        "Karo Dame",
        "",
        "Herz 4",
        waste = "Herz 9, Karo 2, Pik 8",
        stock = "Kreuz 9, Kreuz 10",
        away = mapOf(Suit.CLUBS to 1, Suit.SPADES to 7, Suit.HEARTS to 3, Suit.DIAMONDS to 13),
    )

    @Test
    fun `names of the piles`() {
        assertEquals("Stapel: 2 Karten", board.describe(Pile.Stock))
        assertEquals("Stapel: 1 Karte", boardOf(stock = "Herz 9").describe(Pile.Stock))
        assertEquals("Stapel: leer", boardOf(waste = "Herz 9").describe(Pile.Stock))

        assertEquals("Aufgedeckt: Pik 8", board.describe(Pile.Waste))
        assertEquals("Aufgedeckt: Pik 8; darunter Karo 2, Herz 9", board.copy(drawCount = 3).describe(Pile.Waste))
        assertEquals("Aufgedeckt: keine Karte", boardOf(stock = "Herz 9").describe(Pile.Waste))

        assertEquals("Ablage Kreuz: Ass", board.describe(clubs))
        assertEquals("Ablage Pik: bis 7", board.describe(spades))
        assertEquals("Ablage Karo: vollständig", board.describe(diamonds))
        assertEquals("Ablage Herz: leer", boardOf().describe(hearts))
        assertEquals("Ablage Herz: bis Dame", boardOf(away = mapOf(Suit.HEARTS to 12)).describe(hearts))

        assertEquals("Spalte 1: Herz Dame, Pik Bube; darunter 2 verdeckte Karten", board.describe(column(1)))
        assertEquals("Spalte 2: Karo König; darunter 1 verdeckte Karte", board.describe(column(2)))
        assertEquals("Spalte 3: Karo Dame", board.describe(column(3)))
        assertEquals("Spalte 4: leer", board.describe(column(4)))
    }

    /** What [move] is called, what is said once it is made, and the tip for it: on the table and for TalkBack. */
    private fun Board.check(move: Move, name: String, report: String, tip: String, spokenTip: String = tip) {
        assertEquals(name, nameOf(move))
        assertEquals(report, report(move))
        assertEquals("Tipp: $tip", tip(move))
        assertEquals("Tipp: $spokenTip", spokenTip(move))
    }

    @Test
    fun `moves from a column`() {
        board.check(
            Move(column(1), column(3)),
            name = "Pik Bube auf Karo Dame legen",
            report = "Pik Bube auf Karo Dame gelegt.",
            tip = "Pik Bube auf Karo Dame legen.",
            spokenTip = "Pik Bube aus Spalte 1 auf Karo Dame in Spalte 3 legen.",
        )
        board.check(
            Move(column(2), column(4)),
            name = "Karo König in eine leere Spalte legen",
            report = "Karo König in eine leere Spalte gelegt. Aufgedeckt: Kreuz 2.",
            tip = "Karo König in eine leere Spalte legen.",
            spokenTip = "Karo König aus Spalte 2 in die leere Spalte 4 legen.",
        )
        board.check(
            Move(column(5), hearts),
            name = "Herz 4 ablegen",
            report = "Herz 4 abgelegt.",
            tip = "Herz 4 ablegen.",
            spokenTip = "Herz 4 aus Spalte 5 ablegen.",
        )
    }

    @Test
    fun `moves with the stock and the waste`() {
        board.check(
            Move(Pile.Waste, spades),
            name = "Pik 8 ablegen",
            report = "Pik 8 abgelegt. Aufgedeckt: Karo 2.",
            tip = "Pik 8 ablegen.",
            spokenTip = "die aufgedeckte Karte Pik 8 ablegen.",
        )
        board.check(
            Move.DRAW,
            name = "1 Karte aufdecken",
            report = "Aufgedeckt: Kreuz 9.",
            tip = "Nimm eine Karte vom Stapel.",
        )
        board.copy(drawCount = 3).check(
            Move.DRAW,
            name = "2 Karten aufdecken",
            report = "Aufgedeckt: Kreuz 10.",
            tip = "Nimm Karten vom Stapel.",
        )
        boardOf(waste = "Herz 9, Karo 2").check(
            Move.DRAW,
            name = "Stapel umdrehen",
            report = "Der Stapel ist umgedreht.",
            tip = "Dreh den Stapel um und geh ihn noch einmal durch.",
        )
        // The last card of the waste leaves nothing to turn up.
        assertEquals("Herz Ass abgelegt.", boardOf(waste = "Herz Ass").report(Move(Pile.Waste, hearts)))
    }

    @Test
    fun `a card comes back from a foundation`() {
        boardOf("Kreuz 5", away = mapOf(Suit.HEARTS to 4)).check(
            Move(hearts, column(1)),
            name = "Herz 4 auf Kreuz 5 legen",
            report = "Herz 4 auf Kreuz 5 gelegt.",
            tip = "Herz 4 auf Kreuz 5 legen.",
            spokenTip = "Herz 4 von der Ablage auf Kreuz 5 in Spalte 1 legen.",
        )
    }

    @Test
    fun `why a tap changes nothing`() {
        fun Board.note(pile: Pile, vararg cards: String) = noteFor(Touched(pile, cards.map(::card)))
        assertEquals("Für Herz Dame ist gerade kein Platz.", board.note(column(1), "Herz Dame", "Pik Bube"))
        assertEquals("Verdeckte Karten drehen sich um, sobald sie frei liegen.", board.note(column(1)))
        assertEquals("In eine leere Spalte darf nur ein König.", board.note(column(4)))
        assertEquals("Hier kommt zuerst das Herz Ass hin.", boardOf().note(hearts))
        assertEquals("Hier kommt als Nächstes Pik 8 hin.", board.note(spades, "Pik 7"))
        assertEquals("Diese Ablage ist vollständig.", board.note(diamonds, "Karo König"))
        assertEquals("Für Pik 8 ist gerade kein Platz.", board.note(Pile.Waste, "Pik 8"))
        assertEquals("Von den aufgedeckten Karten ist nur die oberste frei.", board.note(Pile.Waste))
        assertEquals("Neue Karten bekommst du vom Stapel.", boardOf(stock = "Herz 9").note(Pile.Waste))
        assertEquals("Der Stapel ist aufgebraucht.", boardOf().note(Pile.Waste))
        assertEquals("Der Stapel ist aufgebraucht.", boardOf().note(Pile.Stock))
    }
}
