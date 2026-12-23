package io.github.michaelstetefeldt.pfotenwissen

import android.app.Application
import android.content.Context
import io.github.michaelstetefeldt.pfotenwissen.data.content.AndroidBundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.content.HttpContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.GameRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
) {
    val appContext: Context = context.applicationContext
    val settings = SettingsRepository(context)
    val quiz = QuizRepository(database, clock)
    val games = GameRepository(database, quiz, clock)
    val articles = ArticleRepository(database, clock)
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

    /** For work that must outlive a single screen (e.g. the silent update check). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val startupCheckLaunched = AtomicBoolean(false)

    /** Silent daily look for new packs, at most once per app process. */
    fun launchStartupUpdateCheck() {
        if (startupCheckLaunched.compareAndSet(false, true)) {
            appScope.launch { content.autoCheckIfDue() }
        }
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
