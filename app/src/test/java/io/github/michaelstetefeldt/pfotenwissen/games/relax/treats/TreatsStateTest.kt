package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.DOWN
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.LEFT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.RIGHT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.UP
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The rules of "Leckerli 2048" and the text a game is stored as. */
class TreatsStateTest {

    /** What a move leaves without the new number. */
    private fun TreatsMove.withoutNew(): List<Int> = after.numbers.mapIndexed { i, number -> if (i == dealt) 0 else number }

    private fun List<Int>.transposed(): List<Int> = indices.map { this[it % 4 * 4 + it / 4] }

    // ----- One move -----

    @Test
    fun aGameStartsWithTwoSmallNumbers() {
        for (seed in 0L..500L) {
            val start = TreatsState.start(seed)
            assertEquals(2, start.numbers.count { it > 0 }, "seed $seed")
            assertTrue(start.numbers.all { it in listOf(0, 2, 4) })
            assertEquals(0, start.points)
            assertEquals(0, start.moves)
            assertFalse(start.stuck)
            assertFalse(start.canUndo)
            assertNull(start.undo())
            assertEquals(start, TreatsState.start(seed))
        }
        assertTrue((0L..50L).map { TreatsState.start(it).numbers }.toSet().size > 40)
    }

    /** The row before and after a move to the left, and the points it brings. */
    private val rows = listOf(
        Triple(listOf(0, 0, 0, 2), listOf(2, 0, 0, 0), 0),
        Triple(listOf(0, 2, 0, 4), listOf(2, 4, 0, 0), 0),
        Triple(listOf(2, 2, 0, 0), listOf(4, 0, 0, 0), 4),
        Triple(listOf(2, 0, 0, 2), listOf(4, 0, 0, 0), 4),
        Triple(listOf(2, 2, 2, 0), listOf(4, 2, 0, 0), 4),
        Triple(listOf(2, 2, 2, 2), listOf(4, 4, 0, 0), 8),
        Triple(listOf(4, 2, 2, 0), listOf(4, 4, 0, 0), 4),
        Triple(listOf(2, 2, 4, 0), listOf(4, 4, 0, 0), 4),
        Triple(listOf(2, 2, 4, 8), listOf(4, 4, 8, 0), 4),
        Triple(listOf(8, 0, 8, 8), listOf(16, 8, 0, 0), 16),
        Triple(listOf(0, 8, 4, 4), listOf(8, 8, 0, 0), 8),
        Triple(listOf(4, 2, 0, 2), listOf(4, 4, 0, 0), 4),
        Triple(listOf(1024, 1024, 0, 2048), listOf(2048, 2048, 0, 0), 2048),
        Triple(listOf(65536, 0, 65536, 0), listOf(131072, 0, 0, 0), 131072),
    )

    @Test
    fun equalNumbersMergeOnceAndThoseInFrontFirst() {
        for ((before, after, gained) in rows) {
            // The row lies second, below a row that cannot move sideways.
            val left = listOf(2, 4, 2, 4) + before + List(8) { 0 }
            val leftAfter = listOf(2, 4, 2, 4) + after + List(8) { 0 }
            val right = left.chunked(4).flatMap { it.reversed() }
            val rightAfter = leftAfter.chunked(4).flatMap { it.reversed() }
            val cases = listOf(
                Triple(LEFT, left, leftAfter),
                Triple(RIGHT, right, rightAfter),
                Triple(UP, left.transposed(), leftAfter.transposed()),
                Triple(DOWN, right.transposed(), rightAfter.transposed()),
            )
            for ((direction, start, expected) in cases) {
                val state = treats(start)
                val move = assertNotNull(state.move(direction), "$direction $before")
                assertEquals(expected, move.withoutNew(), "$direction $before")
                assertEquals(gained, move.gained, "$direction $before")
                assertEquals(state.points + gained, move.after.points)
                assertEquals(state.moves + 1, move.after.moves)
            }
        }
    }

    @Test
    fun aMoveTellsHowEveryNumberTravels() {
        val move = assertNotNull(treats(listOf(2, 0, 2, 4) + List(8) { 0 } + listOf(0, 0, 0, 8)).move(LEFT))
        assertEquals(setOf(Slide(2, 0, 0), Slide(2, 2, 0), Slide(4, 3, 1), Slide(8, 15, 12)), move.slides.toSet())
        assertEquals(setOf(0), move.merged)
        assertTrue(move.dealt !in listOf(0, 1, 12))
        assertTrue(move.after.numbers[move.dealt] in listOf(2, 4))
    }

    @Test
    fun whereNothingSlidesThereIsNoMove() {
        val state = treats(listOf(2, 4, 8, 16) + List(12) { 0 })
        assertNull(state.move(UP))
        assertNull(state.move(LEFT))
        assertNull(state.move(RIGHT))
        assertNotNull(state.move(DOWN))
        assertFalse(state.stuck)
    }

    @Test
    fun theGameIsStuckWhenNoDirectionMovesAnything() {
        val full = listOf(2, 4, 2, 4, 4, 2, 4, 2, 2, 4, 2, 4, 4, 2, 4, 2)
        assertTrue(treats(full).stuck)
        assertTrue(Direction.entries.all { treats(full).move(it) == null })
        // Two equal neighbours are enough to go on, also on a full board.
        assertFalse(treats(full.dropLast(1) + 4).stuck)
        assertFalse(treats(full.dropLast(1) + 0).stuck)
        // Each number once from 4 to 131072: more does not fit on the board.
        val most = (2..17).map { 1 shl it }
        val snake = most.chunked(4).flatMapIndexed { i, row -> if (i % 2 == 0) row else row.reversed() }
        assertTrue(treats(snake, fours = 1).stuck)
        assertEquals(TreatsState.HIGHEST, treats(snake, fours = 1).highest)
    }

    // ----- New numbers -----

    @Test
    fun everyTenthNewNumberIsAFourAndEveryEmptyFieldGetsItsShare() {
        val state = listOf(2, 0, 0, 0) + List(12) { 0 }
        val fields = IntArray(16)
        var fours = 0
        val games = 6_000
        for (seed in 1L..games) {
            val move = assertNotNull(treats(state.dropLast(1) + 8, seed = seed).move(RIGHT))
            fields[move.dealt]++
            if (move.after.numbers[move.dealt] == 4) fours++
        }
        assertTrue(fours in games / 10 * 85 / 100..games / 10 * 115 / 100, "$fours fours")
        assertEquals(0, fields[3] + fields[15], "never on a taken field")
        val share = games / 14
        assertTrue(fields.filterIndexed { i, _ -> i != 3 && i != 15 }.all { it in share * 75 / 100..share * 125 / 100 }, fields.toList().toString())
    }

    @Test
    fun aMoveTakenBackAndMadeAgainDealsTheSame() {
        var state = TreatsState.start(5)
        repeat(60) { round ->
            for (direction in Direction.entries) {
                val move = state.move(direction) ?: continue
                val back = assertNotNull(move.after.undo())
                assertEquals(state.numbers to state.points, back.numbers to back.points, "round $round")
                val again = assertNotNull(back.move(direction))
                assertEquals(move.after.numbers, again.after.numbers, "round $round")
                assertEquals(move.copy(after = again.after), again, "round $round")
                assertEquals(move, assertNotNull(TreatsState.decode(state.encode(), 5)).move(direction), "another day")
                assertEquals(move.after.numbers, move.after.lastMove()?.after?.numbers)
            }
            state = listOf(DOWN, LEFT, RIGHT, UP).firstNotNullOf { state.move(it) }.after
        }
    }

    @Test
    fun twentyMovesCanBeTakenBack() {
        val states = mutableListOf(TreatsState.start(11))
        while (states.size <= 40) states += listOf(DOWN, LEFT, RIGHT, UP).firstNotNullOf { states.last().move(it) }.after
        var state = states.last()
        for (back in 1..TreatsState.UNDO_STEPS) {
            assertTrue(state.canUndo)
            state = assertNotNull(state.undo())
            assertEquals(states[40 - back].numbers, state.numbers)
            assertEquals(states[40 - back].points, state.points)
            assertEquals(40 - back, state.moves)
            assertEquals(state, TreatsState.decode(state.encode(), 11))
        }
        assertFalse(state.canUndo)
        assertNull(state.undo())
        // The next moves can be taken back again.
        assertTrue(listOf(DOWN, LEFT, RIGHT, UP).firstNotNullOf { state.move(it) }.after.canUndo)
    }

    // ----- Whole games -----

    /** The rule once more, written differently: numbers of a line without gaps, equal ones in front merge. */
    private fun expectedRow(row: List<Int>): List<Int> {
        val rest = row.filterTo(ArrayDeque()) { it > 0 }
        val result = mutableListOf<Int>()
        while (rest.isNotEmpty()) {
            val number = rest.removeFirst()
            result += if (rest.firstOrNull() == number) number + rest.removeFirst() else number
        }
        return result + List(4 - result.size) { 0 }
    }

    private fun expected(numbers: List<Int>, direction: Direction): List<Int> = when (direction) {
        LEFT -> numbers.chunked(4).flatMap(::expectedRow)
        RIGHT -> numbers.chunked(4).flatMap { expectedRow(it.reversed()).reversed() }
        UP -> expected(numbers.transposed(), LEFT).transposed()
        DOWN -> expected(numbers.transposed(), RIGHT).transposed()
    }

    @Test
    fun wholeGamesFollowTheRulesAndCanBeStoredAfterEveryMove() {
        val highest = mutableMapOf<Int, Int>()
        val dealt = mutableMapOf<Int, Int>()
        for (seed in 1L..120L) {
            val random = StableRandom(seed)
            var state = TreatsState.start(seed)
            var points = 0
            var moves = 0
            while (!state.stuck) {
                // Half of the games are played at random, the others keep the high numbers in a corner and get further.
                val order = if (seed % 2 == 0L) listOf(DOWN, LEFT, RIGHT, UP) else random.shuffled(Direction.entries)
                val direction = order.first { state.move(it) != null }
                val move = assertNotNull(state.move(direction))
                val slid = expected(state.numbers, direction)
                assertEquals(slid, move.withoutNew(), "seed $seed, move $moves")
                assertEquals(0, slid[move.dealt])
                assertEquals(state.numbers.sum() + move.after.numbers[move.dealt], move.after.numbers.sum())
                dealt.merge(move.after.numbers[move.dealt], 1, Int::plus)
                points += slid.filter { it > 0 }.sum() - state.numbers.sum() + move.merged.sumOf { slid[it] }
                state = move.after
                moves++
                assertEquals(points, state.points)
                assertEquals(moves, state.moves)
                assertEquals(state, TreatsState.decode(state.encode(), seed), "seed $seed, move $moves")
            }
            assertTrue(Direction.entries.all { expected(state.numbers, it) == state.numbers })
            highest.merge(state.highest, 1, Int::plus)
        }
        assertTrue(highest.keys.max() >= 512, "the games go far enough to mean something: $highest")
        val moves = dealt.values.sum()
        assertEquals(setOf(2, 4), dealt.keys)
        assertTrue(dealt.getValue(4) in moves * 9 / 100..moves * 11 / 100, "every tenth is a 4: $dealt")
    }

    // ----- Reading a stored game -----

    @Test
    fun theFormatStaysAsItIs() {
        // A change here means that stored games are lost: then it needs a new format number.
        val state = listOf(DOWN, LEFT, DOWN).fold(TreatsState.start(3)) { state, direction -> state.move(direction)?.after ?: state }
        val text = state.encode()
        assertEquals("1", text.substringBefore('|'))
        assertEquals(FORMAT_SAMPLE, text)
        assertTrue(text.length < 600)
    }

    @Test
    fun whatIsNoStoredGameIsRefused() {
        val good = "1|0|0:1000000000000001"
        assertNotNull(TreatsState.decode(good, 1))
        val bad = listOf(
            "", " ", "1", "1|", "1||", "|||", "kaputt", "{\"a\":1}",
            "2|0|0:1000000000000001", "0|0|0:1000000000000001", "1|0|0:1000000000000001|", " 1|0|0:1000000000000001",
            // Moves and points: missing, negative, huge, written differently, not matching the board.
            "1||0:1000000000000001", "1|-1|0:1000000000000001", "1|1|0:1000000000000001", "1|2147483647|0:1000000000000001",
            "1|99999999999999999999|0:1000000000000001", "1|+0|0:1000000000000001", "1|00|0:1000000000000001", "1|٠|0:1000000000000001",
            "1|0|:1000000000000001", "1|0|4:1000000000000001", "1|0|-4:1000000000000001", "1|0|0,0:1000000000000001",
            "1|0|1000000000000001", "1|0|0:0:1000000000000001", "1|0|-2147483648:1000000000000001",
            // The board: too short, too long, unknown digits, too few numbers, numbers no game starts with.
            "1|0|0:", "1|0|0:100000000000001", "1|0|0:10000000000000001", "1|0|0:i000000000000001", "1|0|0:-000000000000001",
            "1|0|0:0000000000000000", "1|0|0:1000000000000000", "1|0|8:3000000000000000", "1|0|0:1100000000000001",
            "1|0|0:3000000000000001", "1|3|16:3000000000000003",
            // More than a board can hold.
            "1|131070|4194304:hh00000000000001", "1|0|0:hhhhhhhhhhhhhhhh",
        )
        for (text in bad) assertNull(TreatsState.decode(text, 1), text)
        // Capital letters are another way to write the same digits.
        val high = treats(listOf(1024, 2) + List(14) { 0 }).encode()
        assertNotNull(TreatsState.decode(high, 1))
        assertNull(TreatsState.decode(high.uppercase(), 1))
    }

    /** Every four that was dealt lowers the points. More of them than the numbers can be made of would still add up. */
    @Test
    fun moreFoursThanTheNumbersHaveRoomForAreRefused() {
        fun read(fours: Int) = TreatsState.decode("1|${5 - fours}|${16 - 4 * fours}:1113000000000000", 1)
        // 2, 2, 2 and an 8, made of up to two fours.
        for (fours in 0..2) assertEquals(16 - 4 * fours, read(fours)?.points)
        assertNull(read(3))
        assertNull(TreatsState.decode("1|0|-4:1110000000000000", 1), "less than no points")
        assertNull(TreatsState.decode("1|3|0:2001000101030100", 1), "more numbers than were dealt")
    }

    @Test
    fun theHistoryHasToFitTogether() {
        var state = TreatsState.start(21)
        repeat(50) { state = listOf(DOWN, LEFT, RIGHT, UP).firstNotNullOf { state.move(it) }.after }
        val (format, moves) = state.encode().split('|')
        val boards = state.encode().split('|').drop(2)
        fun text(boards: List<String>, moves: Any) = (listOf(format, "$moves") + boards).joinToString("|")
        assertEquals(state, TreatsState.decode(text(boards, moves), 21))
        // Fewer moves to take back are fine, a gap, another order or a board too many are not.
        assertEquals(state.numbers, TreatsState.decode(text(boards.drop(5), moves), 21)?.numbers)
        assertEquals(state.numbers, TreatsState.decode(text(boards.takeLast(1), moves), 21)?.numbers)
        assertNull(TreatsState.decode(text(boards.filterIndexed { i, _ -> i != 7 }, moves), 21))
        assertNull(TreatsState.decode(text(boards.filterIndexed { i, _ -> i != 7 }, 49), 21))
        assertNull(TreatsState.decode(text(boards.reversed(), moves), 21))
        assertNull(TreatsState.decode(text(boards + boards.last(), 51), 21))
        assertNull(TreatsState.decode(text(boards.dropLast(1), moves), 21))
        assertNull(TreatsState.decode(text(listOf(boards.first()) + boards, moves), 21))
        val next = listOf(DOWN, LEFT, RIGHT, UP).firstNotNullOf { state.move(it) }.after.encode().split('|').last()
        assertNull(TreatsState.decode(text(boards + next, 51), 21), "one more than can be taken back")
    }

    /** Whatever a changed text says: it is refused, or it is a game that could have been, and it can be played on. */
    @Test
    fun aChangedTextNeverBreaksTheGame() {
        val random = StableRandom(77)
        var state = TreatsState.start(8)
        repeat(200) { state = listOf(DOWN, LEFT, RIGHT, UP).firstNotNullOfOrNull { state.move(it) }?.after ?: state }
        val good = state.encode()
        for (length in 0 until good.length) assertNull(TreatsState.decode(good.take(length), 8), "the first $length")
        val signs = "0123456789abcdefgh|:-. x"
        var accepted = 0
        repeat(20_000) {
            val changed = StringBuilder(good)
            repeat(1 + random.nextInt(3)) {
                val at = random.nextInt(changed.length)
                when (random.nextInt(4)) {
                    0 -> changed.deleteCharAt(at)
                    1 -> changed.insert(at, signs[random.nextInt(signs.length)])
                    else -> changed.setCharAt(at, signs[random.nextInt(signs.length)])
                }
            }
            val text = changed.toString()
            val read = TreatsState.decode(text, 8) ?: return@repeat
            assertEquals(text, read.encode())
            if (text != good) accepted++
            var game = read
            repeat(30) { game = Direction.entries.firstNotNullOfOrNull { game.move(it) }?.after ?: game }
            assertEquals(game, TreatsState.decode(game.encode(), 8))
        }
        assertTrue(accepted < 200, "$accepted of 20000 changed texts were taken for a game")
    }

    @Test(timeout = 10_000)
    fun aHugeTextIsRefusedWithoutHanging() {
        assertNull(TreatsState.decode("1|" + "9".repeat(1_000_000), 1))
        assertNull(TreatsState.decode("1|0|" + "0:1000000000000001|".repeat(50_000), 1))
        assertNull(TreatsState.decode("1|0|0:" + "1".repeat(1_000_000), 1))
    }

    @Test
    fun anotherSeedIsAnotherGame() {
        assertNotEquals(TreatsState.start(1).numbers, TreatsState.start(2).numbers)
        val text = TreatsState.start(1).encode()
        assertEquals(TreatsState.start(1).numbers, TreatsState.decode(text, 2)?.numbers)
    }

    private companion object {
        const val FORMAT_SAMPLE = "1|3|0:0000000000110000|0:0010000000000011|4:1000000000102000|4:0000200010002010"
    }
}

/**
 * A game with these numbers on the board, as if only twos (and [fours] fours) had been dealt. The rules check that
 * points and moves fit the numbers, so they are worked out here. It has no moves to take back.
 */
internal fun treats(numbers: List<Int>, fours: Int = 0, seed: Long = 1): TreatsState {
    val moves = numbers.sum() / 2 - fours - 2
    val points = numbers.sumOf { (TreatsState.level(it) - 1) * it } - 4 * fours
    val levels = numbers.joinToString("") { TreatsState.level(it).toString(18) }
    return assertNotNull(TreatsState.decode("1|$moves|$points:$levels", seed), "no game leads to $numbers")
}

/** One field is empty, and what comes there after a move to the right leaves nothing to do. The seed belongs to it. */
internal fun almostStuck(): Pair<Long, TreatsState> = (1L..200L).firstNotNullOf { seed ->
    val state = treats(listOf(4, 8, 2, 0, 4, 16, 32, 8, 2, 64, 128, 16, 4, 256, 512, 1024), seed = seed)
    state.takeIf { it.move(Direction.RIGHT)!!.after.stuck }?.let { seed to it }
}
