package io.github.michaelstetefeldt.pfotenwissen.games.snooker

import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/** 2D vector in table units. The table is [SnookerTable.WIDTH] wide and [SnookerTable.HEIGHT] long (portrait). */
data class Vec(val x: Float, val y: Float) {
    operator fun plus(other: Vec) = Vec(x + other.x, y + other.y)
    operator fun minus(other: Vec) = Vec(x - other.x, y - other.y)
    operator fun times(factor: Float) = Vec(x * factor, y * factor)
    infix fun dot(other: Vec) = x * other.x + y * other.y
    val length: Float get() = sqrt(x * x + y * y)

    fun normalized(): Vec {
        val l = length
        return if (l < 1e-6f) Zero else Vec(x / l, y / l)
    }

    companion object {
        val Zero = Vec(0f, 0f)
    }
}

enum class BallKind { CUE, SAYS_TRUE, SAYS_FALSE }

data class Ball(val kind: BallKind, val pos: Vec, val vel: Vec = Vec.Zero, val potted: Boolean = false) {
    val moving: Boolean get() = !potted && (vel.x != 0f || vel.y != 0f)
}

sealed interface TableEvent {
    data class Potted(val kind: BallKind) : TableEvent
}

/** What the aiming line shows: where the white ball will touch first, and where the touched ball would go. */
data class AimGuide(val contact: Vec, val target: Ball?, val targetDirection: Vec?)

/**
 * Deliberately small billiards physics: equal balls, rolling friction, cushions and six pockets.
 * Fixed time steps keep it deterministic, so shots can be unit-tested without a device.
 */
class SnookerTable(balls: List<Ball>) {
    var balls: List<Ball> = balls
        private set

    /** Time left over from the previous [advance] call that was shorter than one step. */
    private var carry = 0f

    val moving: Boolean get() = balls.any { it.moving }

    /** Pushes the white ball. [power] 0..1 is mapped to the speed range. */
    fun shoot(direction: Vec, power: Float) {
        val dir = direction.normalized()
        val speed = power.coerceIn(0f, 1f) * MAX_SPEED
        balls = balls.map { if (it.kind == BallKind.CUE && !it.potted) it.copy(vel = dir * speed) else it }
        carry = 0f
    }

    /** Advances the simulation by [seconds] (one display frame) and returns what happened. */
    fun advance(seconds: Float): List<TableEvent> {
        val events = mutableListOf<TableEvent>()
        var remaining = carry + seconds
        while (remaining >= STEP_S && moving) {
            step(events)
            remaining -= STEP_S
        }
        carry = if (moving) remaining else 0f
        return events
    }

    /** Plays the current shot to the end at once (used with "reduce motion"). */
    fun runToRest(maxSeconds: Float = 30f): List<TableEvent> {
        val events = mutableListOf<TableEvent>()
        var steps = (maxSeconds / STEP_S).toInt()
        while (moving && steps-- > 0) step(events)
        // Safety net: never leave a ball crawling forever.
        if (moving) balls = balls.map { it.copy(vel = Vec.Zero) }
        carry = 0f
        return events
    }

    /** Puts a potted white ball back on its start spot (or the nearest free spot above it). */
    fun respotCue(spot: Vec) {
        val cue = balls.firstOrNull { it.kind == BallKind.CUE } ?: return
        if (!cue.potted) return
        var p = spot
        var guard = 0
        while (balls.any { !it.potted && it.kind != BallKind.CUE && (it.pos - p).length < 2 * BALL_RADIUS + 0.01f } && guard++ < 40) {
            p = Vec(p.x, p.y - BALL_RADIUS)
        }
        balls = balls.map { if (it.kind == BallKind.CUE) Ball(BallKind.CUE, p) else it }
    }

    fun aimGuide(direction: Vec): AimGuide? {
        val cue = balls.firstOrNull { it.kind == BallKind.CUE && !it.potted } ?: return null
        val u = direction.normalized()
        if (u == Vec.Zero) return null
        var bestT = wallDistance(cue.pos, u)
        var hit: Ball? = null
        val reach = 2 * BALL_RADIUS
        for (other in balls) {
            if (other.kind == BallKind.CUE || other.potted) continue
            val oc = cue.pos - other.pos
            val b = u dot oc
            val c = (oc dot oc) - reach * reach
            val disc = b * b - c
            if (c <= 0f || disc < 0f) continue
            val t = -b - sqrt(disc)
            if (t in 0f..bestT) {
                bestT = t
                hit = other
            }
        }
        val contact = cue.pos + u * bestT
        return AimGuide(contact, hit, hit?.let { (it.pos - contact).normalized() })
    }

    private fun step(events: MutableList<TableEvent>) {
        val b = balls.toMutableList()
        for (i in b.indices) {
            val ball = b[i]
            if (ball.moving) b[i] = ball.copy(pos = ball.pos + ball.vel * STEP_S)
        }
        for (i in b.indices) {
            val ball = b[i]
            if (ball.potted) continue
            if (POCKETS.indices.any { (ball.pos - POCKETS[it]).length < pocketRadius(it) }) {
                b[i] = ball.copy(potted = true, vel = Vec.Zero)
                events += TableEvent.Potted(ball.kind)
            }
        }
        for (i in b.indices) {
            for (j in i + 1 until b.size) {
                val p = b[i]
                val q = b[j]
                if (p.potted || q.potted) continue
                val d = q.pos - p.pos
                val dist = d.length
                if (dist >= 2 * BALL_RADIUS || dist < 1e-6f) continue
                val n = d * (1f / dist)
                val push = n * ((2 * BALL_RADIUS - dist) / 2f)
                var pVel = p.vel
                var qVel = q.vel
                val approach = (p.vel - q.vel) dot n
                if (approach > 0f) {
                    val impulse = n * (approach * (1f + BALL_BOUNCE) / 2f)
                    pVel = p.vel - impulse
                    qVel = q.vel + impulse
                }
                b[i] = p.copy(pos = p.pos - push, vel = pVel)
                b[j] = q.copy(pos = q.pos + push, vel = qVel)
            }
        }
        for (i in b.indices) {
            val ball = b[i]
            if (ball.potted) continue
            var x = ball.pos.x
            var y = ball.pos.y
            var vx = ball.vel.x
            var vy = ball.vel.y
            if (x < BALL_RADIUS) { x = BALL_RADIUS; if (vx < 0f) vx = -vx * CUSHION_BOUNCE }
            if (x > WIDTH - BALL_RADIUS) { x = WIDTH - BALL_RADIUS; if (vx > 0f) vx = -vx * CUSHION_BOUNCE }
            if (y < BALL_RADIUS) { y = BALL_RADIUS; if (vy < 0f) vy = -vy * CUSHION_BOUNCE }
            if (y > HEIGHT - BALL_RADIUS) { y = HEIGHT - BALL_RADIUS; if (vy > 0f) vy = -vy * CUSHION_BOUNCE }
            b[i] = ball.copy(pos = Vec(x, y), vel = Vec(vx, vy))
        }
        for (i in b.indices) {
            val ball = b[i]
            if (!ball.moving) continue
            val speed = ball.vel.length
            val slower = speed - FRICTION * STEP_S
            b[i] = ball.copy(vel = if (slower < REST_SPEED) Vec.Zero else ball.vel * (slower / speed))
        }
        balls = b
    }

    private fun wallDistance(p: Vec, u: Vec): Float {
        val tx = when {
            u.x > 0f -> (WIDTH - BALL_RADIUS - p.x) / u.x
            u.x < 0f -> (BALL_RADIUS - p.x) / u.x
            else -> Float.MAX_VALUE
        }
        val ty = when {
            u.y > 0f -> (HEIGHT - BALL_RADIUS - p.y) / u.y
            u.y < 0f -> (BALL_RADIUS - p.y) / u.y
            else -> Float.MAX_VALUE
        }
        return min(tx, ty).coerceAtLeast(0f)
    }

    companion object {
        const val WIDTH = 1f
        const val HEIGHT = 1.75f
        const val BALL_RADIUS = 0.04f

        /** Fastest shot in table units per second; friction stops it after roughly three seconds. */
        const val MAX_SPEED = 3.4f
        const val FRICTION = 1.15f
        const val CUSHION_BOUNCE = 0.78f
        const val BALL_BOUNCE = 0.96f
        const val STEP_S = 1f / 240f
        const val REST_SPEED = 0.015f

        /** Corners, then the middles of the long sides. */
        val POCKETS = listOf(
            Vec(0f, 0f), Vec(WIDTH, 0f),
            Vec(0f, HEIGHT / 2), Vec(WIDTH, HEIGHT / 2),
            Vec(0f, HEIGHT), Vec(WIDTH, HEIGHT),
        )

        /** Capture radius around a pocket's centre: corners are a little more forgiving than middle pockets. */
        fun pocketRadius(index: Int): Float = if (index == 2 || index == 3) 0.078f else 0.09f

        /** Start spot of the white ball, in the "D" at the bottom end. */
        fun cueSpot(random: Random): Vec = Vec(0.32f + random.nextFloat() * 0.36f, HEIGHT * 0.84f)

        /**
         * A fair random layout: the two answer balls in the upper part, apart from each other,
         * away from the pockets and not too close to the white ball.
         */
        fun randomLayout(random: Random): List<Ball> {
            val cue = cueSpot(random)
            val placed = mutableListOf<Vec>()
            fun fits(p: Vec) = (p - cue).length > 0.45f &&
                placed.all { (p - it).length > 0.24f } &&
                POCKETS.all { (p - it).length > 0.24f }
            repeat(2) {
                var p: Vec
                var tries = 0
                do {
                    p = Vec(0.2f + random.nextFloat() * 0.6f, 0.3f + random.nextFloat() * (HEIGHT * 0.56f - 0.3f))
                } while (!fits(p) && ++tries < 200)
                placed += p
            }
            val trueFirst = random.nextBoolean()
            return listOf(
                Ball(BallKind.CUE, cue),
                Ball(BallKind.SAYS_TRUE, if (trueFirst) placed[0] else placed[1]),
                Ball(BallKind.SAYS_FALSE, if (trueFirst) placed[1] else placed[0]),
            )
        }
    }
}
