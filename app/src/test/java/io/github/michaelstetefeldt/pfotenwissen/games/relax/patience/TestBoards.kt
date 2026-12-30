package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

/** Reads cards as the game names them, e.g. "Herz Dame, Pik Bube". */
internal fun cards(text: String): List<Card> =
    if (text.isBlank()) emptyList() else text.split(',').map { label -> Card.deck.single { it.label == label.trim() } }

internal fun card(text: String): Card = cards(text).single()

/**
 * A board with only the cards named here. A column lists its cards from the lowest to the topmost one, the hidden ones
 * before a bar: "Kreuz 4, Karo 9 | Herz Dame, Pik Bube". The last card of [waste] lies on top, the first of [stock] comes next.
 */
internal fun boardOf(
    vararg columns: String,
    waste: String = "",
    stock: String = "",
    away: Map<Suit, Int> = emptyMap(),
    drawCount: Int = 1,
): Board = Board(
    drawCount = drawCount,
    talon = cards(waste) + cards(stock),
    turned = cards(waste).size,
    foundations = Suit.entries.map { away[it] ?: 0 },
    columns = List(Board.COLUMNS) { index ->
        val text = columns.getOrElse(index) { "" }
        Column(hidden = if ('|' in text) cards(text.substringBefore('|')) else emptyList(), open = cards(text.substringAfter('|')))
    },
)

internal fun column(number: Int) = Pile.Column(number - 1)

internal val clubs = Pile.Foundation(Suit.CLUBS)
internal val spades = Pile.Foundation(Suit.SPADES)
internal val hearts = Pile.Foundation(Suit.HEARTS)
internal val diamonds = Pile.Foundation(Suit.DIAMONDS)

/** Everything the rules allow, whether it makes sense or not. */
internal fun Board.allMoves(): List<Move> = Pile.all.flatMap { from -> Pile.all.map { Move(from, it) } }.filter(::allows)

/** Every card that is somewhere on the table. */
internal fun Board.allCards(): List<Card> =
    talon + columns.flatMap { it.hidden + it.open } + Suit.entries.flatMap { suit -> (Card.ACE..height(suit)).map { Card(suit, it) } }
