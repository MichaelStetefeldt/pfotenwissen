package io.github.michaelstetefeldt.pfotenwissen.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson

class Converters {
    @TypeConverter
    fun stringsToJson(values: List<String>): String = ContentJson.encodeStrings(values)

    @TypeConverter
    fun jsonToStrings(text: String): List<String> = ContentJson.decodeStrings(text)

    @TypeConverter
    fun intsToJson(values: List<Int>): String = ContentJson.encodeInts(values)

    @TypeConverter
    fun jsonToInts(text: String): List<Int> = ContentJson.decodeInts(text)

    @TypeConverter
    fun originToString(origin: PackOrigin): String = origin.name

    @TypeConverter
    fun stringToOrigin(value: String): PackOrigin = PackOrigin.valueOf(value)
}

@Database(
    entities = [
        TopicEntity::class,
        PackEntity::class,
        CategoryEntity::class,
        TagEntity::class,
        QuestionEntity::class,
        QuestionTagEntity::class,
        GameItemEntity::class,
        ProgressEntity::class,
        ActivityDayEntity::class,
        GameResultEntity::class,
        SourceEntity::class,
        ArticleEntity::class,
        ArticleQuestionEntity::class,
        ArticleReadEntity::class,
        CommentEntity::class,
        ExerciseEntity::class,
        ExerciseStepDoneEntity::class,
        SynonymGroupEntity::class,
    ],
    version = 3,
    exportSchema = true,
    // Each version only adds tables and columns (with a default, or nullable): Room migrates automatically and keeps
    // all data. Version 2: articles, read articles, comments, packs.articleCount. Version 3: exercises, ticked exercise
    // steps (user data), synonym groups, packs.exerciseCount, packs.synonymCount, packs.sourceLinkCount,
    // questions.sourceLinks. Every schema file in app/schemas stays committed: the migration test and every later
    // migration need them.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun contentDao(): ContentDao
    abstract fun questionDao(): QuestionDao
    abstract fun progressDao(): ProgressDao
    abstract fun activityDao(): ActivityDao
    abstract fun gameDao(): GameDao
    abstract fun articleDao(): ArticleDao
    abstract fun commentDao(): CommentDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun synonymDao(): SynonymDao

    companion object {
        const val NAME = "pfotenwissen.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME).build()

        fun inMemory(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
