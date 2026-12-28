package io.github.michaelstetefeldt.pfotenwissen.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFFA34A14),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBC9),
    onPrimaryContainer = Color(0xFF351000),
    secondary = Color(0xFF2E6B5E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFB2EFDF),
    onSecondaryContainer = Color(0xFF00201A),
    tertiary = Color(0xFF3F5A9C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDBE1FF),
    onTertiaryContainer = Color(0xFF001849),
    background = Color(0xFFFFF8F4),
    onBackground = Color(0xFF231A15),
    surface = Color(0xFFFFF8F4),
    onSurface = Color(0xFF231A15),
    surfaceVariant = Color(0xFFF4DED4),
    onSurfaceVariant = Color(0xFF52443C),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1EA),
    surfaceContainer = Color(0xFFFCEBE2),
    surfaceContainerHigh = Color(0xFFF6E5DC),
    surfaceContainerHighest = Color(0xFFF0DFD7),
    outline = Color(0xFF85736B),
    outlineVariant = Color(0xFFD8C2B8),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB68F),
    onPrimary = Color(0xFF552000),
    primaryContainer = Color(0xFF7D3300),
    onPrimaryContainer = Color(0xFFFFDBC9),
    secondary = Color(0xFF96D3C3),
    onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF125045),
    onSecondaryContainer = Color(0xFFB2EFDF),
    tertiary = Color(0xFFB4C5FF),
    onTertiary = Color(0xFF0A2A6C),
    tertiaryContainer = Color(0xFF264283),
    onTertiaryContainer = Color(0xFFDBE1FF),
    background = Color(0xFF1A120E),
    onBackground = Color(0xFFF0DFD7),
    surface = Color(0xFF1A120E),
    onSurface = Color(0xFFF0DFD7),
    surfaceVariant = Color(0xFF52443C),
    onSurfaceVariant = Color(0xFFD8C2B8),
    surfaceContainerLowest = Color(0xFF140D09),
    surfaceContainerLow = Color(0xFF231A15),
    surfaceContainer = Color(0xFF271E19),
    surfaceContainerHigh = Color(0xFF322823),
    surfaceContainerHighest = Color(0xFF3D332D),
    outline = Color(0xFFA08D85),
    outlineVariant = Color(0xFF52443C),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

/** Feedback colours. Wrong answers use a warm amber instead of alarm red: mistakes are part of learning. */
@Immutable
data class FeedbackColors(
    val good: Color,
    val onGood: Color,
    val goodContainer: Color,
    val onGoodContainer: Color,
    val almost: Color,
    val onAlmost: Color,
    val almostContainer: Color,
    val onAlmostContainer: Color,
)

private val LightFeedback = FeedbackColors(
    good = Color(0xFF2E7D32),
    onGood = Color(0xFFFFFFFF),
    goodContainer = Color(0xFFCDEFD0),
    onGoodContainer = Color(0xFF0B3D10),
    almost = Color(0xFFA35F00),
    onAlmost = Color(0xFFFFFFFF),
    almostContainer = Color(0xFFFFE2B8),
    onAlmostContainer = Color(0xFF3D2400),
)

private val DarkFeedback = FeedbackColors(
    good = Color(0xFF8BD68F),
    onGood = Color(0xFF003909),
    goodContainer = Color(0xFF1D5221),
    onGoodContainer = Color(0xFFCDEFD0),
    almost = Color(0xFFFFB95C),
    onAlmost = Color(0xFF462A00),
    almostContainer = Color(0xFF643F00),
    onAlmostContainer = Color(0xFFFFE2B8),
)

val LocalFeedbackColors = staticCompositionLocalOf { LightFeedback }

/** Global motion preference (setting "Bewegungen reduzieren" or system animations off). */
val LocalReduceMotion = staticCompositionLocalOf { false }

private val BaseTypography = Typography()

/**
 * Running text: German, so hyphenated by German rules, whatever language the phone is set to. Without it, a word too
 * long for its line (a narrow phone, a large font) is cut anywhere and without a hyphen ("zusammengestell" / "t").
 * Lines are broken for the whole paragraph, which also evens out their ends. Headings, labels, buttons and the tab bar
 * keep their words whole: only the body styles get this.
 */
private fun TextStyle.runningText() = copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph, localeList = LocaleList("de"))

/**
 * Material passes bodyLarge on to all text without a style of its own (LocalTextStyle), and buttons, dialog titles and
 * text fields merge theirs into it. They are no running text and keep simple line breaks without hyphens; while typing,
 * the lines of a text field must not jump either. The text of a dialog is running text: there Material passes on
 * bodyMedium, so a text field in it needs a style of its own.
 */
private val PlainText = TextStyle(hyphens = Hyphens.None, lineBreak = LineBreak.Simple)

private val AppTypography = Typography(
    displaySmall = BaseTypography.displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineMedium = BaseTypography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = BaseTypography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = BaseTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = BaseTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 25.sp).runningText(),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp).runningText(),
    bodySmall = BaseTypography.bodySmall.runningText(),
    labelLarge = BaseTypography.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun PfotenwissenTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalFeedbackColors provides if (darkTheme) DarkFeedback else LightFeedback,
        LocalReduceMotion provides reduceMotion,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
        ) {
            ProvideTextStyle(PlainText, content)
        }
    }
}
