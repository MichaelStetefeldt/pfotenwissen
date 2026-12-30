package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

/**
 * One way a dog can look, from the front and in a box of 100 by 100. Ears and fur always differ together, so that nobody
 * has to tell the dogs apart by colour. Built once: the paths are drawn often.
 */
internal class DogLook(
    /** For TalkBack, as in "Hund 3, grau mit Stehohren". */
    val words: String,
    /** The parts the outline runs around. */
    silhouette: List<Path>,
    private val fur: List<Patch>,
    private val leftEye: Eye,
    private val rightEye: Eye = Eye(100 - leftEye.x, leftEye.y, leftEye.onDark),
    private val nose: Float,
) {
    class Patch(val path: Path, val color: Color, val line: Boolean = false)

    /** On dark fur an eye needs a light iris, or it would disappear. */
    class Eye(val x: Float, val y: Float, val onDark: Boolean = false)

    private val outline = Path().apply { silhouette.forEach { addPath(it) } }

    /** Fills the area. [happy]: eyes shut, tongue out. The light [rim] makes a dark dog stand out against a dark meadow. */
    fun DrawScope.draw(happy: Boolean, rim: Color) = scale(size.minDimension / 100, pivot = Offset.Zero) {
        drawPath(outline, rim, style = RIM)
        drawPath(outline, INK, style = OUTLINE)
        fur.forEach { if (it.line) drawPath(it.path, it.color, style = HAIR) else drawPath(it.path, it.color) }
        for (eye in listOf(leftEye, rightEye)) translate(eye.x, eye.y) { drawEye(eye.onDark, happy) }
        translate(50f, nose) {
            drawPath(NOSE, BLACK)
            if (happy) {
                drawPath(OPEN_MOUTH, THROAT)
                drawPath(TONGUE, PINK)
            } else {
                drawPath(MOUTH, BLACK, style = LIP)
            }
        }
    }

    private fun DrawScope.drawEye(onDark: Boolean, happy: Boolean) {
        if (happy) {
            drawPath(SHUT_EYE, if (onDark) WHITE else INK, style = LID)
        } else {
            if (onDark) drawCircle(AMBER, radius = 7f, center = Offset.Zero)
            drawCircle(BLACK, radius = if (onDark) 4.6f else 5.6f, center = Offset.Zero)
            drawCircle(Color.White, radius = 1.8f, center = Offset(1.8f, -1.8f))
        }
    }

    companion object {
        private val INK = Color(0xFF33261F)
        private val BLACK = Color(0xFF1E1613)
        private val WHITE = Color(0xFFFFFDF9)
        private val ROSE = Color(0xFFF0C9BE)
        private val AMBER = Color(0xFFD9A45B)
        private val PINK = Color(0xFFF08A8A)
        private val THROAT = Color(0xFF7A2E2E)

        private val RIM = Stroke(10f, join = StrokeJoin.Round)
        private val OUTLINE = Stroke(5f, join = StrokeJoin.Round)
        private val HAIR = Stroke(2.4f, cap = StrokeCap.Round)
        private val LID = Stroke(4f, cap = StrokeCap.Round)
        private val LIP = Stroke(2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Around the middle of the eye and of the nose.
        private val SHUT_EYE = path("M-6,2 Q0,-8 6,2")
        private val NOSE = path("M-7,-3 Q0,-7 7,-3 Q5,5 0,5 Q-5,5 -7,-3 Z")
        private val MOUTH = path("M0,5 L0,9 M-9,10 Q-4,15 0,9 Q4,15 9,10")
        private val OPEN_MOUTH = path("M-11,8 Q0,13 11,8 Q9,21 0,21 Q-9,21 -11,8 Z")
        private val TONGUE = path("M-6,14 Q0,12 6,14 Q6,24 0,24 Q-6,24 -6,14 Z")

        /** In this order around the circle at the start, so that neighbours never look alike. */
        val all: List<DogLook> = listOf(husky(), beagle(), poodle(), terrier(), schnauzer(), corgi())

        fun of(dog: Int): DogLook = all[dog % all.size]

        private fun husky(): DogLook {
            val ear = path("M17,52 L18,13 Q19,5 26,10 L48,28 Z")
            val inner = path("M24,37 L25,18 L38,29 Z")
            val head = path("M50,20 C70,20 85,33 85,54 C85,78 69,93 50,93 C31,93 15,78 15,54 C15,33 30,20 50,20 Z")
            val mask = path("M50,50 C54,40 70,38 76,50 C81,72 66,93 50,93 C34,93 19,72 24,50 C30,38 46,40 50,50 Z")
            return DogLook(
                words = "grau mit Stehohren",
                silhouette = both(ear) + head,
                fur = both(ear).of(Color(0xFF6F7C89)) + both(inner).of(ROSE) + head.of(Color(0xFF8D99A5)) + mask.of(Color(0xFFF3F5F6)),
                leftEye = Eye(35.5f, 53f),
                nose = 67f,
            )
        }

        private fun beagle(): DogLook {
            val head = path("M50,12 C70,12 82,27 82,50 C82,77 67,92 50,92 C33,92 18,77 18,50 C18,27 30,12 50,12 Z")
            val ear = path("M30,16 C16,11 5,24 5,46 C5,64 11,77 20,76 C29,75 31,58 32,44 C33,32 36,21 30,16 Z")
            val muzzle = path("M50,53 C63,53 72,62 72,72 C72,84 62,90 50,90 C38,90 28,84 28,72 C28,62 37,53 50,53 Z")
            return DogLook(
                words = "braun mit Schlappohren",
                silhouette = both(ear) + head,
                fur = head.of(Color(0xFFA86B3F)) + muzzle.of(Color(0xFFE6C49F)) + both(ear).of(Color(0xFF6B3F22)),
                leftEye = Eye(39f, 46f),
                nose = 63f,
            )
        }

        private fun poodle(): DogLook {
            val head = path("M50,22 C68,22 78,36 78,55 C78,78 65,93 50,93 C35,93 22,78 22,55 C22,36 32,22 50,22 Z")
            val curls = listOf(circle(50f, 19f, 14f)) +
                listOf(circle(33f, 25f, 13f), circle(21f, 41f, 12f), circle(17f, 57f, 12f), circle(22f, 71f, 11f)).flatMap(::both)
            val swirls = both(path("M27,28 A5,5 0 1,1 34,31 M14,43 A5,5 0 1,1 21,46 M12,59 A5,5 0 1,1 19,62")) + path("M45,21 A6,6 0 1,1 53,24")
            return DogLook(
                words = "weiß mit Locken",
                silhouette = curls + head,
                fur = head.of(Color(0xFFFFFBF4)) + curls.of(Color(0xFFEFE4D2)) + swirls.map { Patch(it, Color(0xFFB9A78C), line = true) },
                leftEye = Eye(39f, 53f),
                nose = 68f,
            )
        }

        private fun terrier(): DogLook {
            val dark = Color(0xFF3D3431)
            val upright = path("M17,48 C14,30 16,13 22,7 C32,9 42,18 47,27 Z")
            val inner = path("M23,34 C22,25 23,18 25,15 C31,17 36,21 39,25 Z")
            val folded = path("M55,24 C62,11 78,7 87,15 C95,23 96,38 91,48 C83,46 76,38 72,30 Z")
            val head = path("M50,20 C70,20 85,33 85,54 C85,78 69,93 50,93 C31,93 15,78 15,54 C15,33 30,20 50,20 Z")
            val patch = path("M56,20.4 C72,21 85,34 85,54 C84,64 76,69 68,67 C56,65 52,54 53,44 C54,36 52,28 56,20.4 Z")
            val spots = listOf(circle(29f, 78f, 4.6f), circle(23f, 68f, 2.8f))
            return DogLook(
                words = "gefleckt mit einem Kippohr",
                silhouette = listOf(upright, folded, head),
                fur = upright.of(WHITE) + inner.of(ROSE) + head.of(WHITE) + (spots + patch + folded).of(dark),
                leftEye = Eye(35f, 53f),
                rightEye = Eye(65f, 53f, onDark = true),
                nose = 67f,
            )
        }

        private fun schnauzer(): DogLook {
            val grey = Color(0xFFD6D1CB)
            val head = path("M50,16 C67,16 81,22 83,41 C85,62 79,80 70,88 C62,95 38,95 30,88 C21,80 15,62 17,41 C19,22 33,16 50,16 Z")
            val ear = path("M12,19 C20,6 37,6 46,16 C42,25 34,35 24,40 C17,36 11,28 12,19 Z")
            val beard = path("M50,56 C60,50 74,54 81,62 C82,78 70,95 50,95 C30,95 18,78 19,62 C26,54 40,50 50,56 Z")
            val brow = path("M26,45 C28,35 39,33 47,41 C40,41 33,42 26,45 Z")
            return DogLook(
                words = "schwarz mit hellem Bart",
                silhouette = both(ear) + head + beard,
                fur = head.of(Color(0xFF4A4445)) + beard.of(grey) + both(ear).of(Color(0xFF2C2728)) + both(brow).of(grey),
                leftEye = Eye(37f, 50f, onDark = true),
                nose = 67f,
            )
        }

        private fun corgi(): DogLook {
            val ear = path("M20,48 C9,38 5,18 14,8 C26,4 40,16 45,30 Z")
            val inner = path("M23,38 C16,30 13,20 17,14 C26,14 34,22 37,31 Z")
            val head = path("M50,24 C70,24 84,36 84,56 C84,79 69,93 50,93 C31,93 16,79 16,56 C16,36 30,24 50,24 Z")
            val blaze = path(
                "M50,24 C55,24 57,34 57,44 C58,54 76,56 76,72 C76,86 63,93 50,93 C37,93 24,86 24,72 C24,56 42,54 43,44 C43,34 45,24 50,24 Z",
            )
            return DogLook(
                words = "rotblond mit großen Ohren",
                silhouette = both(ear) + head,
                fur = both(ear).of(Color(0xFFD9822F)) + both(inner).of(Color(0xFFF6D3BE)) + head.of(Color(0xFFE59A46)) + blaze.of(Color(0xFFFFF6E9)),
                leftEye = Eye(33f, 53f),
                nose = 68f,
            )
        }

        private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

        private fun circle(x: Float, y: Float, radius: Float) = Path().apply { addOval(Rect(Offset(x, y), radius)) }

        /** The left one and its mirror image. */
        private fun both(left: Path): List<Path> {
            val right = Path().apply {
                addPath(left)
                transform(Matrix().apply { translate(x = 100f); scale(x = -1f) })
            }
            return listOf(left, right)
        }

        private fun Path.of(color: Color) = listOf(Patch(this, color))

        private fun List<Path>.of(color: Color) = map { Patch(it, color) }
    }
}
