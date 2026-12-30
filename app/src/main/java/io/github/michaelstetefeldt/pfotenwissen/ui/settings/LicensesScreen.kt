package io.github.michaelstetefeldt.pfotenwissen.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** THIRD_PARTY_NOTICES.md of the repository, copied into the app by the build (see app/build.gradle.kts). */
const val NOTICES_ASSET = "licenses/THIRD_PARTY_NOTICES.md"

/** A heading ([level] 1 to 3) or a paragraph ([level] 0). */
data class NoticeBlock(val text: String, val level: Int)

/**
 * The few Markdown marks the notices use: headings, and blank lines between paragraphs. The licence texts are wrapped
 * at 80 columns, so the lines of a paragraph are joined; list items stay on lines of their own.
 */
fun parseNotices(text: String): List<NoticeBlock> {
    val blocks = mutableListOf<NoticeBlock>()
    val paragraph = StringBuilder()
    fun flush() {
        if (paragraph.isNotEmpty()) blocks += NoticeBlock(paragraph.toString(), 0)
        paragraph.clear()
    }
    text.lineSequence().map { it.trim() }.forEach { line ->
        when {
            line.isEmpty() || line.startsWith("```") -> flush()
            line.startsWith("#") -> {
                flush()
                val marks = line.takeWhile { it == '#' }.length
                blocks += NoticeBlock(line.drop(marks).trim(), marks.coerceAtMost(3))
            }
            else -> {
                if (paragraph.isNotEmpty()) paragraph.append(if (line.startsWith("- ")) '\n' else ' ')
                paragraph.append(if (line.startsWith("- ")) "• " + line.drop(2) else line)
            }
        }
    }
    flush()
    return blocks
}

@Composable
fun LicensesRoute(onBack: () -> Unit) {
    val assets = LocalContext.current.assets
    val blocks by produceState<List<NoticeBlock>?>(null, assets) {
        value = withContext(Dispatchers.IO) { parseNotices(assets.open(NOTICES_ASSET).bufferedReader().use { it.readText() }) }
    }
    LicensesScreen(blocks, onBack)
}

/** "Lizenztexte": the notices of other people's work in the app, complete and offline, as their licences ask for. */
@Composable
fun LicensesScreen(blocks: List<NoticeBlock>?, onBack: () -> Unit) {
    Scaffold(topBar = { AppTopBar("Lizenztexte", onBack = onBack) }) { padding ->
        if (blocks == null) {
            LoadingBox(Modifier.padding(padding))
            return@Scaffold
        }
        SelectionContainer(Modifier.padding(padding)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(blocks) { block ->
                    if (block.level == 0) {
                        // Mostly English: the app's German hyphenation would break it in the wrong places.
                        Text(block.text, style = MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.None))
                    } else {
                        Text(
                            block.text,
                            style = when (block.level) {
                                1 -> MaterialTheme.typography.headlineSmall
                                2 -> MaterialTheme.typography.titleLarge
                                else -> MaterialTheme.typography.titleMedium
                            },
                            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                        )
                    }
                }
            }
        }
    }
}
