package io.github.michaelstetefeldt.pfotenwissen

import android.app.Application
import android.content.Context
import io.github.michaelstetefeldt.pfotenwissen.data.content.AndroidBundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.content.HttpContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdate
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdateRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentNews
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ExerciseRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.GameRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.RelaxRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** Manual dependency container: the app is small enough not to need a DI framework. */
class AppContainer(
    context: Context,
    val clock: AppClock = AppClock.System,
    val database: AppDatabase = AppDatabase.build(context),
    fetcher: ContentFetcher = HttpContentFetcher("Pfotenwissen/${BuildConfig.VERSION_NAME} (Android)"),
    bundled: BundledAssets = AndroidBundledAssets(context.assets),
    indexUrl: String = BuildConfig.CONTENT_INDEX_URL,
    /** The installed version and the repository its releases come from; tests pass their own. */
    appVersion: String = BuildConfig.VERSION_NAME,
    projectUrl: String = BuildConfig.PROJECT_URL,
) {
    val appContext: Context = context.applicationContext
    val settings = SettingsRepository(context)
    val quiz = QuizRepository(database, clock)
    val games = GameRepository(database, quiz, clock)
    val relax = RelaxRepository(context)
    val articles = ArticleRepository(database, clock)
    val exercises = ExerciseRepository(database, clock, officialIndexUrl = indexUrl)
    val comments = CommentRepository(database, clock)
    val content = ContentRepository(
        db = database,
        settings = settings,
        fetcher = fetcher,
        bundled = bundled,
        defaultIndexUrl = indexUrl,
        bundledContentKey = BuildConfig.BUNDLED_CONTENT_KEY,
        clock = clock,
    )
    val appUpdates = AppUpdateRepository(settings, fetcher, projectUrl, appVersion, clock)

    /** For work that must outlive a single screen (e.g. the silent update check). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val startupCheckLaunched = AtomicBoolean(false)

    /** While the checks at start run: the app version the start page knew before them; otherwise null. */
    private val startupCheck = MutableStateFlow<StartupCheck?>(null)

    private class StartupCheck(val knownUpdate: AppUpdate?)

    /**
     * The new app version and the new content the start page announces. Both can turn up a moment after the start,
     * with the checks of [launchStartupUpdateCheck], which run side by side and end in any order. Until both are done
     * the start page keeps what it knew before; then both notes appear at once, and neither is pushed down under a
     * finger by the other one appearing above it.
     */
    val startPageNews: Flow<Pair<AppUpdate?, List<ContentNews>>> =
        combine(appUpdates.update, content.news, startupCheck, settings.settings) { update, news, check, s ->
            if (check == null) {
                update to news
            } else {
                // "Später" still works meanwhile.
                check.knownUpdate?.takeIf { it.version != s.dismissedAppVersion } to emptyList()
            }
        }.distinctUntilChanged()

    /** Silent daily look for new packs and a new app version, at most once per app process. */
    fun launchStartupUpdateCheck() {
        if (startupCheckLaunched.compareAndSet(false, true)) {
            startupCheck.value = StartupCheck(appUpdates.updateFor(settings.current))
            appScope.launch {
                try {
                    coroutineScope {
                        launch { content.autoCheckIfDue() }
                        launch { appUpdates.checkIfDue() }
                    }
                } finally {
                    startupCheck.value = null
                }
            }
        }
    }

    /** "Nach Updates suchen" also asks for a new app version - silently, and to the end even if the library is left. */
    fun launchAppUpdateCheck() {
        appScope.launch { appUpdates.check() }
    }
}

class PfotenwissenApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    /** Tests can swap in a container with fakes. */
    fun replaceContainer(newContainer: AppContainer) {
        container = newContainer
    }
}
