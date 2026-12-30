package io.github.michaelstetefeldt.pfotenwissen.ui

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGames
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GameSection
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GamesScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.games.GamesUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxCardState
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostState
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.LicensesScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.NOTICES_ASSET
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.parseNotices
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The frame around the games "Zum Abschalten"; each game has a screenshot test of its own next to its logic tests. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class RelaxScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val leashes = RelaxGames.byId("leinensalat")!!

    private fun host(name: String, state: RelaxHostState) = compose.shot(name) {
        RelaxHostScreen(leashes, state, GameSettings(reduceMotion = false, haptics = false), {}, noop, noop, noop)
    }

    @Test
    fun list() = compose.shot("34_spiele_abschalten") {
        val lines = mapOf("patience" to "Aufgegangen: 3", "leckerli2048" to "Bestwert: 5432 Punkte")
        GamesScreen(
            GamesUiState(loading = false, relax = RelaxGames.all.map { RelaxCardState(it, lines[it.id], started = it.id == "patience") }),
            GameSection.RELAX, {}, {}, {}, noop,
        )
    }

    @Test
    fun startPage() = host(
        "35_abschalten_start",
        RelaxHostState.Intro(leashes.variants.first(), started = false, startedVariant = null, known = false, recordLine = null),
    )

    @Test
    fun goingOn() = host(
        "35_abschalten_weiterspielen",
        RelaxHostState.Intro(leashes.variants[1], started = true, startedVariant = leashes.variants[1], known = true, recordLine = "Entwirrt: 7"),
    )

    @Test
    fun result() = host(
        "35_abschalten_ergebnis",
        RelaxHostState.Result(RelaxOutcome("Alle Leinen sind frei!", solved = true, detail = "Mit 24 Zügen"), newBest = false, recordLine = "Entwirrt: 8"),
    )

    @Test
    fun licences() = compose.shot("41_lizenztexte") {
        val text = ApplicationProvider.getApplicationContext<Context>().assets.open(NOTICES_ASSET).bufferedReader().use { it.readText() }
        LicensesScreen(parseNotices(text), noop)
    }
}
