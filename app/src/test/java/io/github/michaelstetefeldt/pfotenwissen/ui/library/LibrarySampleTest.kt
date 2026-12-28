package io.github.michaelstetefeldt.pfotenwissen.ui.library

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState
import io.github.michaelstetefeldt.pfotenwissen.ui.SampleData
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The library as the README shows it (17_bibliothek, same sample data): the installed pack names its exercises. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class LibrarySampleTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theSamplePackNamesItsExercises() {
        compose.setContent {
            PfotenwissenTheme {
                LibraryScreen(
                    state = LibraryUiState(
                        loading = false,
                        groups = listOf(TopicGroup(SampleData.topic, listOf(InstalledPack(SampleData.pack, removable = false)))),
                        selectedTopic = SampleData.topic.id,
                        update = UpdateState.Done(listOf(SampleData.offer), emptyList(), 0),
                        sources = listOf(SampleData.source),
                        lastCheck = 1_766_570_400_000,
                    ),
                    message = null,
                    onMessageShown = {},
                    onCheck = {},
                    onInstall = {},
                    onUninstall = {},
                    onImportFile = {},
                    onSelectTopic = {},
                    onAddSource = {},
                    onRemoveSource = {},
                    onToggleSource = { _, _ -> },
                    onSettings = {},
                )
            }
        }
        compose.onNodeWithText("Version 1 · 240 Fragen · 280 Spielinhalte · 13 Übungen · mitgeliefert").assertIsDisplayed()
    }
}
