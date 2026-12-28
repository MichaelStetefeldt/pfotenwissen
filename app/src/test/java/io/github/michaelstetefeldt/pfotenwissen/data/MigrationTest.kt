package io.github.michaelstetefeldt.pfotenwissen.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentCounts
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.contentCounts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Updating the app must never cost learning progress: version 1 (the first beta) to version 2 (articles and
 * comments) and on to version 3 (exercises, synonym groups, source links) run against the exported schema files and
 * check the data afterwards.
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

    /** An installed 0.11 (database version 2) with progress, read articles and a comment. */
    @Test
    fun everythingOf011SurvivesTheUpdateToVersion3() {
        helper.createDatabase(name, 2).use { db ->
            db.execSQL(
                "INSERT INTO packs (id, topicId, title, description, version, origin, sourceUrl, installedAt, questionCount, gameItemCount, articleCount) " +
                    "VALUES ('hundeerziehung-grundwissen', 'hundeerziehung', 'Grundwissen', '', 2, 'BUNDLED', NULL, 1, 241, 239, 54)",
            )
            db.execSQL(
                "INSERT INTO questions (id, packId, topicId, categoryId, text, answers, correct, explanation, nuance, source, difficulty, tags) " +
                    "VALUES ('hund-leine-mc-001', 'hundeerziehung-grundwissen', 'hundeerziehung', 'leine', 'Frage?', '[\"A\",\"B\"]', '[0]', " +
                    "'Weil.', NULL, 'Muster (2017): Ein Titel', 1, '[\"leine\"]')",
            )
            db.execSQL(
                "INSERT INTO progress (questionId, box, dueDay, seen, correctCount, wrongCount, lastAnswered) " +
                    "VALUES ('hund-leine-mc-001', 4, 20010, 6, 5, 1, 456)",
            )
            db.execSQL("INSERT INTO article_reads (articleId, readAt) VALUES ('hund-leine-ar-001', 789)")
            db.execSQL(
                "INSERT INTO comments (targetType, targetId, answerIndex, context, answerText, text, createdAt, updatedAt, sentAt) " +
                    "VALUES ('article', 'hund-leine-ar-001', NULL, 'Warum Hunde ziehen', NULL, 'Gut erklärt.', 10, 20, NULL)",
            )
            db.execSQL("INSERT INTO activity_days (epochDay, questions, correctCount, games) VALUES (20010, 7, 6, 2)")
        }

        helper.runMigrationsAndValidate(name, 3, true).use { db ->
            db.query("SELECT box, seen, correctCount, lastAnswered FROM progress WHERE questionId = 'hund-leine-mc-001'").use { c ->
                assertTrue(c.moveToFirst(), "progress row is still there")
                assertEquals(listOf(4, 6, 5, 456), listOf(c.getInt(0), c.getInt(1), c.getInt(2), c.getInt(3)))
            }
            db.query("SELECT readAt FROM article_reads WHERE articleId = 'hund-leine-ar-001'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(789, c.getInt(0))
            }
            db.query("SELECT targetType, targetId, text, updatedAt FROM comments").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(listOf("article", "hund-leine-ar-001", "Gut erklärt."), listOf(c.getString(0), c.getString(1), c.getString(2)))
                assertEquals(20, c.getInt(3))
            }
            db.query("SELECT version, articleCount, exerciseCount, synonymCount, sourceLinkCount FROM packs").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(2, c.getInt(0))
                assertEquals(54, c.getInt(1))
                // 0.11 stored none of these: at 0 the same version counts as incomplete, so 0.12 fetches it again.
                assertEquals(listOf(0, 0, 0), listOf(c.getInt(2), c.getInt(3), c.getInt(4)), "new columns start at 0 until the pack is imported again")
            }
            db.query("SELECT source, sourceLinks FROM questions WHERE id = 'hund-leine-mc-001'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Muster (2017): Ein Titel", c.getString(0))
                assertTrue(c.isNull(1), "no links until the pack is imported again")
            }
            db.assertEmpty("exercises", "exercise_steps_done", "synonym_groups")
            db.query("SELECT COUNT(*) FROM activity_days").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        }

        openWithRoom { room ->
            assertEquals(4, room.progressDao().get("hund-leine-mc-001")?.box)
            assertEquals(ContentCounts(articles = 54), room.contentDao().pack("hundeerziehung-grundwissen")?.contentCounts)
            assertNull(room.questionDao().byIds(listOf("hund-leine-mc-001")).single().sourceLinks)
            assertTrue(room.exerciseDao().observeAllDone().first().isEmpty())
            assertEquals(1, room.commentDao().observeAll().first().size)
        }
    }

    /** Someone skipped 0.10 and 0.11: the first beta's database goes through both steps at once. */
    @Test
    fun theFirstBetaGoesStraightToVersion3() {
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
        }

        helper.runMigrationsAndValidate(name, 3, true).use { db ->
            db.query("SELECT box FROM progress WHERE questionId = 'hund-leine-mc-001'").use { c ->
                assertTrue(c.moveToFirst(), "progress row is still there")
                assertEquals(3, c.getInt(0))
            }
            db.query("SELECT questionCount, articleCount, exerciseCount, synonymCount, sourceLinkCount FROM packs").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(listOf(241, 0, 0, 0, 0), listOf(c.getInt(0), c.getInt(1), c.getInt(2), c.getInt(3), c.getInt(4)))
            }
            db.query("SELECT COUNT(*) FROM game_results").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
            db.assertEmpty("comments", "article_reads", "exercises", "exercise_steps_done", "synonym_groups")
        }

        openWithRoom { room -> assertEquals(3, room.progressDao().get("hund-leine-mc-001")?.box) }
    }

    /**
     * Schema 3 is frozen. The CI build for the device test (K3) puts it on a real phone, over 0.11.1 and with real
     * progress; if an entity then changed at version 3, the released 0.12.0 would stop at every start on that phone
     * ("Room cannot verify the data integrity"), and only clearing the app's data would help. So any change to an entity
     * from now on means version 4 with AutoMigration(3, 4), and 3.json stays as it is: it is also where 3 → 4 starts.
     * Checked is 3.json, read like the migrations above read it, not the compiled hash, which rightly changes with 4.
     */
    @Test
    fun schema3StaysAsItIs() {
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("${AppDatabase::class.java.canonicalName}/3.json").bufferedReader().use { it.readText() }
        val hash = Regex("\"identityHash\"\\s*:\\s*\"([0-9a-f]+)\"").find(schema)?.groupValues?.get(1)
        assertEquals("291284c40f37ca3442b385c164164663", hash, "schema 3 is frozen: a change to an entity needs version 4 with AutoMigration(3, 4)")
    }

    private fun SupportSQLiteDatabase.assertEmpty(vararg tables: String) {
        for (table in tables) query("SELECT COUNT(*) FROM $table").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0), table) }
    }

    /** Room itself opens the migrated file without complaining about the schema. */
    private fun openWithRoom(check: suspend (AppDatabase) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val room = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        try {
            runBlocking { check(room) }
        } finally {
            room.close()
        }
    }
}
