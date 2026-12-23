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
    ],
    version = 2,
    exportSchema = true,
    // Version 2 only adds tables and a column with a default: Room migrates automatically, keeping all data.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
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
