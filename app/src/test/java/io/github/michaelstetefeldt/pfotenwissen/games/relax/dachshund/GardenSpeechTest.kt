package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** What TalkBack says about the garden: the way to the treat, what is occupied, what is new. */
class GardenSpeechTest {

    @Test
    fun theGardenInAFewWords() {
        assertEquals("Dackel, 3 Felder lang. Leckerli: 3 nach rechts, 2 nach oben. Belegt: links.", garden("1|55|LL|83").description())
        assertEquals("Dackel, 5 Felder lang. Leckerli: 1 nach rechts, 1 nach unten. Belegt: unten.", garden("1|55|DDLL|66").description())
        assertEquals(
            "Dackel, 8 Felder lang. Leckerli: 5 nach rechts, 5 nach unten. Belegt: oben, unten und links.",
            garden("1|55|ULDDRRU|00").description(),
        )
    }

    @Test
    fun theWayToTheTreatIsTheShortestOne() {
        fun way(text: String) = garden(text).description().substringAfter("Leckerli: ").substringBefore(".")
        assertEquals("1 nach rechts, 2 nach oben", way("1|91|LL|09"), "over the edge")
        assertEquals("2 nach links, 1 nach unten", way("1|09|RR|80"))
        assertEquals("4 nach links", way("1|05|RR|65"))
        assertEquals("5 nach unten", way("1|55|LL|50"), "both ways are the same length")
    }

    /** Whoever follows the words gets there, from anywhere to anywhere. */
    @Test
    fun theWayAlwaysLeadsToTheTreat() {
        for (seed in 1L..300L) {
            val random = StableRandom(seed)
            val garden = (0 until 60).fold(Garden.start(seed)) { garden, _ -> if (garden.end == null) garden.step(garden.anyWay(random)) else garden }
            var at = garden.head
            for ((count, side) in Regex("""(\d) nach (\w+)""").findAll(garden.description()).map { it.destructured }) {
                val way = Direction.entries.single { it.label == "Nach $side" }
                repeat(count.toInt()) { at = at.next(way) }
                assertTrue(count.toInt() in 1..5, garden.description())
            }
            assertEquals(garden.treat, at, garden.description())
        }
    }

    @Test
    fun whatIsNewAfterAStep() {
        val straightOn = garden("1|55|LL|83").step(Direction.UP)
        assertEquals("Leckerli: 3 nach rechts, 1 nach oben.", straightOn.news(ate = false), "that he cannot turn round is nothing new")
        val beside = garden("1|55|LLURRRRR|00").step(Direction.RIGHT)
        assertEquals("Leckerli: 4 nach rechts, 5 nach unten. Belegt: oben.", beside.news(ate = false))
        assertEquals("Gefressen! 9 Felder lang. Leckerli: 4 nach rechts, 5 nach unten. Belegt: oben.", beside.news(ate = true))
    }

    /** TalkBack only speaks when the words change. */
    @Test
    fun everyPressAgainstTheSameSideIsAnswered() {
        val said = generateSequence(occupiedNews(Direction.RIGHT, last = "")) { occupiedNews(Direction.RIGHT, last = it) }.take(4).toList()
        assertEquals(listOf("Nach rechts ist belegt.", "Nach rechts ist immer noch belegt."), said.take(2))
        for ((last, next) in said.zipWithNext()) assertNotEquals(last, next)
        assertEquals("Nach links ist belegt.", occupiedNews(Direction.LEFT, last = said.first()))
    }

    @Test
    fun theEndInWords() {
        val curled = garden("1|55|ULDDRRUU|00")
        assertEquals("Er hat sich eingerollt.", curled.news(ate = false))
        assertEquals("Dackel, 9 Felder lang. Leckerli: 5 nach rechts, 5 nach unten. Er hat sich eingerollt.", curled.description())
        val full = roundTrip().runningFold(Garden.start(1)) { garden, way -> garden.step(way) }.first { it.end != null }
        assertEquals("Gefressen! 100 Felder lang. Der ganze Garten ist voll Dackel.", full.news(ate = true))
        assertEquals("Dackel, 100 Felder lang. Der ganze Garten ist voll Dackel.", full.description())
    }

    @Test
    fun whereHeWalksByHimselfItAlsoSaysWhetherHeDoes() {
        val garden = garden("1|55|LL|83")
        val walk = Walk(garden, byHimself = true)
        assertEquals(garden.description(), Walk(garden, byHimself = false).description())
        assertEquals("${garden.description()} Er wartet auf eine Richtung.", walk.description())
        val walking = walk.go(Direction.UP)
        assertEquals("${walking.garden.description()} Er läuft.", walking.description())
        assertEquals("${walking.garden.description()} Pause.", walking.pause().description())
        val curled = garden("1|55|ULDDRRUU|00")
        assertEquals(curled.description(), Walk(curled, byHimself = true).description())
    }
}
