package io.github.michaelstetefeldt.pfotenwissen.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Updating the app must never cost learning progress: version 1 (the first beta) to version 2
 * (articles and comments) runs against the exported schema files and checks the data afterwards.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private val name = "migration-test.db"

    @Test
    fun progressAndResultsSurviveTheUpdateToVersion2() {
        helper.createDatabase(name, 1).use { db ->
            db.execSQL(
                "INSERT INTO progress (questionId, box, dueDay, seen, correctCount, wrongCount, lastAnswered) " +
                    "VALUES ('hund-leine-mc-001', 3, 20000, 4, 3, 1, 123)",
            )
            db.execSQL(
                "INSERT INTO packs (id, topicId, title, description, version, origin, sourceUrl, installedAt, questionCount, gameItemCount) " +
                    "VALUES ('hundeerziehung-grundwissen', 'hundeerziehung', 'Grundwissen', '', 1, 'BUNDLED', NULL, 1, 241, 239)",
            )
            db.execSQL("INSERT INTO game_results (gameId, playedAt, score, maxScore, durationMs) VALUES ('blitz', 1, 7, 10, 1000)")
            db.execSQL("INSERT INTO activity_days (epochDay, questions, correctCount, games) VALUES (20000, 5, 4, 1)")
        }

        helper.runMigrationsAndValidate(name, 2, true).use { db ->
            db.query("SELECT box, seen, correctCount FROM progress WHERE questionId = 'hund-leine-mc-001'").use { c ->
                assertTrue(c.moveToFirst(), "progress row is still there")
                assertEquals(3, c.getInt(0))
                assertEquals(4, c.getInt(1))
                assertEquals(3, c.getInt(2))
            }
            db.query("SELECT questionCount, articleCount FROM packs").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(241, c.getInt(0))
                assertEquals(0, c.getInt(1), "new column starts at 0 until the pack is updated")
            }
            db.query("SELECT COUNT(*) FROM game_results").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
            db.query("SELECT COUNT(*) FROM activity_days").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
            db.query("SELECT COUNT(*) FROM comments").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        }

        // Room itself opens the migrated file without complaining about the schema.
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val room = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            val progress = runBlocking { room.progressDao().get("hund-leine-mc-001") }
            assertEquals(3, progress?.box)
        } finally {
            room.close()
        }
    }
}
