package io.github.michaelstetefeldt.pfotenwissen.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.core.learn.WeeklyGoal
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import kotlin.math.min

/**
 * The bar at the top of a screen. [emoji] stands before the title ("🧱 Klötzchen-Regen") as decoration, as in
 * ActionCard: TalkBack reads the title alone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(title: String, onBack: (() -> Unit)? = null, emoji: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        // Long chapter names ("Stress, Angst & Wohlbefinden") would otherwise wrap and lose their second line without
        // any sign: first a smaller font, then an ellipsis.
        title = {
            val style = LocalTextStyle.current
            // 16 dp, also with a large system font: "Vorsicht, Häufchen!" then stays whole. A tiny one must not turn that around.
            val smallest = with(LocalDensity.current) { min(16f, 16.dp.toSp().value).sp }
            BasicText(
                if (emoji == null) title else "$emoji $title",
                modifier = if (emoji == null) {
                    Modifier.semantics { heading() }
                } else {
                    Modifier.clearAndSetSemantics {
                        text = AnnotatedString(title)
                        heading()
                    }
                },
                style = style.copy(color = LocalContentColor.current),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = smallest, maxFontSize = style.fontSize),
            )
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Zurück")
                }
            }
        },
        actions = actions,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 8.dp).semantics { heading() },
    )
}

/** Large tappable card: big touch target, emoji as a visual anchor, one short line of context. */
@Composable
fun ActionCard(
    emoji: String,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = if (highlighted) {
        CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    } else {
        CardDefaults.elevatedCardColors()
    }
    ElevatedCard(onClick = onClick, enabled = enabled, colors = colors, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Decoration, as in InfoNote: TalkBack hears the title and the line below, not "Volltreffer" first.
            Text(emoji, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.clearAndSetSemantics {})
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (trailing != null) {
                Box(Modifier.padding(start = 8.dp)) { trailing() }
            }
        }
    }
}

private val WEEKDAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

/**
 * Weekly goal instead of a daily streak: a missed day breaks nothing, which keeps motivation stable
 * (all-or-nothing streaks tend to end in "now it's ruined anyway").
 */
@Composable
fun WeekGoalCard(week: WeeklyGoal.Week, today: Long, modifier: Modifier = Modifier) {
    val feedback = LocalFeedbackColors.current
    val todayIndex = (today - week.startDay).toInt()
    val todayDone = todayIndex in week.activeWeekdays
    val missing = (week.goal - week.activeCount).coerceAtLeast(0)
    val message = when {
        week.reached -> "Wochenziel erreicht! 🎉 Alles, was jetzt kommt, ist Bonus."
        todayDone && WeeklyGoal.stillPossible(week, today) -> "Heute zählt schon ✓ – noch ${dayWord(missing)} diese Woche."
        // Only promise days that this week still has.
        todayDone -> "Heute zählt schon ✓ – jeder Tag hilft. Montag geht es frisch los."
        WeeklyGoal.stillPossible(week, today) -> "Noch ${dayWord(missing)} bis zum Ziel. Heute zählt ab 5 Fragen oder 1 Lernspiel."
        else -> "Diese Woche wird es knapp – jeder Tag zählt trotzdem. Montag geht es frisch los."
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Wochenziel", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${week.activeCount} von ${week.goal} Tagen", style = MaterialTheme.typography.titleMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                WEEKDAYS.forEachIndexed { i, label ->
                    val active = i in week.activeWeekdays
                    val isToday = i == todayIndex
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .background(
                                    if (active) feedback.good else MaterialTheme.colorScheme.surfaceContainerLowest,
                                    CircleShape,
                                )
                                .then(
                                    if (isToday) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier,
                                )
                                .semantics {
                                    contentDescription = label + (if (active) ": geschafft" else ": offen") + (if (isToday) ", heute" else "")
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (active) Text("✓", color = feedback.onGood, style = MaterialTheme.typography.titleSmall)
                        }
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun dayWord(n: Int) = if (n == 1) "1 Tag" else "$n Tage"

/** Progress of a chapter: safe share (box 3+) strong, answered share light. */
@Composable
fun CategoryProgress(title: String, safe: Int, answered: Int, total: Int, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val practised = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val secure = MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("$safe / $total sicher", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // One bar, two levels: light = already practised, dark = secure (box 3 or higher).
        // Drawn by hand so the empty track stays visible on every card colour.
        Canvas(Modifier.fillMaxWidth().height(6.dp)) {
            val radius = CornerRadius(size.height / 2, size.height / 2)
            drawRoundRect(track, cornerRadius = radius)
            fun segment(count: Int, color: Color) {
                if (total <= 0 || count <= 0) return
                val width = (size.width * count.coerceAtMost(total) / total).coerceAtLeast(size.height)
                drawRoundRect(color, size = Size(width, size.height), cornerRadius = radius)
            }
            segment(answered, practised)
            segment(safe, secure)
        }
    }
}

/** A calm note with an optional short [title]; [action] (for example a button) goes below the text. */
@Composable
fun InfoNote(
    text: String,
    modifier: Modifier = Modifier,
    emoji: String = "💡",
    title: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(14.dp)) {
            // Decoration: TalkBack starts with the title or text, not with "Mobiltelefon mit Pfeil".
            Text(emoji, style = MaterialTheme.typography.titleMedium, modifier = Modifier.clearAndSetSemantics {})
            Column(Modifier.padding(start = 10.dp)) {
                if (title != null) Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Text(text, style = MaterialTheme.typography.bodyMedium)
                if (action != null) action()
            }
        }
    }
}

@Composable
fun EmptyState(
    emoji: String,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Decoration, as in InfoNote: TalkBack starts with the title, not with "Pfotenabdrücke".
        Text(emoji, style = MaterialTheme.typography.displaySmall, modifier = Modifier.clearAndSetSemantics {})
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        if (action != null) action()
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Small horizontal spacer helper for rows of text. */
@Composable
fun Gap(width: Int = 8) {
    Box(Modifier.width(width.dp))
}
