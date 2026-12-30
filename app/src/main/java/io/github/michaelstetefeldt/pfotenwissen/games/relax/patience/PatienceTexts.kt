package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

// What the game says: names of piles and moves for TalkBack, tips, and notes on why a tap changed nothing.

internal const val NO_TIP = "Kein sinnvoller Zug in Sicht. Mit „Zug zurück“ findest du einen anderen Weg."

internal const val HOW_TO_TAKE_BACK = "Zum Zurücknehmen tipp auf „Zug zurück“."

/** For TalkBack, when the button turns up. */
internal const val REST_POSSIBLE = "Jetzt geht auch „Rest ablegen“."

/** [pile] and what lies there, e.g. "Spalte 3: Herz Dame, Pik Bube; darunter 2 verdeckte Karten". */
internal fun Board.describe(pile: Pile): String = when (pile) {
    Pile.Stock -> "Stapel: " + when (stockSize) {
        0 -> "leer"
        1 -> "1 Karte"
        else -> "$stockSize Karten"
    }
    Pile.Waste -> {
        // The topmost first: only that one can be played.
        val shown = waste.takeLast(drawCount).asReversed().map { it.label }
        "Aufgedeckt: " + when (shown.size) {
            0 -> "keine Karte"
            1 -> shown.first()
            else -> "${shown.first()}; darunter ${shown.drop(1).joinToString()}"
        }
    }
    is Pile.Foundation -> "Ablage ${pile.suit.label}: " + when (val height = height(pile.suit)) {
        0 -> "leer"
        Card.ACE -> "Ass"
        Card.KING -> "vollständig"
        else -> "bis ${Card(pile.suit, height).rankLabel}"
    }
    is Pile.Column -> {
        val column = columns[pile.index]
        val hidden = when (column.hidden.size) {
            0 -> ""
            1 -> "; darunter 1 verdeckte Karte"
            else -> "; darunter ${column.hidden.size} verdeckte Karten"
        }
        "Spalte ${pile.index + 1}: " + if (column.isEmpty) "leer" else column.open.joinToString { it.label } + hidden
    }
}

/** [move] as the name of an action, e.g. "Pik Bube auf Karo Dame legen" or "Herz 5 ablegen". It has to be possible. */
internal fun Board.nameOf(move: Move): String = when {
    move != Move.DRAW -> moved(move) + if (move.to is Pile.Foundation) " ablegen" else " legen"
    stockSize == 0 -> "Stapel umdrehen"
    minOf(stockSize, drawCount) == 1 -> "1 Karte aufdecken"
    else -> "${minOf(stockSize, drawCount)} Karten aufdecken"
}

/** What [move] changes, for TalkBack: which card moved and which one came up. */
internal fun Board.report(move: Move): String {
    val after = play(move) ?: return ""
    val did = when {
        move != Move.DRAW -> moved(move) + if (move.to is Pile.Foundation) " abgelegt." else " gelegt."
        after.turned == 0 -> "Der Stapel ist umgedreht."
        else -> null
    }
    val cameUp = when (move.from) {
        Pile.Stock, Pile.Waste -> after.loose(Pile.Waste).lastOrNull()
        is Pile.Foundation -> null
        is Pile.Column -> if (after.hiddenCards < hiddenCards) after.loose(move.from).last() else null
    }
    return listOfNotNull(did, cameUp?.let { "Aufgedeckt: ${it.label}." }).joinToString(" ")
}

private fun Board.moved(move: Move): String = cardsOf(move).first().label + when (move.to) {
    !is Pile.Column -> ""
    else -> columns[move.to.index].open.lastOrNull()?.let { " auf ${it.label}" } ?: " in eine leere Spalte"
}

/** The tip to make [move]; frames on the table show where. */
internal fun Board.tip(move: Move): String = "Tipp: " + when {
    move != Move.DRAW -> nameOf(move) + "."
    stockSize == 0 -> "Dreh den Stapel um und geh ihn noch einmal durch."
    drawCount == 1 -> "Nimm eine Karte vom Stapel."
    else -> "Nimm Karten vom Stapel."
}

/** The same for TalkBack, which has no use for frames: it says where the cards lie. */
internal fun Board.spokenTip(move: Move): String {
    if (move == Move.DRAW) return tip(move)
    val label = cardsOf(move).first().label
    val from = when (move.from) {
        Pile.Stock, Pile.Waste -> "die aufgedeckte Karte $label"
        is Pile.Foundation -> "$label von der Ablage"
        is Pile.Column -> "$label aus Spalte ${move.from.index + 1}"
    }
    val to = when (move.to) {
        !is Pile.Column -> "ablegen"
        else -> {
            val card = columns[move.to.index].open.lastOrNull()
            if (card == null) "in die leere Spalte ${move.to.index + 1} legen" else "auf ${card.label} in Spalte ${move.to.index + 1} legen"
        }
    }
    return "Tipp: $from $to."
}

/** Why a tap there changed nothing. */
internal fun Board.noteFor(touched: Touched): String {
    val pile = touched.pile
    val card = touched.cards.firstOrNull()
    return when {
        pile is Pile.Foundation -> when (val height = height(pile.suit)) {
            0 -> "Hier kommt zuerst das ${Card(pile.suit, Card.ACE).label} hin."
            Card.KING -> "Diese Ablage ist vollständig."
            else -> "Hier kommt als Nächstes ${Card(pile.suit, height + 1).label} hin."
        }
        card != null -> "Für ${card.label} ist gerade kein Platz."
        pile is Pile.Column && columns[pile.index].isEmpty -> "In eine leere Spalte darf nur ein König."
        pile is Pile.Column -> "Verdeckte Karten drehen sich um, sobald sie frei liegen."
        !canDraw -> "Der Stapel ist aufgebraucht."
        pile == Pile.Waste && turned > 0 -> "Von den aufgedeckten Karten ist nur die oberste frei."
        else -> "Neue Karten bekommst du vom Stapel."
    }
}
