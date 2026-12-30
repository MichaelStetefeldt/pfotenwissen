package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight

/**
 * The colours of the board and of the dog biscuits the numbers stand on. [icings] has one for every step from 2 to 131072.
 * The higher the number, the more it stands out: from pale to deep in the light theme, from dim to bright in the dark one.
 */
internal class TreatsColors private constructor(
    val tray: Color,
    val hollow: Color,
    val rim: Color,
    val edge: Color,
    val icings: List<Color>,
) {
    fun number(icing: Color): Color = if (icing.isBright) Color(0xFF231A15) else Color.White

    /** The little treat above the number is baked, whatever the icing. */
    fun treat(icing: Color): Color = if (icing.isBright) Color(0xFF6B3F1F) else Color(0xFFF0CDA2)

    private val Color.isBright: Boolean get() = luminance() > 0.25f

    companion object {
        fun of(scheme: ColorScheme): TreatsColors = if (scheme.background.luminance() < 0.5f) {
            TreatsColors(
                tray = scheme.surfaceContainerHigh,
                hollow = Color.Black.copy(alpha = 0.3f),
                rim = Color(0xFFA9764A),
                edge = Color(0xFF6E4526),
                icings = listOf(
                    0xFF393A31, 0xFF374E2A, 0xFF1C5F44, 0xFF046A6A, 0xFF127197, 0xFF3F70B8, 0xFF7B95DD, 0xFFAC9CE8, 0xFFD79FE9,
                    0xFFF99CCC, 0xFFFEACAE, 0xFFFFBA99, 0xFFFFCA7A, 0xFFE6DF83, 0xFFBBEFB0, 0xFFABF6EB, 0xFFE6EFFE,
                ).map { Color(it) },
            )
        } else {
            TreatsColors(
                tray = scheme.surfaceContainerHighest,
                hollow = Color.Black.copy(alpha = 0.07f),
                rim = Color(0xFFA26F3A),
                edge = Color(0xFF7A4A26),
                icings = listOf(
                    0xFFEFF3DC, 0xFFCDEBB6, 0xFF99E3B8, 0xFF6FD3CD, 0xFF67BCDD, 0xFF71A4DD, 0xFF486FBA, 0xFF5F54B3, 0xFF703D96,
                    0xFF7B2A6E, 0xFF981B44, 0xFF943B25, 0xFF735017, 0xFF465722, 0xFF16513C, 0xFF034154, 0xFF272546,
                ).map { Color(it) },
            )
        }
    }
}

/** What drawing a number needs and does not have to be built anew for every frame. */
internal class TreatsLook(val colors: TreatsColors, val measurer: TextMeasurer) {
    val treats: List<Path> = TREATS.map { PathParser().parsePathString(it).toPath().apply { fillType = PathFillType.EvenOdd } }
}

/** A number on an iced biscuit with its treat, [side] pixels wide and high. */
internal fun DrawScope.drawBiscuit(look: TreatsLook, number: Int, topLeft: Offset, side: Float) {
    val step = TreatsState.level(number) - 1
    val icing = look.colors.icings[step]
    val corner = CornerRadius(side * 0.2f)
    drawRoundRect(look.colors.edge, topLeft + Offset(0f, side * 0.025f), Size(side, side * 0.975f), corner)
    drawRoundRect(look.colors.rim, topLeft, Size(side, side * 0.97f), corner)
    drawRoundRect(icing, topLeft + Offset(side, side) * 0.05f, Size(side * 0.9f, side * 0.87f), CornerRadius(side * 0.155f))
    withTransform({
        translate(topLeft.x + side * 0.33f, topLeft.y + side * 0.1f)
        val scale = side * 0.34f / TREAT_GRID
        scale(scale, scale, pivot = Offset.Zero)
    }) { drawPath(look.treats[step], look.colors.treat(icing)) }
    // The size follows the biscuit and not the font size of the phone: the number has to fit.
    val style = TextStyle(fontSize = (side * numberSize(number)).toSp(), fontWeight = FontWeight.Bold)
    val text = look.measurer.measure("$number", style, softWrap = false)
    drawText(text, look.colors.number(icing), topLeft + Offset((side - text.size.width) / 2f, side * 0.66f - text.size.height / 2f))
}

/** Font size as a share of the biscuit's side, so that even 131072 stays on the icing. */
internal fun numberSize(number: Int): Float = when (number.toString().length) {
    1, 2 -> 0.46f
    3 -> 0.41f
    4 -> 0.335f
    5 -> 0.27f
    else -> 0.225f
}

private const val TREAT_GRID = 100f

private fun oval(x: Double, y: Double, rx: Double, ry: Double = rx) = "M${x - rx} ${y}a$rx $ry 0 1 1 ${2 * rx} 0a$rx $ry 0 1 1 ${-2 * rx} 0Z"

private val PAW = "M50 52C59 52 68 61 66 69C64 76 56 72 50 72C44 72 36 76 34 69C32 61 41 52 50 52Z" +
    oval(31.0, 45.0, 6.0, 8.0) + oval(42.5, 33.0, 6.0, 8.5) + oval(57.5, 33.0, 6.0, 8.5) + oval(69.0, 45.0, 6.0, 8.0)

private const val SMALL_BONE = "M42 70.3C41.6 64 33.2 64 33.2 69.9C33.2 72 34.5 73.7 36.1 74.5C34.5 75.3 33.2 77 33.2 79.1" +
    "C33.2 85 41.6 85 42 78.7L58 78.7C58.4 85 66.8 85 66.8 79.1C66.8 77 65.5 75.3 63.9 74.5C65.5 73.7 66.8 72 66.8 69.9C66.8 64 58.4 64 58 70.3Z"

/**
 * What dogs like, one for every step from 2 to 131072. Outlines on a grid of 100 x 100; where they overlap, the icing
 * shows through.
 */
internal val TREATS: List<String> = listOf(
    // Bone
    "M27.3 51.7C18 38.8 0 50 7.9 62.6C10.7 67.1 15.6 69 20.3 68.5C17.9 72.6 17.4 77.9 20.2 82.4C28.1 94.9 46.1 83.7 38.5 69.7" +
        "L72.7 48.3C82 61.2 100 50 92.1 37.4C89.3 32.9 84.4 31 79.7 31.5C82.1 27.4 82.6 22.1 79.8 17.6C71.9 5.1 53.9 16.3 61.5 30.3Z",
    // Biscuit
    oval(50.0, 50.0, 42.0) + PAW,
    // Carrot
    "M66 38C76 48 72 58 60 66L19 91C13 95 5 87 9 81L34 41C42 28 56 28 66 38ZM44 44L54 54L51 57L41 48ZM32 61L42 70L38 73L29 65Z " +
        "M62 31C56 21 58 11 65 5C71 12 72 20 69 28C74 19 82 14 92 15C92 25 85 32 76 33C84 32 90 34 95 40C86 46 76 45 70 39Z",
    // Apple
    "M50 36C38 26 13 30 13 56C13 76 30 94 42 92C47 91 47 90 50 90C53 90 53 91 58 92C70 94 87 76 87 56C87 30 62 26 50 36Z " +
        "M24 57C24 48 29 43 36 41C40 40 42 45 38 47C33 49 31 53 31 58C31 63 24 63 24 57Z " +
        "M47 30C47 22 44 16 38 11L44 6C51 12 53 20 53 30ZM58 25C58 13 68 5 82 7C82 20 71 28 58 25Z",
    // Cheese
    "M7 50L64 17C80 17 92 29 93 44L93 50Z" + oval(66.0, 35.0, 6.5) +
        "M7 56L93 56L93 80C93 83 91 85 88 85L12 85C9 85 7 83 7 80Z" + oval(28.0, 70.0, 7.5) + oval(54.0, 72.0, 5.0) + oval(76.0, 69.0, 6.5),
    // Sausage
    "M30 90.8A106 106 0 0 0 93.5 37.6A14.2 14.2 0 0 0 90.7 20.9L97 15L84.4 8.6L83.3 17.1A14.2 14.2 0 0 0 68.2 24.7" +
        "A77.7 77.7 0 0 1 21.7 63.7A14.2 14.2 0 0 0 11.6 77.2L3 76.8L7.2 90.4L14.1 85.2A14.2 14.2 0 0 0 30 90.8Z " +
        "M32.1 84.2L38.5 81.7L43.4 59.9L38.5 62.8ZM54.4 73.1L60 69.1L59.4 46.8L55.3 50.8ZM73.3 56.8L77.8 51.6L71.7 30.2L68.7 35Z",
    // Fish
    "M6 51C18 28 50 24 69 44L88 28C92 25 96 28 94 33C90 44 90 58 94 69C96 74 92 77 88 74L69 58C50 78 18 74 6 51Z" +
        oval(28.0, 46.0, 5.0) + "M44 36C52 45 52 57 44 66L49 67C58 57 58 45 49 35Z",
    // Egg, with a crack: cut open, it would look like an avocado, which is poisonous for dogs
    "M50 5C65.3 5 78.3 23.1 83.5 41.5L68 52.5L50 36.5L32 52.5L16.5 41.5C21.7 23.1 34.7 5 50 5Z " +
        "M85.7 52.5C85.9 54.4 86 56.2 86 58C86 80 70 95 50 95C30 95 14 80 14 58C14 56.2 14.1 54.4 14.3 52.5L32 63.5L50 47.5L68 63.5Z",
    // Banana
    "M20 10L31 7C33 19 36 29 44 40C55 55 71 62 90 62C95 62 96 68 92 72C78 87 50 88 32 68C18 52 15 30 20 10Z " +
        "M29 32C32 54 50 74 78 73C56 70 40 56 29 32Z",
    // Pumpkin
    "M50 30C60 30 64 44 64 59C64 76 60 89 50 89C40 89 36 76 36 59C36 44 40 30 50 30Z " +
        "M38 31C21 25 6 38 6 59C6 79 20 92 38 88C27 77 27 42 38 31ZM62 31C79 25 94 38 94 59C94 79 80 92 62 88C73 77 73 42 62 31Z " +
        "M45 25C45 18 42 13 36 9L45 4C53 9 56 17 55 25Z",
    // Full bowl
    "M17 50L83 50C86 50 88 52 89 55L97 85C98 89 96 92 92 92L8 92C4 92 2 89 3 85L11 55C12 52 14 50 17 50Z" + SMALL_BONE +
        listOf(22.0 to 38.0, 40.7 to 38.0, 59.3 to 38.0, 78.0 to 38.0, 31.4 to 21.0, 50.0 to 21.0, 68.6 to 21.0)
            .joinToString("") { (x, y) -> oval(x, y, 8.4) },
    // Strawberry
    "M50 34C66 25 90 31 87 53C84 75 62 93 50 95C38 93 16 75 13 53C10 31 34 25 50 34Z" +
        listOf(30.0 to 48.0, 50.0 to 50.0, 70.0 to 48.0, 40.0 to 64.0, 60.0 to 64.0, 50.0 to 79.0)
            .joinToString("") { (x, y) -> oval(x, y, 3.0, 4.2) } +
        "M50 29L41 25L29 27L37 16L46 15L44 4L56 4L54 15L63 16L71 27L59 25Z",
    // Slice of melon
    "M50 6L89 71C66 83 34 83 11 71Z" +
        listOf(50.0 to 38.0, 39.0 to 56.0, 61.0 to 56.0, 50.0 to 68.0).joinToString("") { (x, y) -> oval(x, y, 3.2, 4.6) } +
        "M8 77C34 90 66 90 92 77L95 84C68 99 32 99 5 84Z",
    // Pear
    "M50 22C62 22 64 33 68 43C72 53 85 58 85 73C85 88 68 95 50 95C32 95 15 88 15 73C15 58 28 53 32 43C36 33 38 22 50 22Z " +
        "M26 72C26 64 31 60 36 57C40 55 43 59 40 62C35 66 33 69 33 74C33 79 26 78 26 72Z " +
        "M47 17C47 11 50 6 55 3L60 8C56 10 53 13 53 17ZM60 16C65 6 77 4 87 9C81 20 69 22 60 16Z",
    // Blueberries
    oval(50.0, 28.0, 21.0) + "M50 17L52.9 24L60.5 24.6L54.8 29.5L56.5 36.9L50 33L43.5 36.9L45.2 29.5L39.5 24.6L47.1 24Z" +
        oval(27.5, 68.0, 21.0) + "M27.5 57L30.4 64L38 64.6L32.3 69.5L34 76.9L27.5 73L21 76.9L22.7 69.5L17 64.6L24.6 64Z" +
        oval(72.5, 68.0, 21.0) + "M72.5 57L75.4 64L83 64.6L77.3 69.5L79 76.9L72.5 73L66 76.9L67.7 69.5L62 64.6L69.6 64Z",
    // Bag of treats
    "M38 37L62 37C75 46 91 59 91 77C91 90 81 95 67 95L33 95C19 95 9 90 9 77C9 59 25 46 38 37Z" + SMALL_BONE +
        "M36 31C35 22 30 15 23 9C31 11 37 9 42 4C46 8 54 8 58 4C63 9 69 11 77 9C70 15 65 22 64 31Z",
    // Heart
    "M50 93C20 74 6 55 6 36C6 19 19 8 32 8C41 8 47 12 50 19C53 12 59 8 68 8C81 8 94 19 94 36C94 55 80 74 50 93Z" + PAW,
)
