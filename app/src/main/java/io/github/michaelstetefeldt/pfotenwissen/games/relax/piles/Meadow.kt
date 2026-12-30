// Based on Minesweeper Multiplatform (https://github.com/Xacalet/Minesweeper, commit 4583b53): engine/Game.kt, engine/RandomMinePlanter.kt.
// Copyright (c) 2021 Alex Barceló. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: immutable, no clock, no recursion, stepping into a pile ends nothing, same piles for a seed in every app version, can be stored.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom

/** Every meadow is this wide, so that a field stays large enough for a finger on a narrow phone. */
const val MEADOW_COLUMNS = 8

/** [id] is that of the variant. Fields are numbered row by row. */
enum class MeadowSize(val id: String, val rows: Int, val piles: Int) {
    FRONT_GARDEN("vorgarten", rows = 8, piles = 8),
    DOG_MEADOW("hundewiese", rows = 12, piles = 15),
    CITY_PARK("stadtpark", rows = 16, piles = 24);

    val fields: Int = rows * MEADOW_COLUMNS

    private val around: List<List<Int>> = List(fields) { index ->
        val row = index / MEADOW_COLUMNS
        val column = index % MEADOW_COLUMNS
        buildList {
            for (r in row - 1..row + 1) for (c in column - 1..column + 1) {
                if (r in 0 until rows && c in 0 until MEADOW_COLUMNS && (r != row || c != column)) add(r * MEADOW_COLUMNS + c)
            }
        }
    }

    /** The up to eight fields around a field, also diagonally. */
    fun around(index: Int): List<Int> = around[index]
}

/** What can be seen of a field. */
enum class Cover { CLOSED, BAG, OPEN, STEPPED_IN }

/** [code] stands for the field in the stored text; the capital letters are the piles. */
private enum class Field(val code: Char, val pile: Boolean, val cover: Cover) {
    CLEAN_CLOSED('c', pile = false, Cover.CLOSED),
    CLEAN_BAG('b', pile = false, Cover.BAG),
    CLEAN_OPEN('o', pile = false, Cover.OPEN),
    PILE_CLOSED('C', pile = true, Cover.CLOSED),
    PILE_BAG('B', pile = true, Cover.BAG),
    PILE_STEPPED_IN('O', pile = true, Cover.STEPPED_IN),
}

/**
 * The meadow with its hidden piles. A move returns the meadow after it, or this one if it changes nothing. Only the first
 * [look] spreads the piles, and never on or next to the field it goes to: that way it always opens an area.
 */
@ConsistentCopyVisibility
data class Meadow private constructor(val size: MeadowSize, private val fields: List<Field>) {

    /** How many piles were stepped into. */
    val steps: Int = fields.count { it == Field.PILE_STEPPED_IN }

    /** How many piles are still to be found, going by the bags. Negative if there are more bags than piles. */
    val left: Int = size.piles - steps - fields.count { it.cover == Cover.BAG }

    /** Every clean field is open. It takes no bags for that, and stepping into a pile does not prevent it. */
    val done: Boolean = fields.none { !it.pile && it.cover != Cover.OPEN }

    fun cover(index: Int): Cover = fields[index].cover

    /** What an open field says. */
    fun pilesAround(index: Int): Int = size.around(index).count { fields[it].pile }

    /** Looks under a closed field. A bag protects its field. [seed] decides where the piles lie. */
    fun look(index: Int, seed: Long): Meadow = when {
        cover(index) != Cover.CLOSED -> this
        fields.any { it.pile } -> open(listOf(index))
        else -> spreadPiles(index, seed).open(listOf(index))
    }

    /** Puts a bag on a closed field or takes it away again. */
    fun toggleBag(index: Int): Meadow {
        if (done) return this
        val changed = when (fields[index]) {
            Field.CLEAN_CLOSED -> Field.CLEAN_BAG
            Field.CLEAN_BAG -> Field.CLEAN_CLOSED
            Field.PILE_CLOSED -> Field.PILE_BAG
            Field.PILE_BAG -> Field.PILE_CLOSED
            Field.CLEAN_OPEN, Field.PILE_STEPPED_IN -> return this
        }
        return copy(fields = fields.toMutableList().also { it[index] = changed })
    }

    /** Whether exactly as many bags and known piles lie around an open field as it says, and something there is still closed. */
    fun canLookAround(index: Int): Boolean {
        if (cover(index) != Cover.OPEN) return false
        val covers = size.around(index).map(::cover)
        val found = covers.count { it == Cover.BAG || it == Cover.STEPPED_IN }
        return found > 0 && found == pilesAround(index) && Cover.CLOSED in covers
    }

    /** Looks under everything around a number that has no bag. If a bag lies in the wrong place, this leads into a pile. */
    fun lookAround(index: Int): Meadow = if (canLookAround(index)) open(size.around(index)) else this

    private fun spreadPiles(first: Int, seed: Long): Meadow {
        val candidates = fields.indices - (size.around(first) + first).toSet()
        val piles = StableRandom(seed).shuffled(candidates).take(size.piles).toSet()
        return copy(
            fields = fields.mapIndexed { index, field ->
                when {
                    index !in piles -> field
                    field == Field.CLEAN_BAG -> Field.PILE_BAG
                    else -> Field.PILE_CLOSED
                }
            },
        )
    }

    /** Opens what is closed in [start], and from every field without a pile around it on to its neighbours. */
    private fun open(start: List<Int>): Meadow {
        val next = fields.toMutableList()
        val waiting = ArrayDeque(start)
        while (waiting.isNotEmpty()) {
            val index = waiting.removeFirst()
            when (next[index]) {
                Field.PILE_CLOSED -> next[index] = Field.PILE_STEPPED_IN
                Field.CLEAN_CLOSED -> {
                    next[index] = Field.CLEAN_OPEN
                    if (pilesAround(index) == 0) waiting += size.around(index)
                }
                else -> Unit
            }
        }
        val opened = copy(fields = next)
        // At the end the remaining bags come by themselves.
        return if (opened.done) copy(fields = next.map { if (it == Field.PILE_CLOSED) Field.PILE_BAG else it }) else opened
    }

    fun encode(): String = PREFIX + fields.joinToString("") { it.code.toString() }

    /** Whether a game can get here. */
    private fun reachable(): Boolean {
        val piles = fields.count { it.pile }
        if (piles == 0) return fields.none { it.cover == Cover.OPEN }
        val opensAnArea = fields.indices.any { cover(it) == Cover.OPEN && pilesAround(it) == 0 }
        return piles == size.piles && opensAnArea && !(done && Field.PILE_CLOSED in fields)
    }

    companion object {
        /** The version of the format. */
        private const val PREFIX = "1|"

        fun untouched(size: MeadowSize): Meadow = Meadow(size, List(size.fields) { Field.CLEAN_CLOSED })

        /** Reads what [encode] wrote. Null for everything that is not a meadow of this [size] in the middle or at the end of a game. */
        fun decode(text: String, size: MeadowSize): Meadow? {
            if (!text.startsWith(PREFIX) || text.length != PREFIX.length + size.fields) return null
            val fields = text.drop(PREFIX.length).map { code -> Field.entries.firstOrNull { it.code == code } ?: return null }
            return Meadow(size, fields).takeIf { it.reachable() }
        }
    }
}
