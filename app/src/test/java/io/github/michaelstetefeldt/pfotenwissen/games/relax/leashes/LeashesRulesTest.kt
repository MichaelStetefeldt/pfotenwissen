package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The rules of "Leinensalat" without a screen: crossings, the puzzles, moves and hints. */
class LeashesRulesTest {

    /** About what 24 dp are on a tall phone. */
    private val gap = Gap(700, 370)

    // Crossings

    /** By the textbook instead of by sides: where the lines meet, as fractions of their lengths. */
    private fun meet(a1: Spot, a2: Spot, b1: Spot, b2: Spot): Boolean {
        fun times(x1: Int, y1: Int, x2: Int, y2: Int) = x1.toLong() * y2 - y1.toLong() * x2
        val (ax, ay) = Spot(a2.x - a1.x, a2.y - a1.y)
        val (bx, by) = Spot(b2.x - b1.x, b2.y - b1.y)
        val whole = times(ax, ay, bx, by)
        if (whole != 0L) {
            val alongA = times(b1.x - a1.x, b1.y - a1.y, bx, by)
            val alongB = times(b1.x - a1.x, b1.y - a1.y, ax, ay)
            return alongA in min(0L, whole)..max(0L, whole) && alongB in min(0L, whole)..max(0L, whole)
        }
        fun lies(p: Spot, from: Spot, to: Spot) = times(from.x - p.x, from.y - p.y, to.x - p.x, to.y - p.y) == 0L &&
            (from.x - p.x).toLong() * (to.x - p.x) + (from.y - p.y).toLong() * (to.y - p.y) <= 0L
        return lies(a1, b1, b2) || lies(a2, b1, b2) || lies(b1, a1, a2) || lies(b2, a1, a2)
    }

    private fun crossings(leashes: List<Leash>, spots: List<Spot>): Int = leashes.indices.sumOf { i ->
        (i + 1 until leashes.size).count { j ->
            val (one, other) = leashes[i] to leashes[j]
            setOf(one.a, one.b, other.a, other.b).size == 4 && meet(spots[one.a], spots[one.b], spots[other.a], spots[other.b])
        }
    }

    @Test
    fun linesCrossExactlyWhenTheyMeet() {
        val grid = (0..3).flatMap { x -> (0..3).map { y -> Spot(x, y) } }
        for (a1 in grid) for (a2 in grid) for (b1 in grid) for (b2 in grid) {
            assertEquals(meet(a1, a2, b1, b2), cross(a1, a2, b1, b2), "$a1-$a2 and $b1-$b2")
        }
    }

    @Test
    fun theTestIsExactOverTheWholeMeadow() {
        val random = StableRandom(3)
        fun spot() = Spot(random.nextInt(Spot.MAX + 1), random.nextInt(Spot.MAX + 1))
        repeat(20_000) {
            val (a1, a2, b1, b2) = List(4) { spot() }
            assertEquals(meet(a1, a2, b1, b2), cross(a1, a2, b1, b2), "$a1-$a2 and $b1-$b2")
        }
        // One unit decides, even across the whole meadow.
        assertTrue(cross(Spot(0, 0), Spot(10_000, 9_999), Spot(5_000, 0), Spot(5_000, 5_000)))
        assertFalse(cross(Spot(0, 0), Spot(10_000, 9_999), Spot(5_000, 0), Spot(5_000, 4_999)))
    }

    @Test
    fun leashesOfTheSameDogNeverCross() {
        val spots = listOf(Spot(0, 0), Spot(5_000, 0), Spot(10_000, 0), Spot(5_000, 5_000))
        // 0-2 runs right through dog 1. That alone is no crossing, the leash 1-3 that starts there is one.
        assertEquals(0, Tangle(listOf(Leash(0, 1), Leash(0, 2)), spots).crossings)
        val tangle = Tangle(listOf(Leash(0, 1), Leash(0, 2), Leash(1, 3)), spots)
        assertEquals(1, tangle.crossings)
        assertEquals(listOf(false, true, true), tangle.crossed.toList())
    }

    // Puzzles

    @Test
    fun everyPuzzleCanBeSolvedAndStartsTangled() {
        for (dogs in LeashesGame.variants.map { it.id.toInt() }) for (seed in 0L until 300L) {
            val puzzle = LeashPuzzle.generate(dogs, seed)
            val name = "$dogs dogs, seed $seed"
            assertEquals(0, crossings(puzzle.leashes, puzzle.solution), "$name: the solution has no crossing")
            assertTrue(crossings(puzzle.leashes, puzzle.start) >= LeashPuzzle.minCrossings(dogs), name)
            assertEquals(puzzle.leashes.toSet().toList(), puzzle.leashes, "$name: no leash twice")
            assertTrue(puzzle.leashes.all { it.a < it.b }, name)
            for (dog in 0 until dogs) assertTrue(puzzle.leashes.count { it.holds(dog) } in 1..LeashPuzzle.MAX_LEASHES, "$name: dog $dog")
            for (spots in listOf(puzzle.start, puzzle.solution)) {
                assertEquals(dogs, spots.toSet().size, name)
                assertTrue(spots.all { it.inside }, name)
            }
        }
    }

    @Test
    fun aStartNeedsThreeEightOrFifteenCrossings() {
        assertEquals(listOf(3, 8, 15), listOf(6, 10, 15).map(LeashPuzzle::minCrossings))
    }

    /** A stored game fits its seed only. If this changes, everyone's games are lost. */
    @Test
    fun aSeedAlwaysGivesTheSamePuzzle() {
        assertEquals(LeashPuzzle.generate(10, 5), LeashPuzzle.generate(10, 5))
        assertNotEquals(LeashPuzzle.generate(10, 5), LeashPuzzle.generate(10, 6))
        assertEquals(
            "1|0,1;0,3;0,4;1,2;1,3;1,4;2,4;2,5;3,5|5000,714;8712,2857;8712,7143;5000,9286;1288,7143;1288,2857|0|",
            LeashesState(LeashPuzzle.generate(6, 1)).encode(),
        )
        assertEquals(
            "1|0,3;0,6;0,11;0,14;1,2;1,4;1,5;1,7;2,5;2,9;2,12;3,6;3,11;3,13;4,7;4,12;5,7;5,8;6,10;6,13;7,10;8,11;8,13;8,14;9,12;10,13;11,14" +
                "|5000,714;6743,1085;8185,2132;9076,3676;9263,5448;8712,7143;7519,8467;5891,9192;4109,9192;2481,8467;1288,7143;737,5448;924,3676;" +
                "1815,2132;3257,1085|0|",
            LeashesState(LeashPuzzle.generate(15, 1)).encode(),
        )
    }

    /** Sine and cosine may differ in the last digit from device to device. No place may be so close to the edge of rounding. */
    @Test
    fun everyDeviceRoundsTheCircleAlike() {
        for (dogs in listOf(6, 10, 15)) for (i in 0 until dogs) {
            val angle = i * 2 * PI / dogs
            for (exact in listOf(LeashPuzzle.RADIUS * sin(angle), LeashPuzzle.RADIUS * cos(angle))) {
                assertTrue(abs(abs(exact) % 1 - 0.5) > 0.001, "dog $i of $dogs: $exact")
            }
        }
    }

    // Moves

    @Test
    fun aMoveIsCountedAndCanBeTakenBack() {
        val start = newGame(6, 1)
        val one = start.move(2, Spot(100, 200), gap)
        assertEquals(Spot(100, 200), one.spots[2])
        assertEquals(1, one.moves)
        val two = one.move(2, Spot(9_000, 5_000), gap)
        assertEquals(2, two.moves)
        assertEquals(one, two.undo())
        assertEquals(start, two.undo().undo())
        assertEquals(start, start.undo(), "no way back from the start")
    }

    @Test
    fun aDogPutBackWhereItWasIsNoMove() {
        val start = newGame(6, 1)
        assertEquals(start, start.move(2, start.spots[2], gap))
    }

    @Test
    fun aDogStaysOnTheMeadow() {
        val start = newGame(6, 1)
        assertEquals(Spot(0, 10_000), start.move(2, Spot(-500, 12_000), gap).spots[2])
    }

    @Test
    fun aDogPutOnAnotherOneMovesAside() {
        val start = newGame(6, 1)
        for ((dx, dy) in listOf(0 to 0, 50 to 0, 0 to -50, -300 to 100)) {
            val other = start.spots[4]
            val wish = Spot(other.x + dx, other.y + dy)
            val state = start.move(1, wish, gap)
            assertTrue(gap.between(state.spots[1], other) in 1.0..1.2, "just beside: ${state.spots[1]}")
            assertTrue(gap.between(state.spots[1], wish) <= 1.2, "not far from the finger: ${state.spots[1]}")
            assertEquals(other, state.spots[4], "the other one stays")
        }
        // Towards the side it was put down on.
        assertTrue(start.move(1, Spot(start.spots[4].x + 50, start.spots[4].y), gap).spots[1].x > start.spots[4].x)
    }

    /** On the smallest meadow a gap takes up the most of it. Even then there is a free place, also in a corner or a heap of dogs. */
    @Test
    fun thereIsAlwaysAPlaceBeside() {
        val narrow = Gap(MeadowScale.MAX_GAP, MeadowScale.MAX_GAP)
        for (seed in 0L until 200L) {
            val random = StableRandom(seed)
            val spots = LeashPuzzle.circle(15).toMutableList()
            repeat(40) {
                val dog = random.nextInt(15)
                val corner = Spot(random.nextInt(2) * Spot.MAX, random.nextInt(2) * Spot.MAX)
                val wish = if (random.nextInt(3) == 0) corner else spots[random.nextInt(15)]
                val others = spots.filterIndexed { i, _ -> i != dog }
                val spot = assertNotNull(freeSpot(wish, others, narrow), "seed $seed")
                assertTrue(spot.inside && others.all { narrow.between(it, spot) >= 1 }, "seed $seed")
                spots[dog] = spot
            }
        }
    }

    @Test
    fun onlyTheLastHundredMovesCanBeTakenBack() {
        var state = newGame(6, 1)
        repeat(130) { state = state.move(0, Spot(it, it), gap) }
        assertEquals(130, state.moves)
        repeat(200) { state = state.undo() }
        assertEquals(30, state.moves)
        assertEquals(Spot(29, 29), state.spots[0])
        assertEquals(state, LeashesState.decode(state.encode(), state.puzzle))
    }

    // Whole games

    @Test
    fun movingEveryDogToItsPlaceInTheSolutionSolvesThePuzzle() {
        for (dogs in listOf(6, 10, 15)) for (seed in 0L until 20L) {
            var state = newGame(dogs, seed)
            // On the way a dog may sit close to another one.
            for (dog in 0 until dogs) state = state.move(dog, state.puzzle.solution[dog], TINY)
            assertTrue(state.solved, "$dogs dogs, seed $seed")
            assertEquals(state, LeashesState.decode(state.encode(), state.puzzle))
        }
    }

    @Test
    fun randomGamesStayTrueAndCanBeStoredAtAnyTime() {
        for (dogs in listOf(6, 10, 15)) for (seed in 0L until 25L) {
            val random = StableRandom(seed * 31 + dogs)
            var state = newGame(dogs, seed)
            repeat(60) {
                val wish = Spot(random.nextInt(11_000), random.nextInt(11_000))
                state = if (random.nextInt(4) == 0) state.undo() else state.move(random.nextInt(dogs), wish, gap)
                assertTrue(state.spots.all { it.inside })
                assertEquals(crossings(state.puzzle.leashes, state.spots), state.crossings)
                assertEquals(state.crossings == 0, state.solved)
                assertEquals(state, LeashesState.decode(state.encode(), LeashPuzzle.generate(dogs, seed)))
            }
        }
    }

    // Storing

    private fun played(moves: Int): LeashesState {
        val random = StableRandom(moves.toLong())
        var state = newGame(6, 9)
        while (state.moves < moves) state = state.move(random.nextInt(6), Spot(random.nextInt(10_001), random.nextInt(10_001)), gap)
        return state
    }

    private fun LeashesState.with(dog: Int, spot: Spot) = copy(spots = spots.mapIndexed { i, old -> if (i == dog) spot else old })

    @Test
    fun whatWasNotWrittenByThisGameIsNoState() {
        val state = played(3)
        val puzzle = state.puzzle
        val text = state.encode()
        val (version, leashes, spots, moves, past) = text.split('|')
        assertEquals(state, LeashesState.decode(text, puzzle))
        fun text(vararg fields: String) = fields.joinToString("|")

        val broken = listOf(
            "", "1", "|", "||||", "kaputt", "$text|", " $text", "$text\n", text.dropLast(1), text + text, "x".repeat(1_000_000),
            text("2", leashes, spots, moves, past),
            text(version, leashes.substringAfter(';'), spots, moves, past),
            text(version, leashes.replaceFirst("0,", "1,"), spots, moves, past),
            text(version, leashes, spots.substringAfter(';'), moves, past),
            text(version, leashes, "$spots;1,1", moves, past),
            text(version, leashes, "-1" + spots.dropWhile { it != ',' }, moves, past),
            text(version, leashes, "10001" + spots.dropWhile { it != ',' }, moves, past),
            text(version, leashes, "99999999999" + spots.dropWhile { it != ',' }, moves, past),
            text(version, leashes, "0$spots", moves, past),
            text(version, leashes, spots, "-1", past),
            text(version, leashes, spots, "2", past),
            text(version, leashes, spots, "03", past),
            text(version, leashes, spots, "+3", past),
            text(version, leashes, spots, "100000000", past),
            text(version, leashes, spots, "", past),
            text(version, leashes, spots, moves, past.replaceBefore(',', "6")),
            text(version, leashes, spots, moves, past.replaceBefore(',', "-1")),
            text(version, leashes, spots, moves, past.replace(";", ",")),
            text(version, leashes, spots, moves, "$past;0,20000,0"),
        )
        for (wrong in broken) assertNull(LeashesState.decode(wrong, puzzle), wrong.take(200))
        assertNull(LeashesState.decode(text, LeashPuzzle.generate(6, 10)), "another puzzle")
        assertNull(LeashesState.decode(text, LeashPuzzle.generate(10, 9)), "another number of dogs")
    }

    @Test
    fun twoDogsNeverShareASpot() {
        val start = newGame(6, 9)
        val heap = start.with(0, start.spots[1]).copy(moves = 1, past = listOf(Step(0, start.spots[0])))
        assertNull(LeashesState.decode(heap.encode(), start.puzzle))
    }

    @Test
    fun theWayBackMustLeadToTheStart() {
        val state = played(3)
        val resting = state.spots.indices.first { dog -> state.past.none { it.dog == dog } }
        val shifted = state.with(resting, Spot(1, 1))
        assertNull(LeashesState.decode(shifted.encode(), state.puzzle), "a dog that never moved is not where it was")
        val leapt = state.copy(past = state.past.mapIndexed { i, step -> if (i == 0) Step(step.dog, Spot(1, 1)) else step })
        assertNull(LeashesState.decode(leapt.encode(), state.puzzle), "the first move began elsewhere")
        val idle = state.copy(moves = 4, past = state.past + Step(resting, state.spots[resting]))
        assertNull(LeashesState.decode(idle.encode(), state.puzzle), "a move that led nowhere")
        val start = LeashesState(state.puzzle)
        val twice = start.move(0, Spot(1, 1), gap).move(0, Spot(9_000, 9_000), gap)
        val met = twice.copy(past = listOf(twice.past[0], Step(0, start.spots[1])))
        assertNull(LeashesState.decode(met.encode(), state.puzzle), "two dogs on one spot, one move ago")
    }

    /** Every single character changed, dropped or doubled: never a crash, and never a state that would be written differently. */
    @Test
    fun damagedTextsAreTurnedDownOrStillTrue() {
        for (moves in listOf(0, 1, 7, 104)) {
            val state = played(moves)
            val text = state.encode()
            var kept = 0
            for (i in text.indices) for (piece in listOf("", "0", "9", "-", ",", ";", "|", " ", "x", text[i].toString().repeat(2))) {
                val damaged = text.replaceRange(i, i + 1, piece)
                val read = LeashesState.decode(damaged, state.puzzle) ?: continue
                kept++
                assertEquals(damaged, read.encode())
                assertTrue(read.spots.all { it.inside } && read.past.size <= read.moves)
            }
            assertTrue(kept < text.length * 10 / 2, "$moves moves: $kept texts still read")
        }
    }

    private fun damaged(text: String, random: StableRandom): String {
        val at = random.nextInt(text.length)
        return when (random.nextInt(5)) {
            0 -> text.removeRange(at, at + 1)
            1 -> text.take(at)
            // One digit more makes a number ten times as large.
            2 -> text.take(at) + random.nextInt(10) + text.drop(at)
            3 -> text.toCharArray().also { it[at] = text[random.nextInt(text.length)] }.concatToString()
            // Two whole entries swapped: everything still looks right on its own.
            else -> {
                val mark = if (random.nextInt(2) == 0) ';' else ','
                val parts = text.split(mark).toMutableList()
                val (one, other) = List(2) { random.nextInt(parts.size) }
                parts[one] = parts[other].also { parts[other] = parts[one] }
                parts.joinToString(mark.toString())
            }
        }.ifEmpty { "1" }
    }

    /** Whatever is still read is a game one can go on with: every step of its way back can be stored and read again. */
    @Test
    fun badlyDamagedTextsAreTurnedDownOrStillAGame() {
        val random = StableRandom(5)
        val games = listOf(1, 2, 5, 12).map(::played)
        var read = 0
        repeat(5_000) { round ->
            val before = games[round % games.size]
            var text = before.encode()
            repeat(1 + random.nextInt(3)) { text = damaged(text, random) }
            var game = LeashesState.decode(text, before.puzzle) ?: return@repeat
            read++
            while (true) {
                assertTrue(game.spots.all { it.inside } && game.spots.toSet().size == game.spots.size, text)
                assertEquals(game, LeashesState.decode(game.encode(), game.puzzle), text)
                if (game.past.isEmpty()) break
                game = game.undo()
            }
        }
        assertTrue(read > 100, "only $read of the texts were read at all")
    }

    // Hints

    private val raster = (0..Spot.MAX step 500).flatMap { y -> (0..Spot.MAX step 500).map { x -> Spot(x, y) } }

    /** Every dog to every place, counted from scratch. */
    private fun fewestCrossings(state: LeashesState, dogs: Iterable<Int>): Int = dogs.minOf { dog ->
        val others = state.spots.filterIndexed { i, _ -> i != dog }
        raster.filter { spot -> others.all { gap.between(it, spot) >= 1 } }.minOf { spot ->
            Tangle(state.puzzle.leashes, state.spots.mapIndexed { i, old -> if (i == dog) spot else old }).crossings
        }
    }

    @Test
    fun theHintIsTheMoveThatHelpsMost() {
        var stuck = 0
        for (dogs in listOf(6, 10)) for (seed in 0L until 12L) {
            var state = newGame(dogs, seed)
            while (true) {
                val hint = state.bestMove(gap)
                val fewest = fewestCrossings(state, 0 until dogs)
                if (hint == null) {
                    assertTrue(state.solved || fewest >= state.crossings, "$dogs dogs, seed $seed: a move would help")
                    if (!state.solved) stuck++
                    break
                }
                assertEquals(fewest, hint.crossings, "$dogs dogs, seed $seed")
                val next = state.move(hint.dog, hint.spot, gap)
                assertEquals(hint.spot, next.spots[hint.dog], "the place is free")
                assertEquals(hint.crossings, next.crossings)
                assertTrue(next.crossings < state.crossings)
                state = next
            }
        }
        assertTrue(stuck > 0, "no seed here ends where no single move helps")
    }

    @Test
    fun theHintForOneDogMovesOnlyThatOne() {
        for (seed in 0L until 5L) {
            val state = newGame(10, seed)
            for (dog in 0 until 10) {
                val hint = state.bestMove(gap, listOf(dog))
                val fewest = fewestCrossings(state, listOf(dog))
                if (fewest >= state.crossings) assertNull(hint) else assertEquals(dog to fewest, hint?.dog to hint?.crossings)
            }
        }
    }

    @Test
    fun aSolvedPuzzleNeedsNoHint() {
        val puzzle = LeashPuzzle.generate(6, 1)
        assertNull(LeashesState(puzzle, puzzle.solution).bestMove(gap))
        assertNotNull(LeashesState(puzzle).bestMove(gap))
    }
}
