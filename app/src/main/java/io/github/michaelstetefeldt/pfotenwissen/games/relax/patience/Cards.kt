// Based on Klondike Solitaire for Android (https://github.com/qdiaps/solitaire-android, commit eac024f): Card.kt, Suit.kt,
// Rank.kt, CardLocation.kt, Move.kt, Deck.kt.
// Copyright (c) 2026 qdiaps. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: a card is only suit and rank (whether it is open depends on where it lies), a move only names two piles; German
// names, and codes for stored games.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

/** The order is part of every deal (see [Card.deck]) and of stored games: never change it. */
internal enum class Suit(val label: String, val red: Boolean) {
    CLUBS("Kreuz", red = false),
    SPADES("Pik", red = false),
    HEARTS("Herz", red = true),
    DIAMONDS("Karo", red = true),
}

/** [rank] counts from the ace (1) to the king (13). */
internal data class Card(val suit: Suit, val rank: Int) {
    /** As printed on the card. */
    val sign: String
        get() = when (rank) {
            ACE -> "A"
            JACK -> "B"
            QUEEN -> "D"
            KING -> "K"
            else -> "$rank"
        }

    val rankLabel: String
        get() = when (rank) {
            ACE -> "Ass"
            JACK -> "Bube"
            QUEEN -> "Dame"
            KING -> "König"
            else -> "$rank"
        }

    /** As one says it, e.g. "Herz Dame". */
    val label: String get() = "${suit.label} $rankLabel"

    companion object {
        const val ACE = 1
        const val JACK = 11
        const val QUEEN = 12
        const val KING = 13

        /** All cards before shuffling. */
        val deck: List<Card> = Suit.entries.flatMap { suit -> (ACE..KING).map { Card(suit, it) } }
    }
}

/** A place on the table where cards lie. [code] stands for it in stored games: never change it. */
internal sealed interface Pile {
    val code: Char

    /** Face down: where new cards come from. */
    data object Stock : Pile {
        override val code get() = 's'
    }

    /** Face up: the cards turned over from the stock. */
    data object Waste : Pile {
        override val code get() = 'w'
    }

    /** Where the cards of a [suit] go, from the ace to the king. */
    data class Foundation(val suit: Suit) : Pile {
        override val code get() = 'a' + suit.ordinal
    }

    /** [index] counts from 0. */
    data class Column(val index: Int) : Pile {
        override val code get() = '1' + index
    }

    companion object {
        val foundations: List<Foundation> = Suit.entries.map { Foundation(it) }
        val columns: List<Column> = List(Board.COLUMNS) { Column(it) }

        /** In the order in which one looks at the table. */
        val all: List<Pile> = listOf(Stock, Waste) + foundations + columns

        fun of(code: Char): Pile? = all.firstOrNull { it.code == code }
    }
}

/**
 * One move. Which cards go along needs no saying: the place they go to takes only one card of the pile they come from,
 * and what lies on that card comes with it.
 */
internal data class Move(val from: Pile, val to: Pile) {
    /** How stored games write it down, e.g. "s" or "3c" (third column to hearts): never change it. */
    val code: String get() = if (this == DRAW) "${from.code}" else "${from.code}${to.code}"

    companion object {
        /** A tap on the stock: turns over the next cards, or the whole waste once the stock is empty. */
        val DRAW = Move(Pile.Stock, Pile.Waste)

        /** Reads moves written down one after the other. Null if anything else is in between. */
        fun read(codes: String): List<Move>? {
            val moves = mutableListOf<Move>()
            var next = 0
            while (next < codes.length) {
                val from = Pile.of(codes[next++]) ?: return null
                val to = if (from == Pile.Stock) Pile.Waste else codes.getOrNull(next++)?.let(Pile::of) ?: return null
                moves += Move(from, to)
            }
            return moves
        }
    }
}
